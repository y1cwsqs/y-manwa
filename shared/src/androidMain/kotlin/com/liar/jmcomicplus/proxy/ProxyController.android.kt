package com.liar.jmcomicplus.proxy

import android.content.Context
import android.os.Build
import android.util.Log
import com.liar.jmcomicplus.data.network.AndroidAppContext
import com.liar.jmcomicplus.di.AppContainer
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.ServerSocket
import java.net.URL
import java.net.URLEncoder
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 内置 mihomo 内核：负责拉取订阅、生成配置、拉起/停止内核，并通过 Clash API 查询与切换线路。
 */
actual object ProxyController {

    private const val TAG = "EmbeddedProxy"
    private const val API_SECRET = "jmcomicplus-local"
    private const val API_HOST = "127.0.0.1"
    private const val READY_TIMEOUT_MILLIS = 25_000L
    private const val DELAY_TEST_URL = "http://www.gstatic.com/generate_204"

    private val placeholderNode = Regex("^(剩余流量|距离下次重置|套餐到期)")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val startStopMutex = Mutex()

    private val _state = MutableStateFlow(ProxyUiState(supported = true, subscriptionUrl = ProxyDefaults.SUBSCRIPTION_URL))
    actual val state: StateFlow<ProxyUiState> = _state.asStateFlow()

    private var process: Process? = null

    @Volatile
    private var apiPort: Int = 0

    @Volatile
    private var proxyPort: Int = 0

    @Volatile
    private var groupName: String = ""

    private val repository get() = AppContainer.repository

    actual fun ensureStarted() {
        scope.launch {
            val settings = runCatching { repository.settings.value }.getOrNull() ?: return@launch
            _state.update {
                it.copy(
                    enabled = settings.proxyEnabled,
                    subscriptionUrl = settings.proxySubscriptionUrl,
                    selectedNode = settings.proxySelectedNode,
                )
            }
            if (settings.proxyEnabled) {
                startInternal(restart = true)
            }
        }
    }

    actual fun setEnabled(enabled: Boolean) {
        runCatching { repository.updateSettings { it.copy(proxyEnabled = enabled) } }
        _state.update { it.copy(enabled = enabled) }
        scope.launch {
            if (enabled) startInternal(restart = true) else stopAndIdle()
        }
    }

    actual fun selectNode(name: String) {
        val target = name.trim()
        if (target.isEmpty()) return
        scope.launch {
            if (!_state.value.running) return@launch
            try {
                applyNode(groupName, target)
                runCatching { repository.updateSettings { it.copy(proxySelectedNode = target) } }
                _state.update { it.copy(selectedNode = target, error = "") }
                measureNodeInternal(target)
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "切换线路失败") }
            }
        }
    }

    actual fun measureDelays() {
        scope.launch { measureDelaysInternal() }
    }

    private suspend fun measureDelaysInternal() {
        if (!_state.value.running || groupName.isBlank()) return
        if (_state.value.measuring) return
        _state.update { it.copy(measuring = true) }
        try {
            val group = URLEncoder.encode(groupName, "UTF-8").replace("+", "%20")
            val target = URLEncoder.encode(DELAY_TEST_URL, "UTF-8").replace("+", "%20")
            val text = apiRequest(
                method = "GET",
                path = "/group/$group/delay?timeout=5000&url=$target",
                readTimeoutMillis = 30_000,
            )
            val measured = runCatching {
                (json.parseToJsonElement(text) as? JsonObject)?.mapNotNull { (name, value) ->
                    val delay = (value as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                    if (delay == null) null else name to delay
                }?.toMap().orEmpty()
            }.getOrDefault(emptyMap())
            val delays = _state.value.nodes.associate { it.name to (measured[it.name] ?: -1) }
            _state.update { it.copy(delays = delays, measuring = false) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "delay test failed", e)
            _state.update { it.copy(measuring = false) }
        }
    }

    private suspend fun measureNodeInternal(name: String) {
        if (!_state.value.running) return
        val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        val target = URLEncoder.encode(DELAY_TEST_URL, "UTF-8").replace("+", "%20")
        val delay = runCatching {
            val text = apiRequest(
                method = "GET",
                path = "/proxies/$encoded/delay?timeout=5000&url=$target",
                readTimeoutMillis = 15_000,
            )
            (json.parseToJsonElement(text) as? JsonObject)
                ?.get("delay")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        }.getOrNull() ?: -1
        _state.update { it.copy(delays = it.delays + (name to delay)) }
    }

    actual fun refreshSubscription(url: String) {
        val trimmed = url.trim()
        runCatching { repository.updateSettings { it.copy(proxySubscriptionUrl = trimmed) } }
        _state.update { it.copy(subscriptionUrl = trimmed) }
        scope.launch {
            _state.update { it.copy(busy = true, error = "") }
            try {
                val text = fetchSubscription(trimmed)
                workDir().mkdirs()
                subscriptionFile().writeText(text)
                if (_state.value.enabled) {
                    startInternal(restart = true)
                } else {
                    _state.update { it.copy(busy = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = e.message ?: "订阅更新失败") }
            }
        }
    }

    actual fun setSubscriptionUrl(url: String) {
        val trimmed = url.trim()
        val previous = runCatching { repository.settings.value.proxySubscriptionUrl }.getOrDefault("")
        runCatching { repository.updateSettings { it.copy(proxySubscriptionUrl = trimmed) } }
        _state.update { it.copy(subscriptionUrl = trimmed) }
        if (trimmed != previous.trim()) {
            runCatching { subscriptionFile().delete() }
        }
    }

    actual fun resetSubscription() {
        val default = ProxyDefaults.SUBSCRIPTION_URL
        runCatching { repository.updateSettings { it.copy(proxySubscriptionUrl = default) } }
        runCatching { subscriptionFile().delete() }
        _state.update { it.copy(subscriptionUrl = default, error = "") }
        scope.launch {
            if (_state.value.enabled) {
                startInternal(restart = true)
            }
        }
    }

    private suspend fun startInternal(restart: Boolean) {
        startStopMutex.withLock {
            if (_state.value.running && !restart) return
            val settings = runCatching { repository.settings.value }.getOrNull()
            if (settings == null || !settings.proxyEnabled) {
                _state.update { it.copy(enabled = false, running = false, busy = false) }
                return
            }
            stopProcessLocked()
            _state.update { it.copy(busy = true, error = "", running = false, delays = emptyMap(), measuring = false) }
            try {
                workDir().mkdirs()
                if (!subscriptionFile().exists()) {
                    val text = fetchSubscription(settings.proxySubscriptionUrl.trim())
                    subscriptionFile().writeText(text)
                }
                val subscription = subscriptionFile().readText()
                val group = parseSelectGroup(subscription)
                    ?: throw IllegalStateException("订阅中没有可用的 select 分组")
                groupName = group
                proxyPort = findFreePort()
                apiPort = findFreePort()
                configFile().writeText(buildConfig(subscription, group, proxyPort, apiPort))
                logFile().writeText("")
                launchCore()
                awaitCoreReady()
                ProxyRuntime.setActivePort(proxyPort)
                if (settings.proxySelectedNode.isNotBlank()) {
                    runCatching { applyNode(group, settings.proxySelectedNode) }
                }
                val nodes = queryNodes()
                val selected = querySelected()
                _state.update {
                    it.copy(
                        enabled = true,
                        running = true,
                        busy = false,
                        nodes = nodes,
                        selectedNode = selected.ifBlank { settings.proxySelectedNode },
                        port = proxyPort,
                        error = "",
                    )
                }
                scope.launch { measureDelaysInternal() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "start failed", e)
                stopProcessLocked()
                _state.update {
                    it.copy(
                        running = false,
                        busy = false,
                        nodes = emptyList(),
                        delays = emptyMap(),
                        measuring = false,
                        port = 0,
                        error = e.message ?: "启动失败",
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

    private fun subscriptionFile(): File = File(workDir(), "subscription.yaml")

    private fun configFile(): File = File(workDir(), "config.yaml")

    private fun logFile(): File = File(workDir(), "mihomo.log")

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }

    private fun launchCore() {
        val context = appContext()
        val binary = File(context.applicationInfo.nativeLibraryDir, "libmihomo.so")
        if (!binary.exists()) throw IllegalStateException("内置内核缺失")
        val arguments = listOf("-d", workDir().absolutePath, "-f", configFile().absolutePath)
        val started = try {
            ProcessBuilder(listOf(binary.absolutePath) + arguments)
                .apply { redirectErrorStream(true) }
                .start()
        } catch (e: IOException) {
            Log.w(TAG, "direct exec failed, retry with linker64", e)
            ProcessBuilder(listOf("/system/bin/linker64", binary.absolutePath) + arguments)
                .apply { redirectErrorStream(true) }
                .start()
        }
        process = started
        val logThread = Thread({
            runCatching {
                started.inputStream.use { input ->
                    FileOutputStream(logFile(), true).use { output -> input.copyTo(output) }
                }
            }
        }, "mihomo-log")
        logThread.isDaemon = true
        logThread.start()
    }

    private suspend fun awaitCoreReady() {
        val deadline = System.currentTimeMillis() + READY_TIMEOUT_MILLIS
        var attempts = 0
        var lastError = ""
        while (System.currentTimeMillis() < deadline) {
            val running = process ?: throw IllegalStateException("内核未启动")
            if (!processAlive(running)) {
                throw IllegalStateException("内核退出：${logTail()}")
            }
            val probe = runCatching { apiRequest("GET", "/version") }
            if (probe.isSuccess) return
            attempts++
            lastError = probe.exceptionOrNull()?.message.orEmpty()
            if (attempts <= 3) {
                Log.w(TAG, "api probe failed (#$attempts): $lastError")
            }
            delay(250)
        }
        throw IllegalStateException("内核启动超时：$lastError")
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
        apiPort = 0
        proxyPort = 0
    }

    private fun logTail(): String = runCatching {
        val file = logFile()
        if (!file.exists()) "" else file.readText().takeLast(800)
    }.getOrDefault("")

    private fun fetchSubscription(url: String): String {
        if (url.isBlank()) throw IllegalStateException("订阅链接为空")
        val connection = URL(url).openConnection(Proxy.NO_PROXY) as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 25_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "clash-verge/v2.5.10")
        connection.setRequestProperty("Accept", "*/*")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("订阅请求失败 HTTP $code")
            val text = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            if (!text.contains("proxies:")) throw IllegalStateException("订阅内容不是 Clash 配置")
            return text
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun apiRequest(
        method: String,
        path: String,
        body: String? = null,
        readTimeoutMillis: Int = 6_000,
    ): String {
        val connection = URL("http://$API_HOST:$apiPort$path")
            .openConnection(Proxy.NO_PROXY) as HttpURLConnection
        connection.connectTimeout = 2_500
        connection.readTimeout = readTimeoutMillis
        connection.requestMethod = method
        connection.setRequestProperty("Authorization", "Bearer $API_SECRET")
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("内核接口 $code：$text")
            return text
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun applyNode(group: String, node: String) {
        val encodedGroup = URLEncoder.encode(group, "UTF-8").replace("+", "%20")
        val payload = """{"name":${JsonPrimitive(node)}}"""
        apiRequest("PUT", "/proxies/$encodedGroup", payload)
    }

    private fun queryNodes(): List<ProxyNode> {
        val root = runCatching {
            json.parseToJsonElement(apiRequest("GET", "/proxies")) as? JsonObject
        }.getOrNull() ?: return emptyList()
        val proxies = root["proxies"]?.jsonObject ?: return emptyList()
        val group = proxies[groupName]?.jsonObject ?: return emptyList()
        val all = group["all"]?.jsonArray ?: return emptyList()
        return all.mapNotNull { element ->
            val name = (element as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val type = proxies[name]?.jsonObject
                ?.get("type")?.jsonPrimitive?.contentOrNull
                .orEmpty()
            val isGroup = isPolicyGroup(type)
            if (!isGroup && placeholderNode.containsMatchIn(name)) return@mapNotNull null
            ProxyNode(name = name, isGroup = isGroup)
        }
    }

    private fun querySelected(): String {
        val root = runCatching {
            json.parseToJsonElement(apiRequest("GET", "/proxies")) as? JsonObject
        }.getOrNull() ?: return ""
        val group = root["proxies"]?.jsonObject?.get(groupName)?.jsonObject ?: return ""
        return group["now"]?.jsonPrimitive?.contentOrNull.orEmpty()
    }

    private fun isPolicyGroup(type: String): Boolean =
        type.equals("Selector", ignoreCase = true) ||
            type.equals("URLTest", ignoreCase = true) ||
            type.equals("Fallback", ignoreCase = true) ||
            type.equals("LoadBalance", ignoreCase = true) ||
            type.equals("Relay", ignoreCase = true)

    private fun parseSelectGroup(subscription: String): String? {
        val block = extractTopLevelBlock(subscription, "proxy-groups") ?: return null
        Regex("""name:\s*'([^']+)'\s*,\s*type:\s*select""").find(block)?.let {
            return it.groupValues[1].trim()
        }
        Regex("""name:\s*([^,}]+?)\s*,\s*type:\s*select""").find(block)?.let {
            return it.groupValues[1].trim()
        }
        return null
    }

    private fun buildConfig(
        subscription: String,
        group: String,
        mixedPort: Int,
        controllerPort: Int,
    ): String {
        val proxies = extractTopLevelBlock(subscription, "proxies")
            ?: throw IllegalStateException("订阅缺少 proxies")
        val groups = extractTopLevelBlock(subscription, "proxy-groups")
            ?: throw IllegalStateException("订阅缺少 proxy-groups")
        return buildString {
            appendLine("mixed-port: $mixedPort")
            appendLine("allow-lan: false")
            appendLine("mode: rule")
            appendLine("log-level: info")
            appendLine("external-controller: $API_HOST:$controllerPort")
            appendLine("secret: \"$API_SECRET\"")
            appendLine("unified-delay: true")
            appendLine("tcp-concurrent: true")
            appendLine("dns:")
            appendLine("  enable: false")
            append(proxies)
            append(groups)
            appendLine("rules:")
            appendLine("  - 'MATCH,$group'")
        }
    }

    private fun extractTopLevelBlock(yaml: String, key: String): String? {
        val lines = yaml.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val start = lines.indexOfFirst { it == "$key:" }
        if (start < 0) return null
        val builder = StringBuilder()
        builder.append(key).append(':').append('\n')
        var index = start + 1
        while (index < lines.size) {
            val line = lines[index]
            if (line.isNotEmpty() && !line.startsWith(" ") && !line.startsWith("\t")) break
            builder.append(line).append('\n')
            index++
        }
        return builder.toString()
    }
}
