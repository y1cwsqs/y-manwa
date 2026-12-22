package com.liar.jmcomicplus.proxy

import kotlinx.coroutines.flow.StateFlow

/**
 * 内置代理控制入口。
 *
 * Android 端由内置 mihomo 内核实现；其他平台为占位实现（supported = false）。
 */
expect object ProxyController {

    val state: StateFlow<ProxyUiState>

    /** App 启动时调用，若设置里已开启代理则自动拉起内核。 */
    fun ensureStarted()

    fun setEnabled(enabled: Boolean)

    /** 切换线路（对应订阅里的 select 分组）。 */
    fun selectNode(name: String)

    /** Wait for the core to confirm this exact node, including an explicit re-selection. */
    internal suspend fun activateNode(name: String): Boolean

    /** 对当前分组内的全部线路测速（延迟，ms）。 */
    fun measureDelays()

    /** 验证并保存订阅；代理启用时重启内核。 */
    fun refreshSubscription(url: String)

    /** 验证并恢复当前构建的默认订阅。 */
    fun resetSubscription()
}
