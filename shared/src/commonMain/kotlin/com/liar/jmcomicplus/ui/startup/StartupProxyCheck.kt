package com.liar.jmcomicplus.ui.startup

import com.liar.jmcomicplus.data.network.httpClientProxyOnly
import com.liar.jmcomicplus.proxy.ProxyController
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException

/** The controller acknowledgement alone doesn't mean the remote node can carry HTTPS traffic. */
internal suspend fun verifyStartupProxy(name: String): Boolean {
    val initial = ProxyController.state.value
    if (!initial.running || initial.selectedNode != name || initial.port !in 1..65535) return false
    val client = httpClientProxyOnly {
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 4_000
            socketTimeoutMillis = 5_000
            requestTimeoutMillis = 6_000
        }
    }
    suspend fun check(url: String, acceptable: suspend (HttpResponse) -> Boolean): Boolean = try {
        acceptable(client.get(url))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
    try {
        val verified = check("https://www.gstatic.com/generate_204") { it.status.value == 204 } ||
            check("https://captive.apple.com/hotspot-detect.html") {
                it.status.value == 200 && "<TITLE>Success</TITLE>" in it.bodyAsText()
            }
        val current = ProxyController.state.value
        return verified && current.enabled && current.running && !current.busy &&
            current.port == initial.port && current.selectedNode == name
    } finally {
        client.close()
    }
}
