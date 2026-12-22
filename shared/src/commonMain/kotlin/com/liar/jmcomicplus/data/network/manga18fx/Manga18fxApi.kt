package com.liar.jmcomicplus.data.network.manga18fx

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import com.liar.jmcomicplus.data.network.httpClientProxyOnly
import com.liar.jmcomicplus.data.network.localUtcOffsetSeconds
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray

/**
 * Manga18FX（https://manga18fx.com）适配器。
 *
 * 该站点是服务端渲染的 HTML（非 WordPress/Madara），结构靠正则解析：
 * - 列表卡片：`<a href="/manga/{slug}" title="{name}">…<img data-src="{cover}">…<h3>{name}</h3>`
 * - 详情页：`/manga/{slug}`，章节链接 `→ /manga/{slug}/chapter-{n}`
 * - 章节页：从 img 的实际地址提取 `/online/`、`/chapters/` 与旧版 `/uploads/` 正文图。
 * - 首页分页：`/page/{n}`；搜索：`/search?q={kw}&page={n}`
 *
 * ID 保留原有 FNV-1a 首选值，反查引用由本地数据库持久化（列表/搜索/详情时填充）。
 * 更新前只有哈希值、未建索引的书架项需要重新在列表或搜索中找到作品。
 */
object Manga18fxApi : ComicSourceApi {

    override val title: String = "Manga18FX"

    private const val BASE = MANGA18FX_BASE
    private const val MAX_IMAGE_BYTES = 32L * 1024 * 1024
    private const val TODAY_PAGE_SIZE = 16
    private const val TODAY_MAX_SOURCE_PAGES = 6
    private const val TODAY_DETAIL_CONCURRENCY = 4
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

    private val client by lazy {
        httpClientProxyOnly {
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
            }
        }
    }

    private val indexedCatalog = Manga18fxIndexedCatalog({ AppContainer.databaseDriver }, ::getHtml, ::rememberCategories)
    private val knownCategories = MutableStateFlow(manga18fxExtraCategories)
    private val todayMutex = Mutex()
    private var todayRound: TodayRound? = null

    private class TodayRound(val day: Long) {
        var sourcePage = 0
        var canLoadSourcePage = true
        var remaining = emptyList<Manga18fxCard>()
        var allSourceCardsOlder = false
        var sawTimestamp = false
        val seen = mutableSetOf<String>()
        val verified = mutableListOf<Manga18fxCard>()
    }

    private data class Verification(val categories: List<Manga18fxCategory>, val epochSeconds: Long?)

    private class SiteHttpError(val status: Int) : IllegalStateException("Manga18FX 返回 HTTP $status，请稍后重试")

    // ---------------- ComicSourceApi ----------------

    override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> = result("列表加载失败") {
        val url = manga18fxBrowseUrl(tag, page) ?: error("无效的 Manga18FX 分类或页码")
        if (tag == "today") fetchToday(page) else fetchList(url, page, includeCarousel = tag == "home" || tag.isEmpty())
    }

    override suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage> = result("搜索失败") {
        if (page < 1) error("无效的 Manga18FX 页码")
        val query = keyword.trim()
        if (query.isEmpty()) ManwaListPage(emptyList(), hasMore = false)
        else fetchList(manga18fxSearchUrl(query.encodeURLParameter(), page), page)
    }

    internal suspend fun loadCategories(): ApiResult<List<Manga18fxCategory>> = result("分类加载失败") {
        val categories = parseManga18fxCategories(getHtml("$BASE/"))
        if (categories.none { it.key.startsWith("genre:") }) error("未解析到 Manga18FX 官网分类")
        (categories + knownCategories.value).distinctBy { it.key }
    }

    override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> = result("详情加载失败") {
        indexedCatalog.loadDetail(comicId)
    }

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> = result("章节加载失败") {
        indexedCatalog.loadChapterImages(chapterId)
    }

    override suspend fun loadImage(url: String): ApiResult<ImageBitmap> = try {
        ApiResult.Success(imageBytes(url).decodeToImageBitmap())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: "图片加载失败")
    }

    /** Retain the same proxy-only routing and response limit for reader, covers, and downloads. */
    internal suspend fun imageBytes(url: String): ByteArray {
        val address = Url(url)
        check(address.host.isNotBlank() && (address.protocol == URLProtocol.HTTPS || address.protocol == URLProtocol.HTTP)) {
            "无效的 Manga18FX 图片地址"
        }
        return readyClient().prepareGet(address) {
            header(HttpHeaders.UserAgent, UA)
            header(HttpHeaders.Accept, "image/*")
            header(HttpHeaders.Referrer, "$BASE/")
        }.execute { response ->
            response.checkStatus()
            val size = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            check(size == null || size <= MAX_IMAGE_BYTES) { "Manga18FX 图片超过大小限制" }
            val bytes = response.bodyAsChannel().readRemaining(MAX_IMAGE_BYTES + 1).readByteArray()
            check(bytes.size.toLong() <= MAX_IMAGE_BYTES) { "Manga18FX 图片超过大小限制" }
            check(bytes.isNotEmpty()) { "Manga18FX 图片为空" }
            bytes
        }
    }

    // ---------------- 解析 ----------------

    private suspend fun fetchList(url: String, page: Int, includeCarousel: Boolean = false): ManwaListPage {
        val html = try {
            getHtml(url)
        } catch (e: SiteHttpError) {
            if (e.status == 404 && page > 1) return ManwaListPage(emptyList(), hasMore = false)
            throw e
        }
        check(hasManga18fxListing(html)) { "未识别 Manga18FX 官网列表结构" }
        val comics = indexedCatalog.toComics(if (includeCarousel) parseManga18fxCards(html) else parseManga18fxListing(html))
        return ManwaListPage(comics, hasMore = comics.isNotEmpty() && manga18fxHasNextPage(html, page))
    }

    private suspend fun fetchToday(page: Int): ManwaListPage = todayMutex.withLock {
        val day = currentEpochSeconds().localDay()
        val existing = todayRound
        val round = if (page == 1 || existing == null) TodayRound(day).also { todayRound = it } else existing
        check(round.day == day) { "设备日期已改变，请刷新今日更新" }
        val offset = (page - 1L) * TODAY_PAGE_SIZE
        val end = offset + TODAY_PAGE_SIZE
        // Do not advertise another UI page unless at least one work on it has been verified.
        while (round.verified.size.toLong() <= end && (round.remaining.isNotEmpty() || round.canLoadSourcePage)) {
            if (round.remaining.isEmpty()) loadTodaySourcePage(round)
            val batch = round.remaining.take(TODAY_DETAIL_CONCURRENCY)
            if (batch.isEmpty()) continue
            val checked = coroutineScope { batch.map { card -> async { verifyUpdate(card) } }.awaitAll() }
            val now = currentEpochSeconds()
            check(now.localDay() == day) { "设备日期已改变，请刷新今日更新" }
            for ((card, verified) in batch.zip(checked)) {
                rememberCategories(verified.categories)
                round.seen += card.slug
                val time = verified.epochSeconds
                val updatedDay = time?.localDay()
                if (time != null) {
                    round.sawTimestamp = true
                    if (updatedDay == day && time <= now) round.verified += card
                }
                if (updatedDay == null || updatedDay >= day) round.allSourceCardsOlder = false
            }
            round.remaining = round.remaining.drop(batch.size)
            // This is the latest-update feed, not a site-wide catalog crawl. A whole dated older
            // source page is the stopping point; never stop on a single older card or on missing dates.
            if (round.remaining.isEmpty() && round.allSourceCardsOlder) round.canLoadSourcePage = false
        }
        if (round.seen.isNotEmpty() && !round.sawTimestamp) error("Manga18FX 未提供可核对的作品更新时间")
        val results = if (offset >= round.verified.size) emptyList()
        else indexedCatalog.toComics(round.verified.subList(offset.toInt(), minOf(end, round.verified.size.toLong()).toInt()))
        ManwaListPage(results, hasMore = round.verified.size > end)
    }

    private suspend fun loadTodaySourcePage(round: TodayRound) {
        val page = round.sourcePage + 1
        val html = getHtml(checkNotNull(manga18fxBrowseUrl("today", page)))
        val updates = parseManga18fxUpdateCandidates(html)
        check(hasManga18fxListing(html) && (updates.isNotEmpty() || !manga18fxHasNextPage(html, page))) {
            "未识别 Manga18FX 最新更新列表结构"
        }
        round.sourcePage = page
        round.canLoadSourcePage = page < TODAY_MAX_SOURCE_PAGES && manga18fxHasNextPage(html, page)
        round.remaining = updates.filterNot { it.slug in round.seen }
        round.allSourceCardsOlder = round.remaining.isNotEmpty() && round.remaining.size == updates.size
    }

    private suspend fun verifyUpdate(card: Manga18fxCard): Verification = try {
        val html = getHtml("$BASE/manga/${card.slug}")
        Verification(parseManga18fxDetailCategories(html), parseManga18fxSeriesUpdatedAt(html, card.slug)?.epochSeconds)
    } catch (e: SiteHttpError) {
        if (e.status == 404) Verification(emptyList(), null) else throw e
    }

    private fun Long.localDay(): Long = manga18fxLocalDay(this, localUtcOffsetSeconds(this))

    private fun rememberCategories(categories: List<Manga18fxCategory>) {
        if (categories.isNotEmpty()) knownCategories.update { (it + categories).distinctBy(Manga18fxCategory::key) }
    }

    private suspend fun readyClient(): io.ktor.client.HttpClient {
        val state = ProxyController.state.value
        check(state.supported && state.enabled) { "Manga18FX 需要可用的内置代理，请先启用代理" }
        if (!state.running || state.measuring) {
            val ready = withTimeoutOrNull(12_000) {
                ProxyController.state.first { !it.enabled || (it.running && !it.measuring) || (!it.busy && it.error.isNotBlank()) }
            }
            check(ready != null && ready.enabled && ready.running && !ready.measuring) { "内置代理未就绪，请检查代理设置后重试" }
        }
        return client
    }

    private suspend fun getHtml(url: String): String {
        return withTimeoutOrNull(25_000) {
            val response = readyClient().get(url) {
                header(HttpHeaders.UserAgent, UA)
                header(HttpHeaders.Accept, "text/html,application/xhtml+xml")
            }
            response.checkStatus()
            response.bodyAsText()
        } ?: throw IllegalStateException("连接 Manga18FX 超时，请检查网络或切换代理节点后重试")
    }

    private fun HttpResponse.checkStatus() {
        if (!status.isSuccess()) throw SiteHttpError(status.value)
    }

    private suspend fun <T> result(fallback: String, operation: suspend () -> T): ApiResult<T> = try {
        ApiResult.Success(operation())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: fallback)
    }
}
