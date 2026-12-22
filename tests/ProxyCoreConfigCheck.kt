package com.liar.jmcomicplus.proxy

import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val HOST = "127.0.0.1"
private const val CORE_VERSION = "v1.19.35"
private val groupPath = "/proxies/${EmbeddedProxyConfig.GROUP}"
private val providerPath = "/providers/proxies/${EmbeddedProxyConfig.PROVIDER}"

private data class Node(val name: String, val extra: String = "")

private fun subscription(nodes: List<Node>): String = buildString {
    appendLine("proxies:")
    for ((name, extra) in nodes) {
        appendLine("  - name: ${JsonPrimitive(name)}")
        appendLine("    type: socks5")
        appendLine("    server: $HOST")
        appendLine("    port: 9")
        if (extra.isNotEmpty()) appendLine("    $extra")
    }
}

private fun port(): Int = ServerSocket().use {
    it.bind(InetSocketAddress(HOST, 0))
    it.localPort
}

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.members(key: String): List<String> = (this[key] as JsonArray).map {
    (it as JsonPrimitive).content
}

private class Core(private val port: Int, private val secret: String) {
    fun request(path: String, body: String? = null): Pair<Int, JsonObject?> {
        val connection = URI("http://$HOST:$port$path").toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection
        connection.connectTimeout = 500
        connection.readTimeout = 10_000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Authorization", "Bearer $secret")
        return try {
            if (body != null) {
                connection.requestMethod = "PUT"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val json = if (status == 200) connection.inputStream.bufferedReader().use {
                Json.parseToJsonElement(it.readText()) as JsonObject
            } else null
            status to json
        } finally {
            connection.disconnect()
        }
    }

    fun read(path: String): JsonObject {
        val (status, json) = request(path)
        check(status == 200 && json != null) { "GET $path returned HTTP $status" }
        return json
    }
}

private fun awaitProbe(core: Core, process: Process, nodes: List<Node>, case: String) {
    val expected = nodes.map(Node::name).toSet()
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
    while (System.nanoTime() < deadline) {
        check(process.isAlive) { "$case: probe core exited before becoming ready (exit ${process.exitValue()})" }
        try {
            val version = core.request("/version").second?.string("version")
            if (version != null) {
                check(version == CORE_VERSION) { "Expected official Mihomo $CORE_VERSION, got $version" }
                val proxies = core.request("/proxies").second?.get("proxies") as? JsonObject
                val global = proxies?.get("GLOBAL") as? JsonObject
                if (global != null && global.members("all").containsAll(expected)) return
            }
        } catch (_: IOException) {
            // The controller can start answering before the initial proxy snapshot is installed.
        }
        Thread.sleep(100)
    }
    error("$case: probe did not expose all expected synthetic nodes")
}

private fun checkNoDirectFallback(mixedPort: Int) = ServerSocket().use { target ->
    target.bind(InetSocketAddress(HOST, 0))
    target.soTimeout = 250
    Socket(Proxy.NO_PROXY).use { client ->
        client.connect(InetSocketAddress(HOST, mixedPort), 1_000)
        client.soTimeout = 2_000
        val authority = "$HOST:${target.localPort}"
        // CONNECT returns 200 before routing; absolute-form HTTP waits for the outbound result.
        client.getOutputStream().write("GET http://$authority/ HTTP/1.1\r\nHost: $authority\r\n\r\n".toByteArray(Charsets.US_ASCII))
        val statusLine = client.getInputStream().bufferedReader(Charsets.US_ASCII).readLine()
        check(statusLine?.split(' ')?.getOrNull(1) == "502") { "Empty provider did not reject the synthetic request" }
    }
    try {
        target.accept().close()
        error("Empty provider unexpectedly dialed the loopback target")
    } catch (_: SocketTimeoutException) {
        // The test listener must not receive a connection through DIRECT.
    }
}

private fun checkReload(binary: Path, root: Path, case: String, nodes: List<Node>, names: List<String>, empty: Boolean = false) {
    val home = Files.createTempDirectory(root, "$case-")
    val config = home.resolve("config.yaml")
    val controlPort = port()
    val mixedPort = generateSequence(::port).first { it != controlPort }
    val secret = UUID.randomUUID().toString()
    val payload = checkNotNull(EmbeddedProxyConfig.proxiesPayload(subscription(nodes)))
    Files.writeString(config, EmbeddedProxyConfig.probeConfig(payload, controlPort, secret))
    val process = ProcessBuilder(binary.toString(), "-d", home.toString(), "-f", config.toString())
        .directory(home.toFile())
        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .apply { environment().keys.removeIf { it.startsWith("CLASH_", ignoreCase = true) } }
        .start()
    try {
        val core = Core(controlPort, secret)
        awaitProbe(core, process, nodes, case)

        val providerFile = Files.createTempFile(home, "synthetic-provider-", ".yaml")
        Files.writeString(providerFile, EmbeddedProxyConfig.providerConfig(payload))
        Files.writeString(config, EmbeddedProxyConfig.filteredConfig(controlPort, secret, mixedPort, names, providerFile.fileName.toString()))
        val reload = core.request("/configs?force=true", """{"path":${JsonPrimitive(config.toString())}}""").first
        check(reload == 204) { "$case: reload returned HTTP $reload, expected 204" }

        val group = core.read(groupPath)
        val provider = core.read(providerPath)
        check(group.string("type") == "Selector") { "$case: unexpected group type" }
        check(provider.string("vehicleType") == "File") { "$case: expected a local file provider" }
        val rows = provider["proxies"] as JsonArray
        val members = group.members("all")
        if (empty) {
            check(rows.isEmpty()) { "$case: expected an empty provider" }
            check(members == listOf("REJECT") && group.string("now") == "REJECT") { "$case: empty provider did not fail closed" }
        } else {
            val actual = rows.map { row ->
                val details = row as JsonObject
                check(details.string("dialer-proxy") == "") { "$case: expected a concrete node with no dialer alias" }
                checkNotNull(details.string("name"))
            }
            check(actual.size == names.size && actual.toSet() == names.toSet()) { "$case: provider differs from whitelist" }
            check(members.size == names.size && members.toSet() == names.toSet()) { "$case: selector differs from whitelist" }
            check(group.string("now") in names) { "$case: selector is not using an allowed node" }
        }
        check(core.read("/configs").string("mixed-port")?.toIntOrNull() == mixedPort) { "$case: wrong active mixed port" }
        Socket(Proxy.NO_PROXY).use { it.connect(InetSocketAddress(HOST, mixedPort), 1_000) }
        if (empty) checkNoDirectFallback(mixedPort)
        println("PASS $case")
    } finally {
        process.destroy()
        if (!process.waitFor(3, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            check(process.waitFor(3, TimeUnit.SECONDS)) { "$case: could not stop isolated Mihomo" }
        }
    }
}

fun main(args: Array<String>) {
    require(args.size == 2) { "Expected paths to the official Mihomo executable and a scratch directory" }
    val binary = Path.of(args[0]).toAbsolutePath()
    val root = Path.of(args[1]).toAbsolutePath()
    checkReload(binary, root, "normal", listOf(Node("Synthetic basic")), listOf("Synthetic basic"))
    val low = "Synthetic 2x"
    val high = "Synthetic 3x"
    check(!ProxyRateFilter.isHighRate(low) && ProxyRateFilter.isHighRate(high))
    checkReload(binary, root, "null-and-high-rate", listOf(Node(low, "optional-unused: null"), Node(high, "dialer-proxy: ~")), listOf(low))
    val special = "🇸🇬 测试[1](a)+.?^${'$'}|\\`{2}"
    checkReload(binary, root, "unicode-exact-match", listOf(Node(special), Node("${special} nearby"), Node("🇸🇬 测试1a")), listOf(special))
    checkReload(binary, root, "empty-provider-reject", listOf(Node(high)), listOf("Missing synthetic node"), empty = true)
}
