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

    /** 对当前分组内的全部线路测速（延迟，ms）。 */
    fun measureDelays()

    /** 重新拉取订阅并重启内核。 */
    fun refreshSubscription(url: String)

    /** 仅保存订阅链接（不触发拉取）。 */
    fun setSubscriptionUrl(url: String)

    /** 恢复内置默认订阅链接，清掉自定义订阅缓存并重启内核生效。 */
    fun resetSubscription()
}
