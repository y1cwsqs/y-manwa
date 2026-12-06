package com.liar.jmcomicplus.data.network

import androidx.compose.ui.graphics.ImageBitmap
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage
import com.liar.jmcomicplus.di.AppContainer
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 禁漫（18comic）适配器：把代码库里现成的 JmComicRepository 包装成统一的 ComicSourceApi。
 *
 * 约定：禁漫 comicId / chapterId 均为正数（漫蛙为负数），分发由 [ComicSources] 按符号完成。
 * 图片乱序（scramble）的解密不在这里做 —— 阅读器对正数章节走 repository.decodeChapterImage
 * 带 scrambleId 解密，本类的 loadImage 只作为兜底（无 scramble 场景）。
 */
object JmSourceApi : ComicSourceApi {

    override val title: String = "禁漫天堂"

    private val repo get() = AppContainer.repository

    /** 首页：禁漫周榜列表。tag 映射到分类，sort 预留。 */
    override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> =
        when (val r = repo.loadScheduleComics(categoryId = tag.toCategoryId(), typeId = "0", page = page)) {
            is ApiResult.Success -> ApiResult.Success(
                ManwaListPage(comics = r.data.comics, hasMore = r.data.comics.isNotEmpty()),
            )
            is ApiResult.Error -> r
        }

    override suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage> =
        when (
            val r = repo.searchComics(
                page = page,
                query = keyword,
                order = "mr",
                category = 0,
                type = "0",
            )
        ) {
            is ApiResult.Success -> ApiResult.Success(
                ManwaListPage(comics = r.data.comics, hasMore = r.data.comics.isNotEmpty()),
            )
            is ApiResult.Error -> r
        }

    override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> =
        repo.loadComicDetail(comicId)

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> {
        // 禁漫章节图接口已改版为加密返回，旧 HTML 解析拿不到图；
        // 这里限时 15s 快速失败，避免阅读器干等（旧实现会轮询 8 个域名约 80s）。
        val result = withTimeoutOrNull(15_000) {
            when (val r = repo.loadChapterImages(chapterId)) {
                is ApiResult.Success -> ApiResult.Success(r.data.urls)
                is ApiResult.Error -> r
            }
        }
        return result ?: ApiResult.Error("禁漫章节图片接口暂不可用（官方已改为加密返回）")
    }

    override suspend fun loadImage(url: String): ApiResult<ImageBitmap> =
        repo.decodeChapterImage(url, photoId = 0, scrambleId = 0, needsUnscramble = false)

    /** tab 关键字 → 禁漫分类 id；未匹配按「全部」(0)。 */
    private fun String.toCategoryId(): String = when (this) {
        "doujin" -> "1"
        "single" -> "2"
        "short" -> "3"
        "another" -> "4"
        "hanman" -> "5"
        "meiman" -> "6"
        "3d" -> "7"
        else -> "0"
    }
}
