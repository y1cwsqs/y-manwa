package com.liar.jmcomicplus.data.network

import com.liar.jmcomicplus.data.network.baozi.BaoziApi
import com.liar.jmcomicplus.data.network.baozi.isBaoziId
import com.liar.jmcomicplus.data.network.hipmh.HipmhApi
import com.liar.jmcomicplus.data.network.hipmh.isHipmhId
import com.liar.jmcomicplus.data.network.mangaball.MangaBallApi
import com.liar.jmcomicplus.data.network.mangaball.isMangaBallId
import com.liar.jmcomicplus.data.network.manga18fx.Manga18fxApi
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.data.network.nhentai.NhentaiApi
import com.liar.jmcomicplus.data.network.nhentai.nhentaiGalleryId
import com.liar.jmcomicplus.data.network.nicecat.NiceCatApi
import com.liar.jmcomicplus.data.network.nicecat.isNiceCatId
import com.liar.jmcomicplus.data.network.noymanga.NoyMangaApi
import com.liar.jmcomicplus.data.network.noymanga.noyMangaBookId
import com.liar.jmcomicplus.data.network.wnacg.WnacgApi
import com.liar.jmcomicplus.data.network.wnacg.wnacgAlbumId

/**
 * 内容源注册表。
 *
 * id 区间约定（[byKey] / [forComicId] / [forChapterId] 靠它判断走哪个源）：
 * - 漫蛙：**负数**（-1 ~ -1999999）
 * - 禁漫：**正数**
 * - Manga18FX：**-2000000 ~ -2999999**
 * - 绅士漫画：**-100000001 ~ -109999999**，保留站点相册编号，重启后仍可反查
 * - nhentai：**-200000001 ~ -299999999**，漫画和章节均保留官网画廊编号
 * - NiceCat：**-300000001 ~ -399999999**，本地持久映射到官网作品 ID
 * - NoyAcg：**-400000001 ~ -499999999**，保留站点漫画编号
 * - 包子漫画：**-500000001 ~ -599999999**，本地持久映射作品和章节地址
 * - 嬉皮漫画：**-600000001 ~ -699999999**，本地持久映射作品和章节编号
 * - MangaBall：**-700000001 ~ -799999999**，本地持久映射作品和章节编号
 */
object ComicSources {

    const val MANWA = "manwa"
    const val JM = "jm18"
    const val MANGA18FX = "manga18fx"
    const val WNACG = "wnacg"
    const val NHENTAI = "nhentai"
    const val NICECAT = "nicecat"
    const val NOYMANGA = "noymanga"
    const val BAOZI = "baozimh"
    const val HIPMH = "hipmh"
    const val MANGABALL = "mangaball"

    private val MANGA18FX_COMIC_RANGE = -2_999_999..-2_000_000
    private val MANGA18FX_CHAPTER_RANGE = -2_999_999L..-2_000_000L

    /** 按当前选中源的 key 取实现。 */
    fun byKey(key: String): ComicSourceApi = registered(key) ?: ManwaApi

    /** For routes with user-supplied or restored source keys; never substitute another catalog. */
    internal fun registered(key: String): ComicSourceApi? = when (key) {
        MANWA -> ManwaApi
        JM -> JmSourceApi
        MANGA18FX -> Manga18fxApi
        WNACG -> WnacgApi
        NHENTAI -> NhentaiApi
        NICECAT -> NiceCatApi
        NOYMANGA -> NoyMangaApi
        BAOZI -> BaoziApi
        HIPMH -> HipmhApi
        MANGABALL -> MangaBallApi
        else -> null
    }

    /** 按 comicId 区间判断来源。 */
    fun keyForComicId(comicId: Int): String = when {
        comicId in MANGA18FX_COMIC_RANGE -> MANGA18FX
        wnacgAlbumId(comicId.toLong()) != null -> WNACG
        nhentaiGalleryId(comicId.toLong()) != null -> NHENTAI
        isNiceCatId(comicId.toLong()) -> NICECAT
        noyMangaBookId(comicId.toLong()) != null -> NOYMANGA
        isBaoziId(comicId.toLong()) -> BAOZI
        isHipmhId(comicId.toLong()) -> HIPMH
        isMangaBallId(comicId.toLong()) -> MANGABALL
        comicId < 0 -> MANWA
        else -> JM
    }

    fun forComicId(comicId: Int): ComicSourceApi = byKey(keyForComicId(comicId))

    /** Other sources use internal encoded IDs; don't present those as site IDs. */
    internal fun displayReference(comicId: Int): String = when {
        comicId > 0 -> "JM$comicId"
        else -> nhentaiGalleryId(comicId.toLong())?.let { "nhentai · #$it" } ?: forComicId(comicId).title
    }

    /** 按 chapterId 区间判断来源。 */
    fun forChapterId(chapterId: Long): ComicSourceApi = when {
        chapterId in MANGA18FX_CHAPTER_RANGE -> Manga18fxApi
        wnacgAlbumId(chapterId) != null -> WnacgApi
        nhentaiGalleryId(chapterId) != null -> NhentaiApi
        isNiceCatId(chapterId) -> NiceCatApi
        noyMangaBookId(chapterId) != null -> NoyMangaApi
        isBaoziId(chapterId) -> BaoziApi
        isHipmhId(chapterId) -> HipmhApi
        isMangaBallId(chapterId) -> MangaBallApi
        chapterId < 0 -> ManwaApi
        else -> JmSourceApi
    }
}
