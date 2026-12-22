package com.liar.jmcomicplus.data.network.hipmh

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.httpClientProxyOnly
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray

/** Native client for the public catalog and cover media. No protected reader integration. */
object HipmhApi : ComicSourceApi {
    override val title: String = "嬉皮漫画"

    private const val CATALOG_LIMIT = 3L * 1024 * 1024
    private const val COVER_LIMIT = 16L * 1024 * 1024
    private const val MAX_REDIRECTS = 3
    private const val USER_AGENT = "YComic/1.0 (Hipmh public catalog)"
    private val redirects = setOf(301, 302, 303, 307, 308)
    private val browserChallenge = Regex("""\bid\s*=\s*['"]challenge-form['"]""", RegexOption.IGNORE_CASE)

    private enum class Media(val accept: String, val contentTypes: Set<String>, val limit: Long) {
        HTML("text/html,application/xhtml+xml", setOf("text/html", "application/xhtml+xml"), CATALOG_LIMIT),
        JSON("application/json", setOf("application/json"), CATALOG_LIMIT),
        COVER("image/avif,image/webp,image/*", setOf("image/jpeg", "image/png", "image/webp", "image/avif", "image/gif"), COVER_LIMIT),
    }

    private val client by lazy {
        httpClientProxyOnly {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) {
                connectTimeoutMillis = 12_000
                requestTimeoutMillis = 25_000
                socketTimeoutMillis = 25_000
            }
        }
    }
    private val refs by lazy { HipmhRefIndex(AppContainer.databaseDriver) }
    private val indexWrites = Mutex()

    override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> = result {
        check(page >= 1) { "无效的嬉皮漫画页码" }
        val request = hipmhBrowse(tag, sort, page) ?: return@result emptyListPage()
        catalog(request, page)
    }

    override suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage> = result {
        check(page >= 1) { "无效的嬉皮漫画页码" }
        val query = keyword.trim()
        if (query.isEmpty() || page > HIPMH_MAX_LIST_PAGE) return@result emptyListPage()
        check(query.length <= 70 && query.none(Char::isISOControl)) { "嬉皮漫画搜索词无效或过长" }
        catalog(hipmhSearch(query, page), page)
    }

    override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> = result {
        val key = withContext(Dispatchers.IO) { refs.workKeyFor(comicId) }
            ?: error("嬉皮漫画作品尚未建立本地索引，请从列表或搜索重新进入")
        val address = hipmhDetail(key)
        val detail = parseHipmhWork(text(address, Media.HTML), address, key)
        val publicChapters = withTimeoutOrNull(90_000L) {
            loadHipmhChapterCatalog { page ->
                parseHipmhChapterCatalog(text(hipmhChapterCatalog(key, page), Media.JSON), key, page)
            }
        } ?: error("读取嬉皮漫画章节目录超时，请检查内置代理后重试")
        val ids = index { chapterIdsFor(publicChapters.map(HipmhChapter::ref)) }
        val chapters = publicChapters.zip(ids).mapIndexed { order, (chapter, id) ->
            ComicChapter(id = id, title = chapter.title, sort = order + 1)
        }
        JmComic(
            id = comicId,
            name = detail.title,
            authorList = detail.authors,
            description = detail.description,
            tagList = detail.tags,
            coverUrl = detail.cover,
            chapters = chapters,
        )
    }

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> {
        currentCoroutineContext().ensureActive()
        return ApiResult.Error("此章节暂未接入原生阅读")
    }

    override suspend fun loadImage(url: String): ApiResult<ImageBitmap> = result { imageBytes(url).decodeToImageBitmap() }

    /** Only the public cover origin is supported; no reader/CDN fallback. */
    internal suspend fun imageBytes(url: String): ByteArray {
        val address = hipmhCover(url) ?: error("无效的嬉皮漫画公开封面地址")
        return request(address, Media.COVER)
    }

    private suspend fun catalog(request: HipmhListRequest, page: Int): ManwaListPage {
        val listing = when (request.format) {
            HipmhListFormat.HTML -> parseHipmhFrontPage(text(request.url, Media.HTML), request.url, page)
            else -> parseHipmhCatalog(text(request.url, Media.JSON), page, request.format)
        }
        val ids = index { workIdsFor(listing.cards.map(HipmhCard::workKey)) }
        val comics = listing.cards.zip(ids) { card, id -> JmComic(id = id, name = card.title, coverUrl = card.cover) }
        return ManwaListPage(comics, listing.hasMore)
    }

    private suspend fun text(address: Url, media: Media): String = request(address, media).decodeToString().also {
        if (media == Media.HTML && browserChallenge.containsMatchIn(it)) error("嬉皮漫画要求浏览器验证，应用未继续")
    }

    private suspend fun request(initial: Url, media: Media): ByteArray {
        val visited = mutableSetOf<Url>()
        var address = initial
        repeat(MAX_REDIRECTS + 1) {
            check(visited.add(address)) { "嬉皮漫画重定向循环" }
            var redirect: Url? = null
            val responseBytes = readyClient().prepareGet(address) {
                header(HttpHeaders.Accept, media.accept)
                header(HttpHeaders.UserAgent, USER_AGENT)
                if (media == Media.COVER) header(HttpHeaders.Referrer, "$HIPMH_SITE/")
                if (media == Media.JSON) header(HttpHeaders.ContentType, "application/json")
            }.execute { response ->
                if (response.headers["cf-mitigated"].equals("challenge", ignoreCase = true)) {
                    error("嬉皮漫画要求浏览器验证，应用未继续")
                }
                if (response.status.value in redirects) {
                    redirect = response.headers[HttpHeaders.Location]?.let { hipmhResolve(it, address) }
                        ?.takeIf { hipmhSameResource(initial, it) }
                        ?: error("嬉皮漫画返回了不同资源的重定向，应用未跟随")
                    null
                } else {
                    response.checkStatus()
                    val type = response.headers[HttpHeaders.ContentType].orEmpty().substringBefore(';').trim().lowercase()
                    check(type in media.contentTypes) { "嬉皮漫画未返回支持的公开内容格式" }
                    response.readBounded(media.limit)
                }
            }
            val next = redirect
            if (next == null) return checkNotNull(responseBytes)
            address = next
        }
        error("嬉皮漫画重定向次数过多")
    }

    private suspend fun readyClient(): HttpClient {
        val state = ProxyController.state.value
        check(state.supported) { "当前平台不支持嬉皮漫画所需的内置代理" }
        check(state.enabled) { "嬉皮漫画需要内置代理，请先启用代理" }
        if (!state.running || state.measuring) {
            val ready = withTimeoutOrNull(12_000) {
                ProxyController.state.first {
                    !it.enabled || (it.running && !it.measuring) || (!it.busy && it.error.isNotBlank())
                }
            }
            check(ready != null && ready.enabled && ready.running && !ready.measuring) {
                "嬉皮漫画内置代理未运行或未就绪，请检查代理设置后重试"
            }
        }
        return client
    }

    private fun HttpResponse.checkStatus() {
        if (status.isSuccess()) return
        val reason = when (status.value) {
            401, 403, 451 -> "嬉皮漫画拒绝公开访问或要求验证，应用未继续"
            404 -> "未找到此嬉皮漫画页面"
            429 -> "嬉皮漫画访问过于频繁，请稍后再试"
            else -> "嬉皮漫画官网请求失败"
        }
        error("$reason（HTTP ${status.value}）")
    }

    private suspend fun HttpResponse.readBounded(limit: Long): ByteArray {
        val claimed = headers[HttpHeaders.ContentLength]?.toLongOrNull()
        check(claimed == null || claimed <= limit) { "嬉皮漫画内容超出大小限制" }
        val bytes = bodyAsChannel().readRemaining(limit + 1).readByteArray()
        check(bytes.isNotEmpty() && bytes.size.toLong() <= limit) { "嬉皮漫画内容为空或超出大小限制" }
        return bytes
    }

    private suspend fun <T> index(block: HipmhRefIndex.() -> T): T = withContext(Dispatchers.IO) {
        indexWrites.withLock { refs.block() }
    }

    private suspend fun <T> result(block: suspend () -> T): ApiResult<T> = try {
        ApiResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: IllegalStateException) {
        ApiResult.Error(e.message ?: "嬉皮漫画请求失败")
    } catch (_: Exception) {
        ApiResult.Error("嬉皮漫画连接失败，请检查内置代理或切换节点后重试")
    }

    private fun emptyListPage() = ManwaListPage(emptyList(), hasMore = false)
}
