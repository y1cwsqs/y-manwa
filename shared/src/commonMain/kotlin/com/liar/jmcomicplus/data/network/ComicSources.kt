package com.liar.jmcomicplus.data.network

import com.liar.jmcomicplus.data.network.manwa.ManwaApi

/**
 * 内容源注册表。
 *
 * id 区间约定（[byKey] / [forComicId] / [forChapterId] 靠它判断走哪个源）：
 * - 漫蛙：comicId / chapterId 均为**负数**（-1 ~ -1999999）
 * - 禁漫：**正数**
 * - 其他源（Manga18FX / MangaBall / 嬉皮）尚未实现，暂不注册
 */
object ComicSources {

    const val MANWA = "manwa"
    const val JM = "jm18"

    /** 按当前选中源的 key 取实现。 */
    fun byKey(key: String): ComicSourceApi = when (key) {
        MANWA -> ManwaApi
        JM -> JmSourceApi
        else -> ManwaApi
    }

    /** 按 comicId 符号判断来源：负数=漫蛙，正数=禁漫。 */
    fun forComicId(comicId: Int): ComicSourceApi =
        if (comicId < 0) ManwaApi else JmSourceApi

    /** 按 chapterId 符号判断来源：负数=漫蛙，正数=禁漫。 */
    fun forChapterId(chapterId: Long): ComicSourceApi =
        if (chapterId < 0) ManwaApi else JmSourceApi
}
