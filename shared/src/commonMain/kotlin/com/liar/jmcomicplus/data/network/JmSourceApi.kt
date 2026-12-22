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

    /** 首页：禁漫周榜列表。分类按服务端真实分类表解析，避免写死 id 导致"点了没内容"。 */
    override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> {
        if (tag in CATEGORY_FILTER_TAGS) {
            val categorySlug = resolveCategorySlug(tag)
            return when (val result = repo.loadCategoryComics(categorySlug, sort, page)) {
                is ApiResult.Success -> ApiResult.Success(
                    ManwaListPage(
                        comics = result.data.comics,
                        hasMore = result.data.comics.isNotEmpty(),
                    ),
                )
                is ApiResult.Error -> result
            }
        }
        return when (val r = repo.loadScheduleComics(categoryId = resolveCategoryId(tag), typeId = "0", page = page)) {
            is ApiResult.Success -> ApiResult.Success(
                ManwaListPage(comics = r.data.comics, hasMore = r.data.comics.isNotEmpty()),
            )
            is ApiResult.Error -> r
        }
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

    /** tab 关键字 → 禁漫分类 slug。
     *  - 顶层分类（最新/同人/单本/短篇/其他类）id 固定，直接返回；
     *  - 韩漫/美漫/3D 属于子分类，从服务端分类表按名称匹配（首次请求后缓存），失败回退"全部"。
     */
    private suspend fun resolveCategoryId(tag: String): String {
        when (tag) {
            "latest" -> return "0"
            "doujin" -> return "1"
            "single" -> return "2"
            "short" -> return "3"
            "another" -> return "4"
        }
        val keyword = when (tag) {
            "hanman" -> "韩"
            "meiman" -> "美"
            "3d" -> "3D"
            else -> null
        } ?: return "0"

        val index = categoryIndex()
        return index.entries.firstOrNull { it.key.contains(keyword, ignoreCase = true) }?.value ?: "0"
    }

    private var cachedCategoryIndex: Map<String, String>? = null

    private suspend fun resolveCategorySlug(tag: String): String {
        val keywords = when (tag) {
            "hanman" -> listOf("韩", "韓", "hanman", "korean", "korea")
            "meiman" -> listOf("美", "american", "western")
            "3d" -> listOf("3d")
            else -> return "0"
        }
        val categories = categoryIndex()
        return categories.entries.firstOrNull { (name, slug) ->
            keywords.any { keyword ->
                name.contains(keyword, ignoreCase = true) || slug.contains(keyword, ignoreCase = true)
            }
        }?.value ?: "0"
    }

    private suspend fun categoryIndex(): Map<String, String> {
        cachedCategoryIndex?.let { return it }
        val result = repo.loadCategories()
        if (result !is ApiResult.Success) return emptyMap()
        val map = buildMap {
            fun add(c: com.liar.jmcomicplus.data.model.ComicCategory) {
                val categorySlug = c.slug.ifBlank { c.id }
                put(c.name, categorySlug)
                put(c.slug, categorySlug)
                fun addSubCategory(subCategory: com.liar.jmcomicplus.data.model.ComicCategory) {
                    val subCategorySlug = subCategory.slug.ifBlank { subCategory.id }
                    put(subCategory.name, subCategorySlug)
                    put(subCategory.slug, subCategorySlug)
                    subCategory.subCategories.forEach(::addSubCategory)
                }
                c.subCategories.forEach(::addSubCategory)
            }
            result.data.categories.forEach(::add)
        }
        cachedCategoryIndex = map
        return map
    }

    private val CATEGORY_FILTER_TAGS = setOf("hanman", "meiman", "3d")
}
