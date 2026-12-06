package com.liar.jmcomicplus.ui.navigation

/** 启动「选择内容」页的一个内容入口。 */
data class ContentSourceEntry(
    val id: String,
    val name: String,
    val domain: String,
    /** 是否已接入可用；false 仅展示入口，暂不可进入。 */
    val available: Boolean,
    /** 所属分组：漫画内容 / 动画内容。 */
    val group: String = "漫画内容",
)

/**
 * 多合一内容入口列表。后期接入新平台在此追加即可（如腾讯漫画 comic.qq.com、哔哩哔哩漫画 manga.bilibili.com）。
 * 目前接入的是漫蛙（manwa）、Manga18FX（manga18fx）与 MangaBall（mangaball）。
 */
val contentSourceEntries = listOf(
    ContentSourceEntry("manwa", "漫蛙", "manwa.cc", available = true),
    ContentSourceEntry("jm18", "禁漫天堂", "18comic.vip", available = true),
    // 以下三个仅有入口与 tab 定义，数据层未实现，标记为不可用（显示"即将上线"）。
    ContentSourceEntry("manga18fx", "Manga18FX", "manga18fx.com", available = false),
    ContentSourceEntry("mangaball", "MangaBall", "mangaball.com", available = false),
    ContentSourceEntry("hipmh", "嬉皮漫画", "m.hipmh.com", available = false),
)

/** 按 id 查内容源名称，找不到时回退到漫蛙。 */
fun contentSourceName(id: String): String =
    contentSourceEntries.firstOrNull { it.id == id }?.name ?: "漫蛙"
