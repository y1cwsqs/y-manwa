package com.liar.jmcomicplus.data.network.wnacg

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.httpClientProxyOnly
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage
import com.liar.jmcomicplus.proxy.ProxyController
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class WnacgOfficialShelfPage(val comics: List<JmComic>, val groups: List<WnacgShelfGroup>, val hasNext: Boolean)

/** Public gallery pages linked by wnacglink.com. One album is one reader chapter. */
internal object WnacgApi : ComicSourceApi {
    override val title = "绅士漫画"

    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
    val loginOrigin: String get() = wnacgMirrors.first()
    val imageReferer: String get() = "$loginOrigin/"
    private val lastMirror = MutableStateFlow(loginOrigin)
    private val _koreanCategory = MutableStateFlow<Int?>(null)
    val koreanCategory = _koreanCategory.asStateFlow()

    private val client by lazy {
        httpClientProxyOnly {
            // Never follow a redirect out of an origin to which a WebView cookie was attached.
            followRedirects = false
            install(HttpTimeout) {
                connectTimeoutMillis = 5_000
                requestTimeoutMillis = 20_000
                socketTimeoutMillis = 15_000
            }
        }
    }

    override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> = result {
        if (tag == "korean") {
            val category = _koreanCategory.value ?: error("韩漫需先登录绅士漫画")
            val path = wnacgCategoryPage(category, page)
            val html = fetchSignedInPage(path)
            if (parseWnacgKoreanCategory(html, loginOrigin) != category) {
                _koreanCategory.value = null
                error("网站未返回韩漫分类，请重新登录并验证")
            }
            val albums = parseWnacgAlbums(html)
            return@result ManwaListPage(
                albums.map { it.asComic() },
                wnacgCategoryHasNext(html, loginOrigin, category, page),
            )
        }
        val path = wnacgCatalogPath(page, tag, sort) ?: return@result ManwaListPage(emptyList(), false)
        val html = fetchHtml(path)
        val albums = parseWnacgAlbums(html)
        check(albums.isNotEmpty()) { "绅士漫画未解析到列表，网站结构可能已变更" }
        val hasMore = wnacgCatalogPath(page + 1, tag, sort)?.let { wnacgHasCatalogLink(html, it) } == true
        ManwaListPage(albums.map { it.asComic() }, hasMore)
    }

    suspend fun fetchAccountPage(): ApiResult<WnacgAccountProbe> = result {
        awaitProxy()
        probeWnacgAccount(loginOrigin) { path ->
            val cookie = wnacgSessionCookie("$loginOrigin$path")
            fetchHtmlAt(loginOrigin, path, referer = "/", cookie = cookie, verifyingAccount = true)
        }
    }

    fun updateKoreanCategoryFromAccountPage(html: String?) {
        _koreanCategory.value = html?.let { parseWnacgKoreanCategory(it, loginOrigin) }
    }

    /** Read current official favorites without modifying the site or any local/JM favorite store. */
    suspend fun loadOfficialShelf(groupId: Int, page: Int): ApiResult<WnacgOfficialShelfPage> = result {
        awaitProxy()
        val path = wnacgShelfPath(groupId, page)
        val url = "$loginOrigin$path"
        val cookie = wnacgSessionCookie(url) ?: error("请先登录绅士漫画官网，再刷新官网收藏。")
        val html = fetchHtmlAt(loginOrigin, path, referer = WNACG_MEMBER_CENTER_PATH, cookie = cookie, verifyingAccount = true)
            ?: error("官网书架暂未返回数据，请检查内置代理或打开官网书架。")
        check(html.length <= WNACG_MAX_SHELF_HTML) { "官网书架页面过大，请打开网页书架。" }
        val shelf = withContext(Dispatchers.Default) {
            check(!isWnacgShelfSignedOut(html, loginOrigin)) { "绅士漫画官网尚未登录或登录已过期，请重新登录。" }
            parseWnacgShelf(html, loginOrigin, groupId, page)
                ?: error("暂时无法识别官网书架内容，请尝试打开网页书架。本地收藏不受影响。")
        }
        check(cookie == wnacgSessionCookie(url)) { "官网登录状态已变更，请刷新官网收藏。" }
        WnacgOfficialShelfPage(shelf.albums.map { it.asComic() }, shelf.groups, shelf.hasNext)
    }

    override suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage> = result {
        val query = keyword.trim().encodeURLParameter()
        if (query.isEmpty()) return@result ManwaListPage(emptyList(), false)
        val html = fetchHtml("/search/index.php?q=$query&m=&syn=yes&f=_all&s=create_time_DESC&p=$page")
        val albums = parseWnacgAlbums(html)
        check(albums.isNotEmpty() || html.contains("q-form")) { "绅士漫画搜索页结构异常" }
        ManwaListPage(albums.map { it.asComic() }, wnacgHasNextPage(html, page, search = true))
    }

    override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> = result {
        val aid = wnacgAlbumId(comicId.toLong()) ?: error("无效的绅士漫画编号")
        val detail = parseWnacgDetails(fetchHtml("/photos-index-aid-$aid.html"))
            ?: error("绅士漫画未解析到详情（编号 $aid）。若官网也打不开，漫画可能已下架或需要登录。")
        JmComic(
            id = comicId,
            name = detail.title,
            coverUrl = detail.cover,
            tagList = detail.tags,
            chapters = listOf(ComicChapter(id = comicId.toLong(), title = "全一册", sort = 1)),
        )
    }

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> = result {
        val aid = wnacgAlbumId(chapterId) ?: error("无效的绅士漫画章节编号")
        parseWnacgReaderIndex(fetchHtml("/photos-item-aid-$aid.html", "/photos-slide-aid-$aid.html"))
            .also { check(it.isNotEmpty()) { "绅士漫画未解析到正文图片（编号 $aid），请确认官网能否打开后重试。" } }
    }

    override suspend fun loadImage(url: String): ApiResult<ImageBitmap> = result {
        downloadImageBytes(url).decodeToImageBitmap()
    }

    suspend fun downloadImageBytes(url: String): ByteArray {
        val imageUrl = wnacgImageUrl(url) ?: error("无效的绅士漫画图片地址")
        awaitProxy()
        val bytes = try {
            val response = client.get(imageUrl) {
                header(HttpHeaders.UserAgent, USER_AGENT)
                header("Referer", imageReferer)
            }
            check(response.status.isSuccess()) { "HTTP ${response.status.value}" }
            check(response.headers[HttpHeaders.ContentType]?.startsWith("image/", ignoreCase = true) == true) {
                "服务器未返回图片"
            }
            response.body<ByteArray>().also { check(it.isNotEmpty()) { "图片内容为空" } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = (e as? IllegalStateException)?.message?.let { "（$it）" }.orEmpty()
            error("绅士漫画图片加载失败$detail，请检查代理线路")
        }
        return bytes
    }

    private suspend fun fetchHtml(path: String, referer: String = "/"): String {
        awaitProxy()
        // Signed-in album/reader requests must stay on the login origin with cookies scoped to that URL.
        if (wnacgSessionCookie("$loginOrigin$path") != null) return fetchSignedInPage(path, referer)
        val preferred = lastMirror.value
        for (origin in listOf(preferred) + wnacgMirrors.filterNot { it == preferred }) {
            val html = try {
                fetchHtmlAt(origin, path, referer)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SiteStatus) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (html != null) {
                lastMirror.value = origin
                return html
            }
        }
        error("无法连接绅士漫画线路，请检查网络或开启 App 内置代理后重试")
    }

    private suspend fun fetchSignedInPage(path: String, referer: String = "/"): String {
        awaitProxy()
        val cookie = wnacgSessionCookie("$loginOrigin$path") ?: error("请先登录绅士漫画")
        return fetchHtmlAt(loginOrigin, path, referer, cookie)
            ?: error("暂时无法连接页面，请检查内置代理线路")
    }

    private suspend fun fetchHtmlAt(
        origin: String,
        path: String,
        referer: String,
        cookie: String? = null,
        verifyingAccount: Boolean = false,
    ): String? =
        withTimeoutOrNull(7_000) {
            val response = client.get("$origin$path") {
                header(HttpHeaders.UserAgent, if (cookie != null) wnacgSessionUserAgent() ?: USER_AGENT else USER_AGENT)
                header("Referer", "$origin$referer")
                if (origin == loginOrigin && cookie != null) header(HttpHeaders.Cookie, cookie)
                if (verifyingAccount) header(HttpHeaders.CacheControl, "no-cache, no-store")
            }
            val status = response.status.value
            when {
                response.status.isSuccess() -> response.bodyAsText()
                status in 300..399 || status == 408 || status in 500..599 -> null
                else -> throw SiteStatus(status)
            }
        }

    private suspend fun awaitProxy() {
        val state = ProxyController.state.value
        check(state.supported) { "此平台暂不支持绅士漫画所需的内置代理" }
        check(state.enabled) { "绅士漫画需使用内置代理，请先开启代理" }
        if (state.running) return
        val ready = withTimeoutOrNull(12_000) {
            ProxyController.state.first { !it.enabled || it.running || (!it.busy && it.error.isNotBlank()) }
        }
        check(ready?.running == true && ready.enabled) { "内置代理未就绪，请检查代理设置后重试" }
    }

    private suspend fun <T> result(block: suspend () -> T): ApiResult<T> = try {
        ApiResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: "绅士漫画加载失败")
    }

    private fun WnacgAlbum.asComic() = JmComic(id = -(WNACG_ID_OFFSET + aid), name = title, coverUrl = cover)
    private class SiteStatus(code: Int) : IllegalStateException("绅士漫画返回 HTTP $code")
}
