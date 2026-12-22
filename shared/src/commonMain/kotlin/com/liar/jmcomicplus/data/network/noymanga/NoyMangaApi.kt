package com.liar.jmcomicplus.data.network.noymanga

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.httpClientProxyOnly
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage
import com.liar.jmcomicplus.proxy.ProxyController
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import kotlinx.serialization.json.JsonObject

/** Native account, catalog and metadata only; this source does not access the official reader. */
internal object NoyMangaApi : ComicSourceApi {
    override val title = "NoyAcg"

    private const val ORIGIN = "https://noymanga.com"
    private const val JSON_MIME = "application/json"
    private const val COVER_MIME = "image/webp"
    private const val MAX_AUTH_BYTES = 16L * 1024
    private const val MAX_LIST_BYTES = 512L * 1024
    private const val MAX_COVER_BYTES = 8L * 1024 * 1024
    private const val LOGIN_REQUIRED = "请先登录后再查看漫画"
    private const val SESSION_CHANGED = "登录会话已变更，请重试"

    private val sessions = NoyMangaSessionStore()
    private val authRequests = Mutex()
    val signedIn: StateFlow<Boolean> = sessions.signedIn
    val sessionVersion: StateFlow<Long> = sessions.sessionVersion

    private val client by lazy {
        httpClientProxyOnly(retryOnConnectionFailure = false) {
            followRedirects = false
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 8_000
                requestTimeoutMillis = 20_000
                socketTimeoutMillis = 15_000
            }
        }
    }

    /** Called only by the user's explicit sign-in action. No configured cookie jar or retry. */
    suspend fun login(email: String, password: String): ApiResult<Unit> = result {
        val user = email.trim()
        if (user.isEmpty() || user.length > 254 || user.any(Char::isISOControl) ||
            password.isEmpty() || password.length > 1_024 || password.any(Char::isISOControl)
        ) fail("邮箱或密码无效")

        val attempt = sessions.beginLogin()
        // Do not let a previous explicit logout revoke a newer login if the server reuses a token.
        attempt.precedingLogout?.await()
        authRequests.withLock {
            val form = Parameters.build {
                append("user", user)
                append("pass", password)
            }
            val token = requestJson("/api/login", form, MAX_AUTH_BYTES, beforeRequest = {
                if (!sessions.isCurrent(attempt)) fail(SESSION_CHANGED)
            }) { payload, response ->
                parseNoyMangaLoginToken(payload, response.headers.getAll(HttpHeaders.SetCookie).orEmpty())
            }
            if (!sessions.completeLogin(attempt, token)) fail(SESSION_CHANGED)
            Unit
        }
    }

    /** Clear locally first; the outcome of the remote logout never restores session state. */
    suspend fun logout(): ApiResult<Unit> = result {
        val logout = sessions.beginLogout() ?: return@result Unit
        try {
            authRequests.withLock {
                requestJson("/api/logout", Parameters.Empty, MAX_AUTH_BYTES, session = logout.session) { payload, _ ->
                    when (noyMangaStatus(payload)) {
                        NoyMangaStatus.OK, NoyMangaStatus.LOGIN -> Unit
                        else -> fail("官网未确认退出登录")
                    }
                }
            }
        } finally {
            logout.completion.complete(Unit)
        }
    }

    override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> = result {
        if (!isNoyMangaHomeTag(tag) || page < 1) fail("无效的首页分类或页码")
        if (page != 1) return@result emptyPage()
        // Omit v=3/stream_all: this view requests only the four book rankings.
        authorizedJson("/api/home", Parameters.Empty, MAX_LIST_BYTES) { parseNoyMangaHome(it, tag) }
    }

    override suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage> = result {
        if (page !in 1..NOY_MANGA_MAX_SEARCH_PAGE) fail("无效的搜索页码")
        val query = keyword.trim()
        if (query.isEmpty()) return@result emptyPage()
        if (query.length > 200 || query.any(Char::isISOControl)) fail("搜索关键词无效或过长")
        val form = Parameters.build {
            append("value", query)
            append("type", "book")
            append("page", page.toString())
        }
        authorizedJson("/api/v4/search/fetch", form, MAX_LIST_BYTES) { parseNoyMangaSearch(it, page) }
    }

    override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> = result {
        val bookId = noyMangaBookId(comicId.toLong()) ?: fail("无效的漫画编号")
        authorizedJson("/api/v4/book/$bookId", null, NOY_MANGA_MAX_JSON_BYTES) { parseNoyMangaDetail(it, bookId) }
    }

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> =
        ApiResult.Error("$title：本应用不提供原生章节阅读或下载")

    override suspend fun loadImage(url: String): ApiResult<ImageBitmap> = result { imageBytes(url).decodeToImageBitmap() }

    /** Covers are credential-free HTTPS requests to one fixed first-party CDN path shape. */
    internal suspend fun imageBytes(url: String): ByteArray = sanitized {
        val cover = noyMangaCoverUrl(url) ?: fail("无效的封面地址")
        awaitProxy()
        client.prepareGet(cover) { header(HttpHeaders.Accept, COVER_MIME) }.execute { response ->
            response.readChecked(COVER_MIME, MAX_COVER_BYTES)
        }
    }

    private suspend fun <T> authorizedJson(
        path: String,
        form: Parameters?,
        limit: Long,
        parse: (JsonObject) -> T,
    ): T {
        val session = sessions.current() ?: fail(LOGIN_REQUIRED)
        return requestJson(path, form, limit, session, beforeRequest = {
            if (!sessions.isCurrent(session)) fail(SESSION_CHANGED)
        }) { payload, _ ->
            if (noyMangaStatus(payload) == NoyMangaStatus.LOGIN) {
                if (sessions.expire(session)) fail(LOGIN_REQUIRED)
                fail(SESSION_CHANGED)
            }
            val value = parse(payload)
            if (!sessions.isCurrent(session)) fail(SESSION_CHANGED)
            value
        }
    }

    /** All call sites are fixed relative routes or use the validated integer book ID. */
    private suspend fun <T> requestJson(
        path: String,
        form: Parameters?,
        limit: Long,
        session: NoyMangaSessionStore.Session? = null,
        beforeRequest: suspend () -> Unit = {},
        consume: suspend (JsonObject, HttpResponse) -> T,
    ): T {
        awaitProxy()
        beforeRequest()
        return client.prepareRequest("$ORIGIN$path") {
            header(HttpHeaders.Accept, JSON_MIME)
            // Browsing defaults to adult content on NoyAcg if the header is omitted.
            header("allow-adult", "false")
            if (session != null) header(HttpHeaders.Cookie, "$NOY_MANGA_SESSION_COOKIE=${session.token}")
            if (form != null) {
                method = HttpMethod.Post
                header(HttpHeaders.Origin, ORIGIN)
                setBody(FormDataContent(form))
            } else {
                method = HttpMethod.Get
            }
        }.execute { response ->
            val text = response.readChecked(JSON_MIME, limit).decodeToString(throwOnInvalidSequence = true)
            consume(parseNoyMangaResponse(text), response)
        }
    }

    private suspend fun HttpResponse.readChecked(mime: String, limit: Long): ByteArray {
        if (headers["cf-mitigated"].equals("challenge", ignoreCase = true)) fail("官网要求浏览器验证，请在官网操作")
        if (status != HttpStatusCode.OK) fail(when (status.value) {
            in 300..399 -> "官网返回重定向，应用未跟随"
            401, 403 -> "官网拒绝访问，请确认能正常打开官网"
            404 -> "未找到请求的内容"
            429 -> "请求过于频繁，请稍后再试"
            else -> "官网请求失败，请稍后重试"
        })
        if (!noyMangaMimeMatches(headers.getAll(HttpHeaders.ContentType)?.singleOrNull(), mime)) {
            fail("官网返回的内容类型不符")
        }
        val length = headers[HttpHeaders.ContentLength]
        if (length != null && length.toLongOrNull()?.let { it in 1L..limit } != true) fail("官网返回的内容大小无效")
        val bytes = bodyAsChannel().readRemaining(limit + 1).readByteArray()
        if (bytes.isEmpty() || bytes.size.toLong() > limit) fail("官网返回的内容大小无效")
        return bytes
    }

    private suspend fun awaitProxy() {
        val state = ProxyController.state.value
        if (!state.supported) fail("此平台暂不支持所需的内置代理")
        if (!state.enabled) fail("请先开启内置代理")
        if (state.running && !state.measuring) return
        val ready = withTimeoutOrNull(12_000) {
            ProxyController.state.first { !it.enabled || (it.running && !it.measuring) || (!it.busy && it.error.isNotBlank()) }
        }
        if (ready?.enabled != true || !ready.running || ready.measuring) fail("内置代理未就绪，请检查代理设置后重试")
    }

    private fun emptyPage() = ManwaListPage(emptyList(), hasMore = false)

    private suspend fun <T> sanitized(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: NoyMangaFailure) {
        throw e
    } catch (e: NoyMangaPayloadException) {
        fail(when (e.issue) {
            NoyMangaPayloadIssue.LOGIN_REQUIRED -> LOGIN_REQUIRED
            NoyMangaPayloadIssue.MALFORMED -> "官网返回的数据格式不符"
            NoyMangaPayloadIssue.REJECTED -> "官网未接受请求，请检查登录信息或稍后重试"
            NoyMangaPayloadIssue.UNAVAILABLE -> "此漫画不可用"
        })
    } catch (_: HttpRequestTimeoutException) {
        fail("连接超时，请检查网络和代理设置")
    } catch (_: Exception) {
        fail("请求失败，请检查网络、代理设置和官网是否可以访问")
    }

    private suspend fun <T> result(block: suspend () -> T): ApiResult<T> = try {
        ApiResult.Success(sanitized(block))
    } catch (e: NoyMangaFailure) {
        ApiResult.Error(e.userMessage)
    }

    private fun fail(message: String): Nothing = throw NoyMangaFailure("$title：$message")
    private class NoyMangaFailure(val userMessage: String) : IllegalStateException(userMessage)
}
