package com.liar.jmcomicplus.ui.navigation

import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.ui.nicecat.BAOZI_MANGA_HOST
import com.liar.jmcomicplus.ui.nicecat.JM_WEB_HOST
import com.liar.jmcomicplus.ui.nicecat.NICECAT_HOST
import com.liar.jmcomicplus.ui.nicecat.NOYMANGA_HOST
import com.liar.jmcomicplus.ui.nicecat.PICA_WEB_HOST

/** This source uses an official web page instead of the native content registry. */
internal const val PICA_WEB_SOURCE = "picaweb"
internal const val BAOZI_MANGA_SOURCE = ComicSources.BAOZI

/** 启动「选择内容」页的一个内容入口。 */
data class ContentSourceEntry(
    val id: String,
    val name: String,
    val domain: String,
    /** 是否已接入可用；false 仅展示入口，暂不可进入。 */
    val available: Boolean,
    /** 所属分组：漫画内容 / 动画内容。 */
    val group: String = "漫画内容",
    val webOnly: Boolean = false,
)

/**
 * 多合一内容入口列表。后期接入新平台在此追加即可（如腾讯漫画 comic.qq.com、哔哩哔哩漫画 manga.bilibili.com）。
 * 未接入原生数据或官网网页的站点标记为不可用。
 */
val contentSourceEntries = listOf(
    ContentSourceEntry("manwa", "漫蛙", "manwa.cc", available = true),
    ContentSourceEntry("jm18", "禁漫天堂", JM_WEB_HOST, available = true),
    ContentSourceEntry("manga18fx", "Manga18FX", "manga18fx.com", available = true),
    ContentSourceEntry(ComicSources.WNACG, "绅士漫画", "wnacglink.com", available = true),
    ContentSourceEntry(ComicSources.NHENTAI, "nhentai", "nhentai.net", available = true),
    ContentSourceEntry(ComicSources.NICECAT, "NiceCat", NICECAT_HOST, available = true),
    ContentSourceEntry(ComicSources.NOYMANGA, "NoyAcg", NOYMANGA_HOST, available = true),
    ContentSourceEntry(BAOZI_MANGA_SOURCE, "包子漫画", BAOZI_MANGA_HOST, available = true),
    ContentSourceEntry(PICA_WEB_SOURCE, "哔咔漫画", PICA_WEB_HOST, available = true, webOnly = true),
    // 以下两个仅有入口与 tab 定义，数据层未实现，标记为不可用（显示"即将上线"）。
    ContentSourceEntry("mangaball", "MangaBall", "mangaball.com", available = false),
    ContentSourceEntry("hipmh", "嬉皮漫画", "m.hipmh.com", available = false),
)

/** 按 id 查内容源名称，找不到时回退到漫蛙。 */
fun contentSourceName(id: String): String =
    contentSourceEntries.firstOrNull { it.id == id }?.name ?: "漫蛙"

internal fun isOfficialWebSource(id: String): Boolean =
    contentSourceEntries.any { it.id == id && it.available && it.webOnly }
