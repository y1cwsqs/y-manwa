package com.liar.jmcomicplus.ui.startup

import com.liar.jmcomicplus.proxy.ProxyNode

fun main() {
    val hidden = listOf(
        "日本 01", "日本語・東京", "🇯🇵 样例 A", "直连_JP02", "ＪＰ03", "Osaka-3",
        "韓國 01", "韩国-02", "🇰🇷 样例 B", "KR03", "South Korea-2", "Seoul III", "한국 가정", "首爾 01",
        "📌 防丟失官網：样例", "放丢失官网", "提示｜建 議 : 请选择线路", "建議：示例", "感覺卡頓請切換", "感觉卡顿？",
    ).map { ProxyNode(it) } + ProxyNode("组合节点", isGroup = true)
    val visible = listOf(
        "香港 A", "台灣 B", "SG C", "美國 D", "  🇹🇼 台湾 E  ", "Singapore A", "JPRoute sample", "New York A", "JOR09", "KO Telecom",
    ).map { ProxyNode(it) }
    val nodes = hidden + visible
    val visibleWithoutResults = startupNodes(nodes, emptyMap())
    check(visibleWithoutResults == visible) { "Unexpected visible synthetic entries: $visibleWithoutResults" }
    check(startupNodes(hidden, emptyMap()).isEmpty())
    val delays = hidden.associate { it.name to 1 } + mapOf(
        "台灣 B" to 14, "香港 A" to 21, "SG C" to 0, "美國 D" to -1,
        "  🇹🇼 台湾 E  " to 14, "Singapore A" to Int.MAX_VALUE,
    )
    check(startupNodes(nodes, delays).map { it.name } == listOf(
        "台灣 B", "  🇹🇼 台湾 E  ", "香港 A", "Singapore A", "JPRoute sample", "New York A", "JOR09", "KO Telecom", "SG C", "美國 D",
    ))
    check(nodes.size == visible.size + hidden.size) // filtering never changes the subscription
    println("Startup node filters, unchanged node keys and delay order passed")
}
