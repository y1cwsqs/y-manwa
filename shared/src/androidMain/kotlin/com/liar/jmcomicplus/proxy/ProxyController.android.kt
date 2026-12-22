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
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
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
    private val _state = MutableStateFlow(ProxyUiState(supported = bundledCoreAvailable))
    actual val state: StateFlow<ProxyUiState> = _state.asStateFlow()

    private class CoreChild(val process: Process) {
        // The process-exit callback owns cleanup even after this child is no longer active.
        var providerSnapshot: File? = null
    }

    private var child: CoreChild? = null

    private data class CoreEndpoint(val port: Int, val secret: String)
    private enum class CoreLaunch(val title: String) { DIRECT("直接执行"), LINKER("linker64") }
    private data class PreparedCore(
        val launch: CoreLaunch,
        val endpoint: CoreEndpoint,
        val mixedPort: Int,
        val names: List<String>,
        val selected: String,
    )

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
    private var delayJob: Job? = null
    private var startupMeasurementPending = false

    private val repository get() = AppContainer.repository

    private val lifecycleRequests = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val requestLock = Any()
    private var pendingRequests = 0

    init {
        scope.launch {
            for (request in lifecycleRequests) {
                startStopMutex.withLock {
                    try {
                        request()
                    } catch (_: CancellationException) {
                        // A request may be cancelled without cancelling the lifetime worker.
                        currentCoroutineContext().ensureActive()
                        _state.update { it.copy(error = "代理操作已取消，请重试") }
                    } catch (e: Exception) {
                        _state.update { it.copy(error = subscriptionError(e)) }
                    } finally {
                        synchronized(requestLock) {
                            pendingRequests--
                            _state.update { it.copy(busy = pendingRequests > 0) }
                        }
                        if (startupMeasurementPending) measureDelaysLocked()
                    }
                }
            }
        }
    }

    // Launching each command directly on IO can reorder UI requests. Keep the old core
    // and its measurement results behind one lock until a subscription change is complete.
    private fun enqueueLifecycle(request: suspend () -> Unit) {
        if (!bundledCoreAvailable) return
        synchronized(requestLock) {
            pendingRequests++
            _state.update { it.copy(busy = true) }
            check(lifecycleRequests.trySend(request).isSuccess)
        }
    }

    actual fun ensureStarted() = enqueueLifecycle { startLocked() }

    actual fun setEnabled(enabled: Boolean) = enqueueLifecycle {
        setupStep("无法保存本机代理设置") {
            if (repository.settings.value.proxyEnabled != enabled) {
                repository.updateSettings { it.copy(proxyEnabled = enabled) }
            }
        }
        _state.update { it.copy(error = "") }
        if (enabled) {
            startLocked()
        } else {
            stopProcessLocked()
            publishIdle(enabled = false)
        }
    }

    actual fun selectNode(name: String) {
        val generation = _state.value.coreGeneration
        scope.launch { activateNode(name, generation) }
    }

    internal actual suspend fun activateNode(name: String): Boolean = activateNode(name, _state.value.coreGeneration)

    private suspend fun activateNode(name: String, generation: Long): Boolean = withContext(Dispatchers.IO) {
        startStopMutex.withLock {
            currentCoroutineContext().ensureActive()
            val endpoint = activeEndpoint ?: return@withLock false
            val current = _state.value
            if (!current.enabled || !current.running || current.busy || current.coreGeneration != generation ||
                name !in eligibleNodes
            ) return@withLock false
            try {
                applySelectionLocked(endpoint, name)
                userChoseNode = true
                runCatching { repository.updateSettings { it.copy(proxySelectedNode = name) } }
                _state.update { it.copy(error = "") }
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
        val generation = _state.value.coreGeneration
        scope.launch {
            startStopMutex.withLock {
                if (_state.value.coreGeneration == generation) measureDelaysLocked()
            }
        }
    }

    private fun measureDelaysLocked() {
        val current = _state.value
        val endpoint = activeEndpoint ?: return
        if (!current.running || current.busy || current.measuring || eligibleNodes.isEmpty()) return
        val recoverSelection = startupMeasurementPending
        startupMeasurementPending = false
        _state.update { it.copy(measuring = true) }
        delayJob = scope.launch {
            measureDelaysInternal(endpoint, current.selectedNode, recoverSelection)
        }
    }

    private suspend fun measureDelaysInternal(endpoint: CoreEndpoint, initialNode: String, recoverSelection: Boolean) {
        val measured = try {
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
            (json.parseToJsonElement(text) as? JsonObject)?.mapNotNull { (name, value) ->
                val delay = (value as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                if (delay == null) null else name to delay
            }?.toMap().orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "delay test failed (${e.javaClass.simpleName})")
            null
        }
        startStopMutex.withLock {
            currentCoroutineContext().ensureActive()
            val current = _state.value
            if (activeEndpoint !== endpoint || !current.running) return@withLock
            try {
                if (measured == null) return@withLock
                val delays = current.nodes.associate { it.name to (measured[it.name] ?: -1) }
                _state.update { it.copy(delays = delays) }
                val selected = current.selectedNode
                // Keep a healthy saved node, and do not overwrite a manual switch made during this test.
                if (recoverSelection && !_state.value.busy && !userChoseNode && selected == initialNode &&
                    (delays[selected] ?: -1) <= 0
                ) {
                    val best = current.nodes.asSequence()
                        .filter { it.name in eligibleNodes }
                        .filter { (delays[it.name] ?: -1) > 0 }
                        .minByOrNull { delays.getValue(it.name) }
                    if (best != null) {
                        applySelectionLocked(endpoint, best.name)
                        runCatching {
                            repository.updateSettings { it.copy(proxySelectedNode = best.name, proxyDefaultApplied = true) }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "delay selection failed (${e.javaClass.simpleName})")
            } finally {
                delayJob = null
                _state.update { it.copy(measuring = false, completedDelayTests = it.completedDelayTests + 1) }
            }
        }
    }

    private fun forgetHighRateSelection(saved: String) {
        if (!ProxyRateFilter.isHighRate(saved)) return
        runCatching {
            repository.updateSettings { if (it.proxySelectedNode == saved) it.copy(proxySelectedNode = "") else it }
        }
    }

    actual fun refreshSubscription(url: String) = enqueueLifecycle {
        val configured = configuredSubscriptionUrl(url)
        _state.update { it.copy(error = "") }
        refreshSubscriptionLocked(configured, resolveSubscriptionUrl(configured))
    }

    private suspend fun refreshSubscriptionLocked(configuredUrl: String, effectiveUrl: String) {
        val text = setupStep("无法下载或读取订阅") { fetchSubscription(effectiveUrl) }
        val previousSettings = setupStep("无法读取本机代理设置") { repository.settings.value }
        val previousCache = setupStep("无法备份本机订阅缓存") { readSubscriptionCacheBytes() }
        val current = _state.value
        val previousPayload = child?.takeIf { current.running && processAlive(it.process) }?.let { live ->
            setupStep("无法读取当前内核节点，未切换订阅") { checkNotNull(live.providerSnapshot).readText() }
        }
        val previousNode = current.selectedNode.ifBlank { previousSettings.proxySelectedNode }
        val previousManualSelection = userChoseNode
        val preferred = if (configuredSubscriptionUrl(previousSettings.proxySubscriptionUrl) == configuredUrl) {
            previousNode
        } else ""
        var cacheTouched = false
        var settingsCommitted = false
        currentCoroutineContext().ensureActive()
        try {
            stopProcessLocked()
            publishIdle(enabled = previousSettings.proxyEnabled)
            val candidate = prepareCoreLocked(text, preferred, listen = previousSettings.proxyEnabled)
            // A disabled proxy is validated by the same decoder and whitelist without opening a proxy listener.
            if (!previousSettings.proxyEnabled) stopProcessLocked()
            currentCoroutineContext().ensureActive()
            cacheTouched = true
            setupStep("无法写入本机订阅缓存") { writeCachedSubscription(effectiveUrl, text) }
            setupStep("无法保存本机代理设置") {
                repository.updateSettings {
                    it.copy(proxySubscriptionUrl = configuredUrl, proxySelectedNode = candidate.selected)
                }
            }
            settingsCommitted = true
            currentCoroutineContext().ensureActive()
            if (previousSettings.proxyEnabled) publishPreparedCoreLocked(candidate)
            _state.update { it.copy(subscriptionUrl = configuredUrl) }
        } catch (failure: Exception) {
            val restored = withContext(NonCancellable) {
                stopProcessLocked()
                val settingsRestored = !settingsCommitted || runCatching {
                    repository.updateSettings {
                        it.copy(
                            proxySubscriptionUrl = previousSettings.proxySubscriptionUrl,
                            proxySelectedNode = previousSettings.proxySelectedNode,
                        )
                    }
                }.isSuccess
                val cacheRestored = !cacheTouched || runCatching { restoreSubscriptionCache(previousCache) }.isSuccess
                val currentSettings = repository.settings.value
                _state.update { it.copy(subscriptionUrl = configuredSubscriptionUrl(currentSettings.proxySubscriptionUrl)) }
                publishIdle(enabled = currentSettings.proxyEnabled)
                val coreRestored = previousPayload == null || runCatching {
                    publishPreparedCoreLocked(prepareCoreLocked(previousPayload, previousNode, listen = true))
                    userChoseNode = previousManualSelection
                }.onFailure { stopProcessLocked() }.isSuccess
                settingsRestored && cacheRestored && coreRestored
            }
            if (failure is CancellationException) currentCoroutineContext().ensureActive()
            if (restored) throw failure
            throw ProxySetupException("${subscriptionError(failure)}；无法完整恢复原订阅，请重试")
        }
    }

    actual fun resetSubscription() = enqueueLifecycle {
        _state.update { it.copy(error = "") }
        val default = defaultSubscriptionUrl()
        if (default != null) {
            refreshSubscriptionLocked("", default)
            return@enqueueLifecycle
        }
        // A build without either default clears its local subscription on reset.
        val enabled = setupStep("无法清除本机代理设置") {
            repository.updateSettings {
                it.copy(proxySubscriptionUrl = "", proxySelectedNode = "", proxyDefaultApplied = false)
            }
            repository.settings.value.proxyEnabled
        }
        stopProcessLocked()
        _state.update { it.copy(subscriptionUrl = "") }
        publishIdle(enabled, "已清除订阅。$ADD_SUBSCRIPTION")
        setupStep("订阅设置已清除，但无法删除本机代理缓存") {
            val cache = subscriptionFile()
            cache.delete()
            check(!cache.baseFile.exists())
            val config = configFile()
            check(!config.exists() || config.delete())
        }
    }

    private suspend fun startLocked() {
        try {
            val settings = setupStep("无法读取本机代理设置") { repository.settings.value }
            val configured = configuredSubscriptionUrl(settings.proxySubscriptionUrl)
            _state.update { it.copy(subscriptionUrl = configured, enabled = settings.proxyEnabled) }
            forgetHighRateSelection(settings.proxySelectedNode)
            if (!settings.proxyEnabled) {
                if (child != null) stopProcessLocked()
                publishIdle(enabled = false, error = _state.value.error)
                return
            }
            if (_state.value.running && child?.process?.let(::processAlive) == true) return
            stopProcessLocked()
            publishIdle(enabled = true)
            val url = resolveSubscriptionUrl(configured)
            val cached = setupStep("无法读取本机订阅缓存") { readCachedSubscription(url) }
            val subscription = cached ?: setupStep("无法下载或读取订阅") { fetchSubscription(url) }
            val saved = settings.proxySelectedNode
            val prepared = prepareCoreLocked(subscription, saved, listen = true)
            currentCoroutineContext().ensureActive()
            if (cached == null) {
                setupStep("无法写入本机订阅缓存") { writeCachedSubscription(url, subscription) }
            }
            if (prepared.selected != saved) {
                runCatching {
                    repository.updateSettings {
                        if (it.proxySelectedNode == saved || it.proxySelectedNode.isBlank()) {
                            it.copy(proxySelectedNode = prepared.selected)
                        } else it
                    }
                }
            }
            publishPreparedCoreLocked(prepared)
        } catch (e: CancellationException) {
            stopProcessLocked()
            publishIdle(enabled = _state.value.enabled)
            throw e
        } catch (e: Exception) {
            // Never forward a native error, parser response or Throwable message to Logcat or the UI.
            val error = when (e) {
                is ProxySetupException, is SubscriptionException -> e.message.orEmpty()
                else -> "初始化内置代理状态失败，请重试"
            }
            Log.w(TAG, "内置代理启动失败：$error (${e.javaClass.simpleName})")
            stopProcessLocked()
            publishIdle(enabled = _state.value.enabled, error = error)
        }
    }

    private suspend fun prepareCoreLocked(subscription: String, preferred: String, listen: Boolean): PreparedCore {
        setupStep("无法准备本机代理存储目录") {
            val dir = workDir()
            check(dir.isDirectory || dir.mkdirs() || dir.isDirectory)
        }
        val payload = setupStep("无法解析订阅中的 Clash 节点") { EmbeddedProxyConfig.proxiesPayload(subscription) }
            ?: throw ProxySetupException("订阅缺少 Clash 节点，请检查订阅是否提供 Clash/Mihomo YAML 格式")
        val endpoint = setupStep("无法分配本机内核控制端口") {
            CoreEndpoint(findFreePort(), UUID.randomUUID().toString())
        }
        // The probe has no proxy listener, subscription policies/providers, or health checks.
        setupStep("无法生成或写入本机节点探测配置") {
            configFile().writeText(EmbeddedProxyConfig.probeConfig(payload, endpoint.port, endpoint.secret))
        }
        val launch = launchCore()
        val names = awaitProbeNodes(endpoint, launch)
        if (names.isEmpty()) throw ProxySetupException("订阅没有低于 3 倍或未标注倍率的可用代理节点")

        val mixedPort = if (listen) setupStep("无法分配本机代理端口") {
            generateSequence(::findFreePort).first { it != endpoint.port }
        } else 0
        val configuration = setupStep("无法生成或写入本机过滤配置") {
            // Never overwrite a provider watched by a running or terminating core.
            val snapshot = File.createTempFile("filtered-proxies-", ".yaml", workDir())
            checkNotNull(child).providerSnapshot = snapshot
            snapshot.writeText(EmbeddedProxyConfig.providerConfig(payload))
            configFile().also {
                it.writeText(EmbeddedProxyConfig.filteredConfig(endpoint.port, endpoint.secret, mixedPort, names, snapshot.name))
            }
        }
        apiRequest(
            endpoint = endpoint,
            operation = CoreOperation.RELOAD,
            body = """{"path":${JsonPrimitive(configuration.absolutePath)}}""",
            readTimeoutMillis = 25_000,
        )
        var selected = verifyFilteredGroup(endpoint, names)
        if (listen) verifyMixedListener(endpoint, mixedPort)
        if (preferred in names && preferred != selected) {
            applyNode(endpoint, preferred, names)
            selected = preferred
        }
        requireCoreRunning(launch, "验证代理配置")
        return PreparedCore(launch, endpoint, mixedPort, names, selected)
    }

    private fun publishPreparedCoreLocked(core: PreparedCore) {
        requireCoreRunning(core.launch, "启用代理配置")
        check(core.mixedPort > 0)
        eligibleNodes = core.names.toSet()
        activeEndpoint = core.endpoint
        ProxyRuntime.setActivePort(core.mixedPort)
        _state.update {
            it.copy(
                enabled = true,
                running = true,
                nodes = core.names.map { name -> ProxyNode(name = name) },
                selectedNode = core.selected,
                port = core.mixedPort,
                error = "",
                coreGeneration = it.coreGeneration + 1,
            )
        }
        startupMeasurementPending = true
    }

    private fun publishIdle(enabled: Boolean, error: String = "") {
        _state.update {
            it.copy(
                enabled = enabled,
                running = false,
                nodes = emptyList(),
                selectedNode = "",
                delays = emptyMap(),
                measuring = false,
                port = 0,
                error = error,
            )
        }
    }

    private fun appContext(): Context {
        val context = runCatching { AndroidAppContext.context }.getOrNull()
        return context ?: throw IllegalStateException("应用上下文未初始化")
    }

    private fun workDir(): File = File(appContext().filesDir, "proxy")

    private fun configuredSubscriptionUrl(url: String): String =
        url.trim().takeUnless { it == ProxyDefaults.SUBSCRIPTION_URL.trim() }.orEmpty()

    private fun resolveSubscriptionUrl(configured: String): String = configured.ifBlank {
        defaultSubscriptionUrl() ?: throw ProxySetupException(ADD_SUBSCRIPTION)
    }

    private fun defaultSubscriptionUrl(): String? = localDefaultSubscriptionUrl()
        ?: ProxyDefaults.SUBSCRIPTION_URL.trim().takeIf { it.isNotEmpty() }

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

    private fun readSubscriptionCacheBytes(): ByteArray? {
        val cache = subscriptionFile()
        return try {
            cache.openRead().use { it.readBytes() }
        } catch (e: FileNotFoundException) {
            if (cache.baseFile.exists()) throw e
            null
        }
    }

    private fun writeCachedSubscription(url: String, text: String) =
        writeSubscriptionCache((subscriptionMarker(url) + "\n" + text).toByteArray(Charsets.UTF_8))

    private fun writeSubscriptionCache(bytes: ByteArray) {
        val cache = subscriptionFile()
        val stream = cache.startWrite()
        try {
            stream.write(bytes)
            cache.finishWrite(stream)
        } catch (e: Exception) {
            cache.failWrite(stream)
            throw e
        }
        // Android's AtomicFile can report a failed rename in Logcat rather than throwing.
        check(readSubscriptionCacheBytes()?.contentEquals(bytes) == true)
    }

    private fun restoreSubscriptionCache(previous: ByteArray?) {
        val current = readSubscriptionCacheBytes()
        if (previous == null) {
            if (current != null) subscriptionFile().delete()
            check(readSubscriptionCacheBytes() == null)
        } else if (current == null || !current.contentEquals(previous)) {
            writeSubscriptionCache(previous)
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
        val launched = CoreChild(started)
        child = launched
        val logThread = Thread({
            runCatching {
                started.inputStream.use { input ->
                    // A parser error can print parts of private node definitions. Drain without logging.
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (input.read(buffer) != -1) { /* discard */ }
                }
            }
            // destroyForcibly() can return while the core still watches its provider.
            // Wait for this particular process, without keeping the lifecycle lock held.
            if (runCatching { started.waitFor() }.isSuccess) {
                scope.launch {
                    startStopMutex.withLock {
                        deleteSnapshot(launched)
                        if (child === launched) {
                            stopProcessLocked()
                            publishIdle(enabled = _state.value.enabled, error = "内置代理内核已退出，请重试")
                        }
                    }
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
        val running = child?.process ?: throw ProxySetupException("$stage 失败：内核进程未启动")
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
        val stopped = child
        child = null
        activeEndpoint = null
        eligibleNodes = emptySet()
        userChoseNode = false
        startupMeasurementPending = false
        delayJob?.cancel()
        delayJob = null
        ProxyRuntime.clear()
        val running = stopped?.process ?: return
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
        if (!processAlive(running)) deleteSnapshot(stopped)
    }

    private fun deleteSnapshot(stopped: CoreChild) {
        val snapshot = stopped.providerSnapshot ?: return
        if (runCatching { snapshot.delete() || !snapshot.exists() }.getOrDefault(false)) {
            stopped.providerSnapshot = null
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

    private fun applyNode(endpoint: CoreEndpoint, node: String, allowed: Collection<String>) {
        if (node !in allowed) throw ProxySetupException("这条线路不在可用代理节点中")
        val payload = """{"name":${JsonPrimitive(node)}}"""
        apiRequest(endpoint, CoreOperation.SELECT_NODE, payload)
        if (apiObject(endpoint, CoreOperation.READ_GROUP)["now"].stringValue() != node) {
            throw ProxySetupException("选择代理节点失败：内核未确认此节点")
        }
    }

    private fun applySelectionLocked(endpoint: CoreEndpoint, node: String) {
        // The core may accept the PUT before we can read it back. A proof attached to
        // the previously selected node must no longer be accepted, even for A -> B -> A.
        _state.update { it.copy(selectedNode = "", selectionRevision = it.selectionRevision + 1) }
        applyNode(endpoint, node, eligibleNodes)
        _state.update { it.copy(selectedNode = node) }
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

}
