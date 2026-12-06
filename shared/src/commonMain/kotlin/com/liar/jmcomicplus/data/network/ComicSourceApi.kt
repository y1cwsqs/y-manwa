package com.liar.jmcomicplus.data.network

import androidx.compose.ui.graphics.ImageBitmap
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage

/**
 * 统一的内容源接口：漫蛙、Manga18FX 都按这套方法实现，
 * 界面层（列表页 / 详情页 / 阅读器）不需要关心具体站点。
 */
interface ComicSourceApi {

    /** 展示用名称，如「漫蛙」「Manga18FX」。 */
    val title: String

    /** 首页列表。tag/sort 为界面 tab 的原始参数，站点可自行忽略。 */
    suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage>

    /** 按关键字搜索。 */
    suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage>

    /** 加载漫画详情，comicId 为 JmComic.id 原值（含源区间）。 */
    suspend fun loadDetail(comicId: Int): ApiResult<JmComic>

    /** 加载章节图片，chapterId 为 ComicChapter.id 原值（含源区间）。 */
    suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>>

    /** 加载单张图片。 */
    suspend fun loadImage(url: String): ApiResult<ImageBitmap>
}
