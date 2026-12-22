package com.liar.jmcomicplus.data.network.baozi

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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray

/** Loads the canonical public website and its public media through the built-in proxy. */
object BaoziApi : ComicSourceApi {
    override val title: String = "包子漫画"

    private const val HTML_LIMIT = 6L * 1024 * 1024
    private const val IMAGE_LIMIT = 32L * 1024 * 1024
    private const val MAX_REDIRECTS = 4
    private const val USER_AGENT = "YComic/1.0 (Baozi public reader)"
    private val redirectStatuses = setOf(301, 302, 303, 307, 308)
    private val imageTypes = setOf("image/jpeg", "image/png", "image/webp", "image/avif", "image/gif")
    private val browserChallengeForm = Regex("""\bid\s*=\s*['"]challenge-form['"]""", RegexOption.IGNORE_CASE)

    private val client by lazy {
        httpClientProxyOnly {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = 25_000
                connectTimeoutMillis = 12_000
                socketTimeoutMillis = 25_000
            }
        }
    }

    private val refs by lazy { BaoziRefIndex(AppContainer.databaseDriver) }
    private val indexWrites = Mutex()

    override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> = result {
        check(page >= 1) { "无效的包子漫画页码" }
        val url = baoziBrowseUrl(tag, page) ?: return@result emptyListPage()
        try {
            fetchList(url, page)
        } catch (e: SiteHttpError) {
            if (e.status == 404 && page > 1) emptyListPage() else throw e
        }
    }

    override suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage> = result {
        check(page >= 1) { "无效的包子漫画页码" }
        val query = keyword.trim()
        if (query.isEmpty() || page > 1) emptyListPage() else fetchList(baoziSearchUrl(query), page)
    }

    override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> = result {
        val slug = withContext(Dispatchers.IO) { refs.comicSlugFor(comicId) }
            ?: error("包子漫画作品尚未建立本地索引，请从列表或搜索重新进入")
        val page = fetchHtml(Url("$BAOZI_BASE/comic/$slug")) { it.baoziComicSlug() == slug && it.parameters.isEmpty() }
        val detail = parseBaoziDetail(page.html, page.url, slug)
        val ids = writeIndex { chapterIdsFor(detail.chapters) }
        val chapters = detail.chapters.zip(ids).mapIndexed { index, (chapter, id) ->
            ComicChapter(id = id, title = chapter.title, sort = index + 1)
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

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> = result {
        val (chapter, entryUrl) = withContext(Dispatchers.IO) { refs.chapterFor(chapterId) }
            ?: error("包子漫画章节尚未建立本地索引，请重新打开作品详情")
        withTimeoutOrNull(90_000L) {
            loadBaoziChapter(chapter, entryUrl) { url -> fetchHtml(url) { it.baoziChapterRef() == chapter } }
        } ?: error("读取包子漫画章节超时，请检查内置代理或切换节点后重试")
    }

    override suspend fun loadImage(url: String): ApiResult<ImageBitmap> = result { imageBytes(url).decodeToImageBitmap() }

    /** Used by this source's reader, covers and download path only. No global request headers. */
    internal suspend fun imageBytes(url: String): ByteArray {
        val address = baoziImageUrl(url) ?: error("无效的包子漫画图片地址")
        return request(address, image = true, allowRedirect = { it.encodedPath == address.encodedPath }) { response ->
            check(response.mediaType() in imageTypes) { "包子漫画未返回支持的公开图片格式" }
            response.readBounded(IMAGE_LIMIT)
        }.second
    }

    private suspend fun fetchList(url: Url, page: Int): ManwaListPage {
        val fetched = fetchHtml(url) { redirected ->
            redirected.baoziPath == url.baoziPath && when (url.baoziPath) {
                "/classify" -> redirected.parameters.names().all { it == "page" } &&
                    (redirected.parameters["page"] ?: "1") == page.toString() &&
                    (redirected.parameters.getAll("page")?.size ?: 0) <= 1
                "/search" -> redirected.parameters.names() == setOf("q") &&
                    redirected.parameters.getAll("q") == url.parameters.getAll("q")
                else -> redirected.parameters.isEmpty()
            }
        }
        val listing = parseBaoziListing(fetched.html, fetched.url, page)
        val ids = writeIndex { comicIdsFor(listing.cards.map(BaoziCard::slug)) }
        val comics = listing.cards.zip(ids) { card, id -> JmComic(id = id, name = card.title, coverUrl = card.cover) }
        return ManwaListPage(comics, listing.hasMore)
    }

    private suspend fun fetchHtml(url: Url, allowRedirect: (Url) -> Boolean): BaoziHtmlPage {
        val (address, html) = request(url, image = false, allowRedirect = allowRedirect) { response ->
            check(response.mediaType() in setOf("text/html", "application/xhtml+xml")) { "包子漫画未返回公开网页" }
            response.readBounded(HTML_LIMIT).decodeToString().also { html ->
                check(!browserChallengeForm.containsMatchIn(html)) {
                    "包子漫画要求浏览器验证，应用无法读取"
                }
            }
        }
        return BaoziHtmlPage(address, html)
    }

    private suspend fun <T> request(
        initial: Url,
        image: Boolean,
        allowRedirect: (Url) -> Boolean,
        read: suspend (HttpResponse) -> T,
    ): Pair<Url, T> {
        val visited = mutableSetOf<Url>()
        var address = initial
        repeat(MAX_REDIRECTS + 1) {
            check(visited.add(address)) { "包子漫画官网重定向循环" }
            var redirect: Url? = null
            val content = readyClient().prepareGet(address) {
                header(HttpHeaders.UserAgent, USER_AGENT)
                header(HttpHeaders.Accept, if (image) "image/avif,image/webp,image/*" else "text/html,application/xhtml+xml")
                if (image) header(HttpHeaders.Referrer, "$BAOZI_BASE/")
            }.execute { response ->
                if (response.headers["cf-mitigated"].equals("challenge", ignoreCase = true)) {
                    error("包子漫画要求浏览器验证，应用无法读取")
                }
                if (response.status.value in redirectStatuses) {
                    val target = response.headers[HttpHeaders.Location]
                    check(target?.contains("/__gatekeeper_challenge", ignoreCase = true) != true) {
                        "包子漫画要求浏览器验证，应用无法读取"
                    }
                    redirect = target?.let {
                        if (image) baoziImageUrl(it, address) else baoziPageUrl(it, address)
                    }?.takeIf(allowRedirect) ?: error("包子漫画返回非公开内容重定向，应用未跟随")
                    null
                } else {
                    response.checkStatus()
                    read(response)
                }
            }
            val next = redirect
            if (next == null) return address to checkNotNull(content)
            address = next
        }
        error("包子漫画官网重定向次数过多")
    }

    private suspend fun readyClient(): io.ktor.client.HttpClient {
        val state = ProxyController.state.value
        check(state.supported) { "当前平台不支持包子漫画所需的内置代理" }
        check(state.enabled) { "包子漫画需要内置代理，请先启用代理" }
        if (!state.running || state.measuring) {
            val ready = withTimeoutOrNull(12_000) {
                ProxyController.state.first {
                    !it.enabled || (it.running && !it.measuring) || (!it.busy && it.error.isNotBlank())
                }
            }
            check(ready != null && ready.enabled && ready.running && !ready.measuring) {
                "包子漫画内置代理未运行或未就绪，请检查代理设置后重试"
            }
        }
        return client
    }

    private class SiteHttpError(val status: Int, message: String) : IllegalStateException(message)

    private fun HttpResponse.checkStatus() {
        val code = status.value
        if (status.isSuccess()) return
        val reason = when (code) {
            401, 403, 451 -> "包子漫画拒绝公开访问或要求验证，应用未继续"
            404 -> "未找到此包子漫画页面"
            429 -> "包子漫画访问过于频繁，请稍后再试"
            else -> "包子漫画官网请求失败"
        }
        throw SiteHttpError(code, "$reason（HTTP $code）")
    }

    private fun HttpResponse.mediaType() = headers[HttpHeaders.ContentType].orEmpty().substringBefore(';').trim().lowercase()

    private suspend fun HttpResponse.readBounded(limit: Long): ByteArray {
        val size = headers[HttpHeaders.ContentLength]?.toLongOrNull()
        check(size == null || size <= limit) { "包子漫画返回的内容超过大小限制" }
        val bytes = bodyAsChannel().readRemaining(limit + 1).readByteArray()
        check(bytes.isNotEmpty()) { "包子漫画返回的内容为空" }
        check(bytes.size.toLong() <= limit) { "包子漫画返回的内容超过大小限制" }
        return bytes
    }

    private suspend fun <T> writeIndex(block: BaoziRefIndex.() -> T): T = withContext(Dispatchers.IO) {
        indexWrites.withLock { refs.block() }
    }

    private suspend fun <T> result(block: suspend () -> T): ApiResult<T> = try {
        ApiResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: IllegalStateException) {
        ApiResult.Error(e.message ?: "包子漫画请求失败")
    } catch (_: Exception) {
        ApiResult.Error("包子漫画连接失败，请检查内置代理或切换节点后重试")
    }

    private fun emptyListPage() = ManwaListPage(emptyList(), hasMore = false)
}
