package com.liar.jmcomicplus.proxy

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** iOS 端暂不支持内置代理。 */
actual object ProxyController {

    actual val state: StateFlow<ProxyUiState> =
        MutableStateFlow(ProxyUiState(supported = false)).asStateFlow()

    actual fun ensureStarted() = Unit

    actual fun setEnabled(enabled: Boolean) = Unit

    actual fun selectNode(name: String) = Unit

    internal actual suspend fun activateNode(name: String) = false

    actual fun measureDelays() = Unit

    actual fun refreshSubscription(url: String) = Unit

    actual fun resetSubscription() = Unit
}
