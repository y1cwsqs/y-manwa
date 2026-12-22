package com.liar.jmcomicplus.proxy

/** 一条可选的代理线路；isGroup 表示它本身是策略组（自动选择/故障转移）。 */
data class ProxyNode(
    val name: String,
    val isGroup: Boolean = false,
)

/** 内置代理对外的 UI 状态。 */
data class ProxyUiState(
    val supported: Boolean = false,
    val enabled: Boolean = false,
    val running: Boolean = false,
    val busy: Boolean = false,
    val measuring: Boolean = false,
    val selectedNode: String = "",
    val nodes: List<ProxyNode> = emptyList(),
    val delays: Map<String, Int> = emptyMap(),
    val subscriptionUrl: String = "",
    val port: Int = 0,
    val error: String = "",
    // Changes exactly once when a test finishes, even on a timeout or unchanged results.
    val completedDelayTests: Long = 0,
)

object ProxyDefaults {
    // Public builds must never ship a subscription URL. Use device-local configuration instead.
    const val SUBSCRIPTION_URL = ""
}
