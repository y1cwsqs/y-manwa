package com.liar.jmcomicplus.ui.startup

import com.liar.jmcomicplus.data.network.httpClientProxyOnly
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.proxy.ProxyUiState
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException

/** The controller acknowledgement alone doesn't mean the remote node can carry HTTPS traffic. */
internal suspend fun verifyStartupProxy(name: String, generation: Long): ProxyUiState? {
    val initial = ProxyController.state.value
    if (!initial.hasActiveRoute || initial.coreGeneration != generation || initial.selectedNode != name) return null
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
            ProxyController.state.value.hasSameActiveRoute(initial) && check("https://captive.apple.com/hotspot-detect.html") {
                it.status.value == 200 && "<TITLE>Success</TITLE>" in it.bodyAsText()
            }
        return initial.takeIf { verified && ProxyController.state.value.hasSameActiveRoute(it) }
    } finally {
        client.close()
    }
}
