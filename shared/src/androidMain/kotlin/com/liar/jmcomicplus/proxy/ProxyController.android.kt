package com.liar.jmcomicplus.proxy

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.AtomicFile
import android.util.Log
import com.liar.jmcomicplus.data.network.AndroidAppContext
import com.liar.jmcomicplus.di.AppContainer
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.UUID
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 内置 mihomo 内核：负责拉取订阅、生成配置、拉起/停止内核，并通过 Clash API 查询与切换线路。
 */
actual object ProxyController {

    private const val TAG = "EmbeddedProxy"
    private const val API_HOST = "127.0.0.1"
    private const val READY_TIMEOUT_MILLIS = 25_000L
    private const val DELAY_TEST_URL = "https://www.gstatic.com/generate_204"
    private const val LOCAL_SUBSCRIPTION_ASSET = "local-proxy-subscription.txt"
    private const val ADD_SUBSCRIPTION = "请在节点页添加自己的 Clash/Mihomo 订阅链接"

    private val placeholderNode = Regex("^(剩余流量|距离下次重置|套餐到期)")
    private val builtInTypes = setOf(
        "compatible", "direct", "reject", "rejectdrop", "pass", "passrule", "rematch", "dns",
        "selector", "urltest", "fallback", "loadbalance", "relay",
    )
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val startStopMutex = Mutex()

    private val bundledCoreAvailable = runCatching {
        File(AndroidAppContext.context.applicationInfo.nativeLibraryDir, "libmihomo.so").isFile
    }.getOrDefault(false)
    private val _state = MutableStateFlow(ProxyUiState(supported = bundledCoreAvailable, subscriptionUrl = ProxyDefaults.SUBSCRIPTION_URL))
    actual val state: StateFlow<ProxyUiState> = _state.asStateFlow()

    private var process: Process? = null

    private data class CoreEndpoint(val port: Int, val secret: String)
    private enum class CoreLaunch(val title: String) { DIRECT("直接执行"), LINKER("linker64") }

    private enum class CoreOperation(val method: String, val path: String, val title: String) {
        READY("GET", "/version", "检查内核就绪"),
        PROBE_NODES("GET", "/proxies", "读取订阅节点"),
        RELOAD("PUT", "/configs?force=true", "加载过滤后的配置"),
        READ_CONFIG("GET", "/configs", "检查本机代理端口"),
        READ_GROUP("GET", "/proxies/${EmbeddedProxyConfig.GROUP}", "读取过滤后的线路组"),
        READ_PROVIDER("GET", "/providers/proxies/${EmbeddedProxyConfig.PROVIDER}", "读取过滤后的节点提供者"),
        SELECT_NODE("PUT", "/proxies/${EmbeddedProxyConfig.GROUP}", "选择代理节点"),
        DELAY("GET", "/group/${EmbeddedProxyConfig.GROUP}/delay", "测试节点延迟"),
    }

    private var activeEndpoint: CoreEndpoint? = null
    private var eligibleNodes: Set<String> = emptySet()
    // Guarded by startStopMutex and scoped to the current core instance.
    private var userChoseNode = false

    private val repository get() = AppContainer.repository

    actual fun ensureStarted() {
        if (!bundledCoreAvailable) return
        scope.launch {
            val settings = runCatching { repository.settings.value }.getOrNull() ?: return@launch
            forgetHighRateSelection(settings.proxySelectedNode)
            _state.update {
                it.copy(
                    enabled = settings.proxyEnabled,
                    subscriptionUrl = settings.proxySubscriptionUrl,
                )
            }
            if (settings.proxyEnabled) {
                startInternal(restart = false)
            }
        }
    }

    actual fun setEnabled(enabled: Boolean) {
        if (!bundledCoreAvailable) return
        runCatching { repository.updateSettings { it.copy(proxyEnabled = enabled) } }
        _state.update { it.copy(enabled = enabled, busy = enabled && !it.running, error = "") }
        scope.launch {
            if (enabled) startInternal(restart = false) else stopAndIdle()
        }
    }

    actual fun selectNode(name: String) {
        scope.launch { activateNode(name) }
    }

    internal actual suspend fun activateNode(name: String): Boolean = withContext(Dispatchers.IO) {
        startStopMutex.withLock {
            val endpoint = activeEndpoint ?: return@withLock false
            val current = _state.value
            if (!current.enabled || !current.running || current.busy || name !in eligibleNodes) return@withLock false
            try {
                applyNode(endpoint, name)
                userChoseNode = true
                runCatching { repository.updateSettings { it.copy(proxySelectedNode = name) } }
                _state.update { it.copy(selectedNode = name, error = "") }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = if (e is ProxySetupException) e.message.orEmpty() else "切换节点失败") }
                false
            }
        }
    }

    actual fun measureDelays() {
        scope.launch { measureDelaysInternal() }
    }

    private suspend fun measureDelaysInternal(recoverSelection: Boolean = false) {
        val (endpoint, initialNode) = startStopMutex.withLock {
            val current = _state.value
            val active = activeEndpoint ?: return
            if (!current.running || current.measuring || eligibleNodes.isEmpty()) return
            _state.update { it.copy(measuring = true) }
            active to current.selectedNode
        }
        try {
            val target = URLEncoder.encode(DELAY_TEST_URL, "UTF-8").replace("+", "%20")
            val text = try {
                apiRequest(
                    endpoint = endpoint,
                    operation = CoreOperation.DELAY,
                    query = "?timeout=6500&url=$target",
                    readTimeoutMillis = 30_000,
                )
            } catch (e: CoreHttpException) {
                if (e.status != HttpURLConnection.HTTP_GATEWAY_TIMEOUT) throw e
                "{}"
            }
            val measured = runCatching {
                (json.parseToJsonElement(text) as? JsonObject)?.mapNotNull { (name, value) ->
                    val delay = (value as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                    if (delay == null) null else name to delay
                }?.toMap().orEmpty()
            }.getOrDefault(emptyMap())
            startStopMutex.withLock {
                val current = _state.value
                if (activeEndpoint != endpoint || !current.running) return@withLock
                val delays = current.nodes.associate { it.name to (measured[it.name] ?: -1) }
                var selected = current.selectedNode
                // Keep a healthy saved node, and do not overwrite a manual switch made during this test.
                if (recoverSelection && !userChoseNode && selected == initialNode && (delays[selected] ?: -1) <= 0) {
                    val best = current.nodes.asSequence()
                        .filter { it.name in eligibleNodes }
                        .filter { (delays[it.name] ?: -1) > 0 }
                        .minByOrNull { delays.getValue(it.name) }
                    if (best != null) {
                        applyNode(endpoint, best.name)
                        selected = best.name
                        runCatching {
                            repository.updateSettings { it.copy(proxySelectedNode = selected, proxyDefaultApplied = true) }
                        }
                    }
                }
                _state.update {
                    it.copy(delays = delays, measuring = false, selectedNode = selected, completedDelayTests = it.completedDelayTests + 1)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "delay test failed (${e.javaClass.simpleName})")
            startStopMutex.withLock {
                if (activeEndpoint == endpoint) {
                    _state.update { it.copy(measuring = false, completedDelayTests = it.completedDelayTests + 1) }
                }
            }
        }
    }

    private fun forgetHighRateSelection(saved: String) {
        if (!ProxyRateFilter.isHighRate(saved)) return
        runCatching {
            repository.updateSettings { if (it.proxySelectedNode == saved) it.copy(proxySelectedNode = "") else it }
        }
    }

    actual fun refreshSubscription(url: String) {
        val trimmed = url.trim()
        scope.launch {
            val shouldRestart = startStopMutex.withLock {
                _state.update { it.copy(busy = true, error = "") }
                try {
                    refreshSubscriptionLocked(trimmed, resolveSubscriptionUrl(trimmed))
                } catch (e: CancellationException) {
                    _state.update { it.copy(busy = false) }
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(busy = false, error = subscriptionError(e)) }
                    false
                }
            }
            if (shouldRestart) startInternal(restart = true)
        }
    }

    private fun refreshSubscriptionLocked(configuredUrl: String, effectiveUrl: String): Boolean {
        val text = setupStep("无法下载或读取订阅") { fetchSubscription(effectiveUrl) }
        setupStep("无法写入本机订阅缓存") { writeCachedSubscription(effectiveUrl, text) }
        val enabled = setupStep("无法保存本机代理设置") {
            repository.updateSettings {
                it.copy(
                    proxySubscriptionUrl = configuredUrl,
                    proxySelectedNode = if (it.proxySubscriptionUrl.trim() == configuredUrl &&
                        !ProxyRateFilter.isHighRate(it.proxySelectedNode)
                    ) {
                        it.proxySelectedNode
                    } else {
                        ""
                    },
                )
            }
            repository.settings.value.proxyEnabled
        }
        _state.update { it.copy(subscriptionUrl = configuredUrl, busy = enabled) }
        return enabled
    }

    actual fun resetSubscription() {
        scope.launch {
            val shouldRestart = startStopMutex.withLock {
                _state.update { it.copy(busy = true, error = "") }
                try {
                    val local = localDefaultSubscriptionUrl()
                    if (local != null) {
                        // Only a personal debug build can supply a device-local default.
                        return@withLock refreshSubscriptionLocked("", local)
                    }
                    // There is no public default. Clear the request and stop using the old port.
                    val enabled = setupStep("无法清除本机代理设置") {
                        repository.updateSettings {
                            it.copy(proxySubscriptionUrl = "", proxySelectedNode = "", proxyDefaultApplied = false)
                        }
                        repository.settings.value.proxyEnabled
                    }
                    stopProcessLocked()
                    _state.value = ProxyUiState(
                        supported = bundledCoreAvailable, enabled = enabled, error = "已清除订阅。$ADD_SUBSCRIPTION",
                        completedDelayTests = _state.value.completedDelayTests,
                    )
                    setupStep("订阅设置已清除，但无法删除本机代理缓存") {
                        val cache = subscriptionFile()
                        cache.delete()
                        check(!cache.baseFile.exists())
                        val config = configFile()
                        check(!config.exists() || config.delete())
                    }
                    false
                } catch (e: CancellationException) {
                    _state.update { it.copy(busy = false) }
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(busy = false, error = subscriptionError(e)) }
                    false
                }
            }
            if (shouldRestart) startInternal(restart = true)
        }
    }

    private suspend fun startInternal(restart: Boolean) {
        startStopMutex.withLock {
            if (_state.value.running && !restart && process?.let(::processAlive) == true) return
            try {
                val settings = setupStep("无法读取本机代理设置") { repository.settings.value }
                if (!settings.proxyEnabled) {
                    _state.update { it.copy(enabled = false, running = false, busy = false) }
                    return
                }
                stopProcessLocked()
                forgetHighRateSelection(settings.proxySelectedNode)
                _state.update {
                    it.copy(
                        enabled = true, busy = true, error = "", running = false, nodes = emptyList(), selectedNode = "",
                        port = 0, delays = emptyMap(), measuring = false,
                    )
                }
                val url = resolveSubscriptionUrl(settings.proxySubscriptionUrl)
                setupStep("无法准备本机代理存储目录") {
                    val dir = workDir()
                    check(dir.isDirectory || dir.mkdirs() || dir.isDirectory)
                }
                val cached = setupStep("无法读取本机订阅缓存") { readCachedSubscription(url) }
                val subscription = cached ?: setupStep("无法下载或读取订阅") { fetchSubscription(url) }.also {
                    setupStep("无法写入本机订阅缓存") { writeCachedSubscription(url, it) }
                }
                val payload = setupStep("无法解析订阅中的 Clash 节点") { EmbeddedProxyConfig.proxiesPayload(subscription) }
                    ?: throw ProxySetupException("订阅缺少 Clash 节点，请检查订阅是否提供 Clash/Mihomo YAML 格式")
                val endpoint = setupStep("无法分配本机内核控制端口") {
                    CoreEndpoint(findFreePort(), UUID.randomUUID().toString())
                }
                // First let Mihomo parse the actual YAML names. This phase has no proxy listener,
                // no subscription policy/provider, and no health checks.
                setupStep("无法生成或写入本机节点探测配置") { configFile().writeText(buildProbeConfig(payload, endpoint)) }
                val launch = launchCore()
                val names = awaitProbeNodes(endpoint, launch)
                if (names.isEmpty()) throw ProxySetupException("订阅没有低于 3 倍或未标注倍率的可用代理节点")

                val mixedPort = setupStep("无法分配本机代理端口") {
                    generateSequence(::findFreePort).first { it != endpoint.port }
                }
                val configuration = setupStep("无法生成或写入本机过滤配置") {
                    configFile().also { it.writeText(buildConfig(payload, names, mixedPort, endpoint)) }
                }
                apiRequest(
                    endpoint = endpoint,
                    operation = CoreOperation.RELOAD,
                    body = """{"path":${JsonPrimitive(configuration.absolutePath)}}""",
                    readTimeoutMillis = 25_000,
                )
                var selected = verifyFilteredGroup(endpoint, names)
                verifyMixedListener(endpoint, mixedPort)
                eligibleNodes = names.toSet()
                val saved = settings.proxySelectedNode
                if (saved in eligibleNodes && saved != selected) {
                    applyNode(endpoint, saved)
                    selected = saved
                }
                requireCoreRunning(launch, "验证代理配置")
                if (selected != saved) {
                    runCatching {
                        repository.updateSettings {
                            if (it.proxySelectedNode == saved || it.proxySelectedNode.isBlank()) {
                                it.copy(proxySelectedNode = selected)
                            } else it
                        }
                    }
                }
                activeEndpoint = endpoint
                ProxyRuntime.setActivePort(mixedPort)
                _state.update {
                    it.copy(
                        enabled = true,
                        running = true,
                        busy = false,
                        nodes = names.map { name -> ProxyNode(name = name) },
                        selectedNode = selected,
                        port = mixedPort,
                        error = "",
                    )
                }
                scope.launch { measureDelaysInternal(recoverSelection = true) }
            } catch (e: CancellationException) {
                stopProcessLocked()
                throw e
            } catch (e: Exception) {
                // Never forward a native error, parser response or Throwable message to Logcat or the UI.
                val error = when (e) {
                    is ProxySetupException, is SubscriptionException -> e.message.orEmpty()
                    else -> "初始化内置代理状态失败，请重试"
                }
                Log.w(TAG, "内置代理启动失败：$error (${e.javaClass.simpleName})")
                stopProcessLocked()
                _state.update {
                    it.copy(
                        running = false,
                        busy = false,
                        nodes = emptyList(),
                        selectedNode = "",
                        delays = emptyMap(),
                        measuring = false,
                        port = 0,
                        error = error,
                    )
                }
            }
        }
    }

    private suspend fun stopAndIdle() {
        startStopMutex.withLock {
            stopProcessLocked()
            _state.update {
                it.copy(
                    enabled = false,
                    running = false,
                    busy = false,
                    nodes = emptyList(),
                    selectedNode = "",
                    delays = emptyMap(),
                    measuring = false,
                    port = 0,
                    error = "",
                )
            }
        }
    }

    private fun appContext(): Context {
        val context = runCatching { AndroidAppContext.context }.getOrNull()
        return context ?: throw IllegalStateException("应用上下文未初始化")
    }

    private fun workDir(): File = File(appContext().filesDir, "proxy")

    // Only personal debug builds can provide this ignored asset. A public build has no default subscription.
    private fun resolveSubscriptionUrl(configured: String): String {
        val url = configured.trim()
        if (url.isNotEmpty()) return url
        return localDefaultSubscriptionUrl() ?: throw ProxySetupException(ADD_SUBSCRIPTION)
    }

    private fun localDefaultSubscriptionUrl(): String? = setupStep("无法读取设备本地默认订阅") {
        try {
            appContext().assets.open(LOCAL_SUBSCRIPTION_ASSET).bufferedReader().use { it.readText().trim() }
                .takeIf { it.isNotEmpty() }
        } catch (_: FileNotFoundException) {
            null
        }
    }

    private fun subscriptionFile() = AtomicFile(File(workDir(), "subscription.yaml"))

    private fun subscriptionMarker(url: String): String = MessageDigest.getInstance("SHA-256")
        .digest(url.toByteArray(Charsets.UTF_8))
        .joinToString(separator = "", prefix = "# subscription-sha256:") { "%02x".format(it.toInt() and 0xff) }

    private fun readCachedSubscription(url: String): String? = try {
        subscriptionFile().openRead().bufferedReader().use { reader ->
            if (reader.readLine() != subscriptionMarker(url)) null else reader.readText()
        }
    } catch (_: FileNotFoundException) {
        null
    }

    private fun writeCachedSubscription(url: String, text: String) {
        val cache = subscriptionFile()
        val stream = cache.startWrite()
        try {
            stream.write((subscriptionMarker(url) + "\n" + text).toByteArray(Charsets.UTF_8))
            cache.finishWrite(stream)
        } catch (e: IOException) {
            cache.failWrite(stream)
            throw e
        }
    }

    private fun configFile(): File = File(workDir(), "config.yaml")

    private fun findFreePort(): Int = ServerSocket().use {
        it.bind(InetSocketAddress(API_HOST, 0))
        it.localPort
    }

    private fun launchCore(): CoreLaunch = setupStep("无法准备或启动内置内核进程") {
        val context = appContext()
        val binary = File(context.applicationInfo.nativeLibraryDir, "libmihomo.so")
        if (!binary.isFile) throw ProxySetupException("安装包缺少当前设备可用的内置代理内核")
        val arguments = listOf("-d", workDir().absolutePath, "-f", configFile().absolutePath)

        fun start(vararg command: String): Process = ProcessBuilder(command.toList() + arguments)
            .redirectErrorStream(true)
            .start()

        val (started, launch) = try {
            start(binary.absolutePath) to CoreLaunch.DIRECT
        } catch (_: IOException) {
            Log.w(TAG, "direct exec failed, retry with linker64")
            setupStep("内置内核无法执行：直接启动和 linker64 启动均失败，请检查安装包与设备架构") {
                start("/system/bin/linker64", binary.absolutePath) to CoreLaunch.LINKER
            }
        }
        process = started
        val logThread = Thread({
            runCatching {
                started.inputStream.use { input ->
                    // A parser error can print parts of private node definitions. Drain without logging.
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (input.read(buffer) != -1) { /* discard */ }
                }
            }
        }, "mihomo-log")
        logThread.isDaemon = true
        logThread.start()
        launch
    }

    private suspend fun awaitProbeNodes(endpoint: CoreEndpoint, launch: CoreLaunch): List<String> {
        val deadline = SystemClock.elapsedRealtime() + READY_TIMEOUT_MILLIS
        var controllerReady = false
        var lastConnectionFailure: CoreConnectionException? = null
        while (SystemClock.elapsedRealtime() < deadline) {
            requireCoreRunning(launch, "解析订阅探测配置")
            try {
                if (!controllerReady) {
                    val version = apiObject(endpoint, CoreOperation.READY, readTimeoutMillis = 1_000)
                    if (version["version"].stringValue().isNullOrBlank()) {
                        throw ProxySetupException("检查内核就绪失败：控制接口未返回版本信息")
                    }
                    controllerReady = true
                }
                // The controller can answer /version while executor.ApplyConfig is still pending.
                val names = queryEligibleNames(endpoint)
                if (names != null) return names
                lastConnectionFailure = null
            } catch (e: CoreConnectionException) {
                lastConnectionFailure = e
            }
            delay(250)
        }
        requireCoreRunning(launch, "解析订阅探测配置")
        val detail = lastConnectionFailure?.message ?: "内核未完成订阅探测配置的加载"
        throw ProxySetupException("内核启动超时：$detail")
    }

    private fun requireCoreRunning(launch: CoreLaunch, stage: String) {
        val running = process ?: throw ProxySetupException("$stage 失败：内核进程未启动")
        val exit = try {
            running.exitValue()
        } catch (_: IllegalThreadStateException) {
            return
        }
        // Both config parse errors and native loader errors can terminate the child before readiness.
        throw ProxySetupException("$stage 失败：内核提前退出（${launch.title}，退出码 $exit）。请检查订阅格式或安装包兼容性")
    }

    private fun processAlive(process: Process): Boolean = try {
        process.exitValue()
        false
    } catch (e: IllegalThreadStateException) {
        true
    }

    private fun stopProcessLocked() {
        val running = process
        process = null
        activeEndpoint = null
        eligibleNodes = emptySet()
        userChoseNode = false
        ProxyRuntime.clear()
        if (running != null) {
            runCatching { running.destroy() }
            var waited = 0
            while (waited < 2_000 && processAlive(running)) {
                Thread.sleep(50)
                waited += 50
            }
            if (processAlive(running)) {
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        running.destroyForcibly()
                    } else {
                        running.destroy()
                    }
                }
            }
        }
    }

    private open class ProxySetupException(message: String) : IllegalStateException(message)
    private class CoreConnectionException(operation: CoreOperation, timedOut: Boolean) : ProxySetupException(
        if (timedOut) "${operation.title}失败：本机内核接口连接或响应超时" else "${operation.title}失败：本机内核接口连接中断或不可达",
    )
    private class CoreHttpException(operation: CoreOperation, val status: Int) : ProxySetupException(
        "${operation.title}失败：内核接口 HTTP $status" + if (operation == CoreOperation.RELOAD && status == 400) {
            "，内核未接受配置，请检查订阅格式或内核兼容性"
        } else {
            ""
        },
    )
    private class SubscriptionException(message: String) : IOException(message)

    private inline fun <T> setupStep(error: String, block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ProxySetupException) {
        throw e
    } catch (e: SubscriptionException) {
        throw e
    } catch (_: Exception) {
        throw ProxySetupException(error)
    }

    private fun subscriptionError(error: Exception): String = when (error) {
        is ProxySetupException, is SubscriptionException -> error.message ?: "订阅更新失败"
        else -> "订阅更新失败，请检查网络或本机存储"
    }

    private fun fetchSubscription(url: String): String {
        val endpoint = runCatching { URL(url) }.getOrNull()
        if (endpoint == null || endpoint.protocol !in setOf("https", "http") || endpoint.host.isBlank()) {
            throw SubscriptionException("请输入有效的 HTTP(S) 订阅链接")
        }
        val connection = endpoint.openConnection(Proxy.NO_PROXY) as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 25_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "clash-verge/v2.5.10")
        connection.setRequestProperty("Accept", "*/*")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw SubscriptionException("订阅请求失败 HTTP $code")
            val text = connection.inputStream.bufferedReader().use { it.readText() }.removePrefix("\uFEFF")
            if (EmbeddedProxyConfig.proxiesPayload(text) == null) {
                throw SubscriptionException("订阅缺少 Clash 节点，请检查订阅是否提供 Clash/Mihomo YAML 格式")
            }
            return text
        } catch (e: IOException) {
            if (e is SubscriptionException) throw e
            val message = when (e) {
                is UnknownHostException -> "无法解析订阅服务器地址"
                is SocketTimeoutException -> "订阅服务器连接超时"
                is SSLException -> "订阅服务器 TLS 连接失败"
                else -> "无法连接订阅服务器"
            }
            throw SubscriptionException(message)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun apiRequest(
        endpoint: CoreEndpoint,
        operation: CoreOperation,
        body: String? = null,
        readTimeoutMillis: Int = 6_000,
        query: String = "",
    ): String {
        val connection = URL("http://$API_HOST:${endpoint.port}${operation.path}$query")
            .openConnection(Proxy.NO_PROXY) as HttpURLConnection
        connection.connectTimeout = 2_500
        connection.readTimeout = readTimeoutMillis
        connection.requestMethod = operation.method
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Authorization", "Bearer ${endpoint.secret}")
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            // Error bodies can include private YAML snippets or node names; never open errorStream.
            if (code !in 200..299) throw CoreHttpException(operation, code)
            if (code == HttpURLConnection.HTTP_NO_CONTENT) return ""
            return connection.inputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        } catch (_: SocketTimeoutException) {
            throw CoreConnectionException(operation, timedOut = true)
        } catch (_: IOException) {
            throw CoreConnectionException(operation, timedOut = false)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun apiObject(endpoint: CoreEndpoint, operation: CoreOperation, readTimeoutMillis: Int = 6_000): JsonObject {
        val response = apiRequest(endpoint, operation, readTimeoutMillis = readTimeoutMillis)
        val root = try {
            json.parseToJsonElement(response) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        }
        return root ?: throw ProxySetupException("${operation.title}失败：无法解析内核接口响应")
    }

    private fun applyNode(endpoint: CoreEndpoint, node: String) {
        if (node !in eligibleNodes) throw ProxySetupException("这条线路不在可用代理节点中")
        val payload = """{"name":${JsonPrimitive(node)}}"""
        apiRequest(endpoint, CoreOperation.SELECT_NODE, payload)
        if (apiObject(endpoint, CoreOperation.READ_GROUP)["now"].stringValue() != node) {
            throw ProxySetupException("选择代理节点失败：内核未确认此节点")
        }
    }

    private fun verifyMixedListener(endpoint: CoreEndpoint, port: Int) {
        // Reload can return 204 after a listener bind error. Verify the port in the authenticated
        // core's active settings before probing the socket; a different local listener isn't enough.
        val configuredPort = (apiObject(endpoint, CoreOperation.READ_CONFIG)["mixed-port"] as? JsonPrimitive)
            ?.takeUnless { it.isString }?.contentOrNull?.toIntOrNull()
        val message = "过滤配置已加载，但内核未在预期的本机代理端口正常监听，请重试"
        if (configuredPort != port) throw ProxySetupException(message)
        setupStep(message) {
            Socket(Proxy.NO_PROXY).use { it.connect(InetSocketAddress(API_HOST, port), 2_000) }
        }
    }

    private fun JsonElement?.stringValue(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private fun JsonObject.memberNames(): List<String>? {
        val members = this["all"] as? JsonArray ?: return null
        return members.map { it.stringValue() ?: return null }
    }

    private fun isEligibleProxy(name: String, details: JsonObject?): Boolean {
        if (details == null || name.isBlank() || name == EmbeddedProxyConfig.GROUP ||
            placeholderNode.containsMatchIn(name.trimStart()) || ProxyRateFilter.isHighRate(name)
        ) return false
        val type = details["type"].stringValue()?.lowercase()?.takeIf { it.isNotBlank() } ?: return false
        // An alias with no rate marker must not dial a higher-rate node or an indirect policy.
        // Missing metadata is treated as unverified instead of allowing the node.
        return type !in builtInTypes && details["all"] == null &&
            details["name"].stringValue() == name && details["dialer-proxy"].stringValue() == ""
    }

    // Null means the controller is answering but the initial snapshot is not yet populated.
    private fun queryEligibleNames(endpoint: CoreEndpoint): List<String>? {
        val root = apiObject(endpoint, CoreOperation.PROBE_NODES, readTimeoutMillis = 2_000)
        val proxies = root["proxies"] as? JsonObject
            ?: throw ProxySetupException("读取订阅节点失败：内核节点列表格式不兼容")
        if (proxies.isEmpty()) return null
        // Mihomo's built-in GLOBAL selector lists concrete root proxies in subscription order.
        val ordered = (proxies["GLOBAL"] as? JsonObject)?.memberNames()
            ?: throw ProxySetupException("读取订阅节点失败：内核节点列表缺少 GLOBAL 线路组")
        return ordered.filter { isEligibleProxy(it, proxies[it] as? JsonObject) }.distinct()
    }

    private fun verifyFilteredGroup(endpoint: CoreEndpoint, names: List<String>): String {
        val expected = names.toSet()
        val groupResponse = apiObject(endpoint, CoreOperation.READ_GROUP)
        val actual = groupResponse.memberNames()
        val selected = groupResponse["now"].stringValue()
        if (groupResponse["type"].stringValue() != "Selector" ||
            actual == null || actual.size != expected.size || actual.toSet() != expected ||
            selected == null || selected !in expected
        ) {
            throw ProxySetupException("过滤验证失败：内核线路组未按预期应用节点白名单")
        }
        val providerResponse = apiObject(endpoint, CoreOperation.READ_PROVIDER)
        val rows = providerResponse["proxies"] as? JsonArray
        val verified = rows?.mapNotNull { element ->
            val details = element as? JsonObject ?: return@mapNotNull null
            val name = details["name"].stringValue() ?: return@mapNotNull null
            name.takeIf { isEligibleProxy(it, details) }
        }
        if (rows == null || verified == null || rows.size != expected.size || verified.toSet() != expected) {
            throw ProxySetupException("过滤验证失败：内核节点提供者返回了未通过验证的节点")
        }
        return selected
    }

    private fun StringBuilder.appendCoreSettings(mixedPort: Int, endpoint: CoreEndpoint) {
        appendLine("mixed-port: $mixedPort")
        appendLine("allow-lan: false")
        appendLine("bind-address: 127.0.0.1")
        appendLine("mode: rule")
        appendLine("log-level: silent")
        appendLine("external-controller: $API_HOST:${endpoint.port}")
        appendLine("secret: ${JsonPrimitive(endpoint.secret)}")
        appendLine("unified-delay: true")
        appendLine("tcp-concurrent: true")
        appendLine("profile:")
        appendLine("  store-selected: false")
        appendLine("dns:")
        appendLine("  enable: false")
    }

    private fun buildProbeConfig(payload: List<String>, endpoint: CoreEndpoint): String = buildString {
        appendCoreSettings(mixedPort = 0, endpoint = endpoint)
        appendLine("proxies:${payload.first()}")
        for (line in payload.drop(1)) appendLine(line)
        appendLine("rules: ['MATCH,REJECT']")
    }

    private fun buildConfig(
        payload: List<String>,
        names: List<String>,
        mixedPort: Int,
        endpoint: CoreEndpoint,
    ): String = buildString {
        val group = EmbeddedProxyConfig.GROUP
        val provider = EmbeddedProxyConfig.PROVIDER
        appendCoreSettings(mixedPort, endpoint)
        appendLine("proxy-providers:")
        appendLine("  $provider:")
        appendLine("    type: inline")
        appendLine("    filter: ${JsonPrimitive(EmbeddedProxyConfig.exactNameFilter(names))}")
        appendLine("    health-check: {enable: false}")
        appendLine("    payload:${payload.first()}")
        for (line in payload.drop(1)) appendLine(if (line.isBlank()) line else "    $line")
        appendLine("proxy-groups:")
        appendLine("  - name: $group")
        appendLine("    type: select")
        appendLine("    use: [$provider]")
        appendLine("    empty-fallback: REJECT")
        appendLine("rules: ['MATCH,$group']")
    }
}
