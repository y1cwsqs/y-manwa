package com.liar.jmcomicplus.proxy

import android.content.Context
import android.os.Build
import android.util.AtomicFile
import android.util.Log
import com.liar.jmcomicplus.data.network.AndroidAppContext
import com.liar.jmcomicplus.di.AppContainer
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.ServerSocket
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

    private val placeholderNode = Regex("^(剩余流量|距离下次重置|套餐到期)")
    private val builtInTypes = setOf(
        "compatible", "direct", "reject", "rejectdrop", "pass", "passrule", "dns",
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
                val selector = json.parseToJsonElement(
                    apiRequest(endpoint, "GET", "/proxies/${EmbeddedProxyConfig.GROUP}"),
                ) as? JsonObject
                if (selector?.get("now").stringValue() != name) {
                    throw ProxySetupException("代理内核未确认此节点")
                }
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
            val text = apiRequest(
                endpoint = endpoint,
                method = "GET",
                path = "/group/${EmbeddedProxyConfig.GROUP}/delay?timeout=6500&url=$target",
                readTimeoutMillis = 30_000,
                allowDelayTimeout = true,
            )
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
                    val effectiveUrl = resolveSubscriptionUrl(trimmed)
                    val text = fetchSubscription(effectiveUrl)
                    writeCachedSubscription(effectiveUrl, text)
                    repository.updateSettings {
                        it.copy(
                            proxySubscriptionUrl = trimmed,
                            proxySelectedNode = if (it.proxySubscriptionUrl.trim() == trimmed &&
                                !ProxyRateFilter.isHighRate(it.proxySelectedNode)
                            ) {
                                it.proxySelectedNode
                            } else {
                                ""
                            },
                        )
                    }
                    val enabled = repository.settings.value.proxyEnabled
                    _state.update { it.copy(subscriptionUrl = trimmed, busy = enabled) }
                    enabled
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

    actual fun resetSubscription() {
        scope.launch {
            if (runCatching { resolveSubscriptionUrl("") }.isSuccess) {
                refreshSubscription("") // An ignored, device-local default exists in this personal debug build.
                return@launch
            }
            startStopMutex.withLock {
                stopProcessLocked()
                repository.updateSettings { it.copy(proxySubscriptionUrl = "", proxySelectedNode = "", proxyDefaultApplied = false) }
                subscriptionFile().delete()
                configFile().delete()
                _state.value = ProxyUiState(
                    supported = true, enabled = repository.settings.value.proxyEnabled, error = "请先在本机添加自己的订阅",
                    completedDelayTests = _state.value.completedDelayTests,
                )
            }
        }
    }

    private suspend fun startInternal(restart: Boolean) {
        startStopMutex.withLock {
            if (_state.value.running && !restart && process?.let(::processAlive) == true) return
            val settings = runCatching { repository.settings.value }.getOrNull()
            if (settings == null || !settings.proxyEnabled) {
                _state.update { it.copy(enabled = false, running = false, busy = false) }
                return
            }
            stopProcessLocked()
            forgetHighRateSelection(settings.proxySelectedNode)
            _state.update {
                it.copy(
                    busy = true, error = "", running = false, nodes = emptyList(), selectedNode = "",
                    port = 0, delays = emptyMap(), measuring = false,
                )
            }
            try {
                workDir().mkdirs()
                val url = resolveSubscriptionUrl(settings.proxySubscriptionUrl)
                val subscription = readCachedSubscription(url) ?: fetchSubscription(url).also {
                    writeCachedSubscription(url, it)
                }
                val payload = EmbeddedProxyConfig.proxiesPayload(subscription)
                    ?: throw ProxySetupException("订阅缺少 Clash 节点")
                val endpoint = CoreEndpoint(findFreePort(), UUID.randomUUID().toString())
                // First let Mihomo parse the actual YAML names. This phase has no proxy listener,
                // no subscription policy/provider, and no health checks.
                configFile().writeText(buildProbeConfig(payload, endpoint))
                launchCore()
                awaitCoreReady(endpoint)
                val names = queryEligibleNames(endpoint)
                if (names.isEmpty()) throw ProxySetupException("订阅没有低于 3 倍或未标注倍率的可用代理节点")

                val mixedPort = generateSequence(::findFreePort).first { it != endpoint.port }
                val configuration = configFile().also { it.writeText(buildConfig(payload, names, mixedPort, endpoint)) }
                apiRequest(
                    endpoint = endpoint,
                    method = "PUT",
                    path = "/configs?force=true",
                    body = """{"path":${JsonPrimitive(configuration.absolutePath)}}""",
                    readTimeoutMillis = 25_000,
                )
                var selected = verifyFilteredGroup(endpoint, names)
                eligibleNodes = names.toSet()
                val saved = settings.proxySelectedNode
                if (saved in eligibleNodes && saved != selected) {
                    applyNode(endpoint, saved)
                    selected = saved
                }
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
                Log.w(TAG, "start failed (${e.javaClass.simpleName})")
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
                        error = when (e) {
                            is ProxySetupException, is SubscriptionException -> e.message.orEmpty()
                            else -> "内置代理启动失败，请检查订阅或重试"
                        },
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
        val local = try {
            appContext().assets.open(LOCAL_SUBSCRIPTION_ASSET).bufferedReader().use { it.readText().trim() }
        } catch (_: FileNotFoundException) {
            ""
        }
        return local.ifBlank { throw ProxySetupException("请先在本机添加自己的订阅") }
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

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }

    private fun launchCore() {
        val context = appContext()
        val binary = File(context.applicationInfo.nativeLibraryDir, "libmihomo.so")
        if (!binary.exists()) throw ProxySetupException("内置内核缺失")
        val arguments = listOf("-d", workDir().absolutePath, "-f", configFile().absolutePath)
        val started = try {
            ProcessBuilder(listOf(binary.absolutePath) + arguments)
                .apply { redirectErrorStream(true) }
                .start()
        } catch (_: IOException) {
            Log.w(TAG, "direct exec failed, retry with linker64")
            ProcessBuilder(listOf("/system/bin/linker64", binary.absolutePath) + arguments)
                .apply { redirectErrorStream(true) }
                .start()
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
    }

    private suspend fun awaitCoreReady(endpoint: CoreEndpoint) {
        val deadline = System.currentTimeMillis() + READY_TIMEOUT_MILLIS
        while (System.currentTimeMillis() < deadline) {
            val running = process ?: throw ProxySetupException("内核未启动")
            if (!processAlive(running)) {
                throw ProxySetupException("内核无法加载订阅中的代理节点")
            }
            val probe = runCatching { apiRequest(endpoint, "GET", "/version") }
            if (probe.isSuccess) return
            delay(250)
        }
        throw ProxySetupException("内核启动超时")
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

    private class ProxySetupException(message: String) : IllegalStateException(message)
    private class SubscriptionException(message: String) : IOException(message)

    private fun subscriptionError(error: Exception): String = when (error) {
        is SubscriptionException -> error.message ?: "订阅更新失败"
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
                throw SubscriptionException("订阅缺少 Clash 节点")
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
        method: String,
        path: String,
        body: String? = null,
        readTimeoutMillis: Int = 6_000,
        allowDelayTimeout: Boolean = false,
    ): String {
        val connection = URL("http://$API_HOST:${endpoint.port}$path")
            .openConnection(Proxy.NO_PROXY) as HttpURLConnection
        connection.connectTimeout = 2_500
        connection.readTimeout = readTimeoutMillis
        connection.requestMethod = method
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Authorization", "Bearer ${endpoint.secret}")
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            if (allowDelayTimeout && code == 504) return "{}"
            if (code !in 200..299) throw IllegalStateException("内核接口 HTTP $code")
            return connection.inputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun applyNode(endpoint: CoreEndpoint, node: String) {
        if (node !in eligibleNodes) throw ProxySetupException("这条线路不在可用代理节点中")
        val payload = """{"name":${JsonPrimitive(node)}}"""
        apiRequest(endpoint, "PUT", "/proxies/${EmbeddedProxyConfig.GROUP}", payload)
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

    private fun queryEligibleNames(endpoint: CoreEndpoint): List<String> {
        val root = json.parseToJsonElement(apiRequest(endpoint, "GET", "/proxies")) as? JsonObject
        val proxies = root?.get("proxies") as? JsonObject
            ?: throw ProxySetupException("无法读取内核代理节点")
        // Mihomo's built-in GLOBAL selector lists concrete root proxies in subscription order.
        val ordered = (proxies["GLOBAL"] as? JsonObject)?.memberNames()
            ?: throw ProxySetupException("无法读取内核代理节点")
        return ordered.filter { isEligibleProxy(it, proxies[it] as? JsonObject) }.distinct()
    }

    private fun verifyFilteredGroup(endpoint: CoreEndpoint, names: List<String>): String {
        val expected = names.toSet()
        val group = EmbeddedProxyConfig.GROUP
        val provider = EmbeddedProxyConfig.PROVIDER
        val groupResponse = json.parseToJsonElement(apiRequest(endpoint, "GET", "/proxies/$group")) as? JsonObject
        val actual = groupResponse?.memberNames()
        val selected = groupResponse?.get("now").stringValue()
        if (groupResponse?.get("type").stringValue() != "Selector" ||
            actual == null || actual.size != expected.size || actual.toSet() != expected ||
            selected == null || selected !in expected
        ) {
            throw ProxySetupException("内核代理线路过滤验证失败")
        }
        val providerResponse = json.parseToJsonElement(
            apiRequest(endpoint, "GET", "/providers/proxies/$provider"),
        ) as? JsonObject
        val rows = providerResponse?.get("proxies") as? JsonArray
        val verified = rows?.mapNotNull { element ->
            val details = element as? JsonObject ?: return@mapNotNull null
            val name = details["name"].stringValue() ?: return@mapNotNull null
            name.takeIf { isEligibleProxy(it, details) }
        }
        if (rows == null || verified == null || rows.size != expected.size || verified.toSet() != expected) {
            throw ProxySetupException("内核代理线路过滤验证失败")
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
