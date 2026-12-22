package com.liar.jmcomicplus.proxy

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual object ProxyController {
    actual val state: StateFlow<ProxyUiState> = MutableStateFlow(ProxyUiState()).asStateFlow()
    actual fun ensureStarted() = Unit
    actual fun setEnabled(enabled: Boolean) = Unit
    actual fun selectNode(name: String) = Unit
    internal actual suspend fun activateNode(name: String) = false
    actual fun measureDelays() = Unit
    actual fun refreshSubscription(url: String) = Unit
    actual fun resetSubscription() = Unit
}
