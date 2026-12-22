package com.liar.jmcomicplus.data.network.manwa

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.dto.decodeHtml
import com.liar.jmcomicplus.data.network.httpClientDirect
import com.liar.jmcomicplus.data.network.httpClientProxyOnly
import com.liar.jmcomicplus.proxy.ProxyController
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.time.TimeSource

/**
 * 漫蛙（ManWa）网页接口。
 *
 * 内容请求只访问当前官网；旧镜像不再是独立线路。列表返回 JSON，搜索、详情及章节返回 HTML。
 */
object ManwaApi : ComicSourceApi {

    override val title: String = "漫蛙"

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

    /** 一条可验证的内容线路。 */
    data class ManwaLine(
        val label: String,
        val baseUrl: String,
    )

    /** 当前官方内容站点。旧 manwaug.cc、manwauh.cc、manwaua.cc 仅会跳回此站。 */
    const val OFFICIAL_ORIGIN = "https://manwa.me"
    private const val OFFICIAL_HOST = "manwa.me"
    private const val IMAGE_CDN_HOST = "mwappimgs.cc"
    private const val PROBE_PATH = "/getBooks?page=1&tag=&end=&gender=-1&has_full=-1&area=&sort=-1&level=-1"
    private const val MAX_REDIRECTS = 4

    val lines = listOf(ManwaLine(OFFICIAL_HOST, OFFICIAL_ORIGIN))

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val directClient: HttpClient by lazy {
        httpClientDirect {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 8_000
                socketTimeoutMillis = 30_000
            }
        }
    }

    private val proxyClient: HttpClient by lazy {
        httpClientProxyOnly {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 8_000
                socketTimeoutMillis = 30_000
            }
        }
    }

    private val configuredProxy = MutableStateFlow<Boolean?>(null)
    private fun useProxy(): Boolean = configuredProxy.value ?: ProxyController.state.value.supported

    /** 兼容旧仓库的恢复调用。旧 Cookie 不带可信来源；官网会话仅留在独立浏览环境中。 */
    @Suppress("UNUSED_PARAMETER")
    fun configureSession(cookie: String?) = Unit

    /**
     * 代理和直连是相互独立的模式，不会自动互相切换。
     *
     * @param host 兼容旧设置。无论旧线路或自定义地址，内容都迁移到当前官网。
     * @param useProxy 为 true 时只走内置代理；为 false 时才可直连。
     */
    @Suppress("UNUSED_PARAMETER")
    fun configure(host: String?, useProxy: Boolean) {
        configuredProxy.value = useProxy
    }

    private fun client(useProxy: Boolean): HttpClient {
        if (!useProxy) return directClient
        val state = ProxyController.state.value
        if (!state.supported) fail("此平台不支持漫蛙所需的 App 内置代理")
        if (!state.enabled) fail("漫蛙已设为仅走内置代理，请先开启内置代理并选择节点")
        if (!state.running || state.port !in 1..65535) fail("漫蛙内置代理尚未就绪，请检查内置节点后重试")
        return proxyClient
    }

    private enum class ResponseKind(val accept: String) {
        LIST("application/json, text/javascript, */*; q=0.01"),
        PAGE("text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"),
        IMAGE("image/avif,image/webp,image/apng,image/*,*/*;q=0.8"),
    }

    private fun approvedUrl(value: String, base: Url? = null, image: Boolean = false): Url? {
        val address = value.trim().substringBefore('#')
        if (address.isEmpty() || address.any { it <= ' ' || it == '\u007f' || it == '\\' }) return null
        if (base == null && !address.startsWith("https://", ignoreCase = true)) return null
        val url = try {
            if (base == null) Url(address) else URLBuilder(base).apply {
                encodedParameters.clear()
                trailingQuery = false
                // Ktor treats a bare query as a relative path segment. HTTP redirects keep the current path.
                takeFrom(if (address.startsWith('?')) base.encodedPath.ifEmpty { "/" } + address else address)
            }.build()
        } catch (_: Exception) {
            return null
        }
        if (url.protocol != URLProtocol.HTTPS || url.port != 443 || url.user != null || url.password != null) return null
        return url.takeIf { it.host.equals(OFFICIAL_HOST, true) || (image && it.host.equals(IMAGE_CDN_HOST, true)) }
    }

    /** 供下载路径复用的精确主机判断，不把任意含有 manwa 字样的站点当作官网。 */
    fun isImageUrl(url: String): Boolean = approvedUrl(url, image = true) != null

    private suspend fun request(initialUrl: Url, kind: ResponseKind, useProxy: Boolean): Pair<HttpResponse, Url> {
        val client = client(useProxy)
        var url = initialUrl
        val visited = mutableSetOf<Url>()
        repeat(MAX_REDIRECTS + 1) { hop ->
            if (!visited.add(url)) fail("漫蛙官网发生循环跳转，已停止访问")
            val response = client.get(url) {
                header(HttpHeaders.UserAgent, USER_AGENT)
                header(HttpHeaders.Referrer, "$OFFICIAL_ORIGIN/")
                header(HttpHeaders.Accept, kind.accept)
                header(HttpHeaders.AcceptLanguage, "zh-CN,zh;q=0.9,en;q=0.7")
                if (kind == ResponseKind.LIST) header("X-Requested-With", "XMLHttpRequest")
            }
            val status = response.status.value
            if (response.status.isSuccess()) return response to url
            when (status) {
                301, 302, 303, 307, 308 -> {
                    if (hop == MAX_REDIRECTS) fail("漫蛙官网跳转次数过多，已停止访问")
                    url = response.headers[HttpHeaders.Location]
                        ?.let { approvedUrl(it, url, kind == ResponseKind.IMAGE) }
                        ?: fail("漫蛙返回了缺失或未经验证的跳转地址，已停止访问")
                }
                401, 403, 451 -> fail("漫蛙官网拒绝访问（HTTP $status），${retryHint(useProxy)}")
                404, 410 -> fail("漫蛙官网页面不存在或已下架（HTTP $status）")
                429 -> fail("漫蛙官网请求过于频繁（HTTP 429），请稍后重试")
                else -> fail("漫蛙官网返回 HTTP $status，请稍后重试")
            }
        }
        fail("漫蛙官网跳转次数过多，已停止访问")
    }

    private suspend fun fetch(path: String, kind: ResponseKind, useProxy: Boolean): Pair<String, Url> {
        val target = approvedUrl(OFFICIAL_ORIGIN + path) ?: fail("无效的漫蛙官网地址")
        val (response, url) = request(target, kind, useProxy)
        val text = response.bodyAsText()
        if (text.isBlank()) fail("漫蛙官网未返回内容，请稍后重试")
        val sample = text.take(12_000)
        if (sample.trimStart().removePrefix("\uFEFF").trimStart().startsWith('<') && (
                sample.contains("<title>Just a moment", ignoreCase = true) ||
                    sample.contains("/cdn-cgi/challenge-platform", ignoreCase = true) ||
                    sample.contains("cf-browser-verification", ignoreCase = true) ||
                    Regex("<title[^>]*>[^<]*(?:网址跳转中|江苏反诈)", RegexOption.IGNORE_CASE).containsMatchIn(sample)
                )
        ) {
            fail("漫蛙官网返回了验证或拦截页面，${retryHint(useProxy)}")
        }
        return text to url
    }

    private fun parseBooks(text: String, useProxy: Boolean): JsonArray {
        val root = try {
            json.parseToJsonElement(text.trim().removePrefix("\uFEFF")) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        } ?: fail("漫蛙官网未返回有效的列表数据，${retryHint(useProxy)}")
        val list = root["books"] as? JsonArray
            ?: fail("漫蛙官网未返回有效的列表数据，${retryHint(useProxy)}")
        if (root.containsKey("err") && (root["err"] as? JsonPrimitive)?.intOrNull != 0) {
            fail("漫蛙官网列表暂不可用，请稍后重试")
        }
        return list
    }

    private class ManwaFailure(message: String) : IllegalStateException(message)

    private fun fail(message: String): Nothing = throw ManwaFailure(message)

    private fun retryHint(useProxy: Boolean): String = if (useProxy) {
        "请在 App 内更换内置代理节点后重试"
    } else {
        "请检查网络，或在 App 内切换到内置代理后重试"
    }

    private fun safeFailure(error: Exception, context: String, useProxy: Boolean): ManwaFailure {
        if (error is CancellationException) throw error
        if (error is ManwaFailure) return error
        val types = generateSequence<Throwable>(error) { it.cause }.take(8).map { it::class.simpleName }.toSet()
        val reason = when {
            types.any { it == "CertificateException" || it == "CertPathValidatorException" ||
                it == "CertificateExpiredException" || it == "CertificateNotYetValidException" ||
                it == "SSLPeerUnverifiedException" } -> "HTTPS 证书校验未通过"
            types.any { it == "SSLHandshakeException" || it == "SSLException" } -> "HTTPS 安全连接失败"
            types.any { it?.endsWith("TimeoutException") == true } -> "连接超时"
            types.contains("UnknownHostException") -> "无法解析官网地址"
            else -> "暂时无法连接官网"
        }
        val mode = if (useProxy) "内置代理" else "直连"
        return ManwaFailure("漫蛙${context}失败（$mode）：$reason，${retryHint(useProxy)}")
    }

    private suspend fun <T> result(context: String, block: suspend (Boolean) -> T): ApiResult<T> {
        val useProxy = useProxy()
        return try {
            ApiResult.Success(block(useProxy))
        } catch (error: Exception) {
            ApiResult.Error(safeFailure(error, context, useProxy).message ?: "漫蛙${context}失败")
        }
    }

    private fun String.clean(): String = replace(Regex("<[^>]+>"), "").decodeHtml().trim()

    private fun String.imageUrl(base: Url): String = approvedUrl(decodeHtml(), base, image = true)?.toString().orEmpty()

    private fun JsonObject.text(key: String): String = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()

    // ---------------- 列表 / 分类 ----------------

    suspend fun list(
        page: Int,
        tag: String = "",
        gender: String = "-1",
        area: String = "",
        sort: String = "-1",
        end: String = "",
    ): ApiResult<ManwaListPage> = result("列表加载") { useProxy ->
        val query = buildString {
            append("?page=").append(page)
            append("&tag=").append(tag.encodeURLParameter())
            append("&end=").append(end.encodeURLParameter())
            append("&gender=").append(gender.encodeURLParameter())
            append("&has_full=-1")
            append("&area=").append(area.encodeURLParameter())
            append("&sort=").append(sort.encodeURLParameter())
            append("&level=-1")
        }
        val (body, url) = fetch("/getBooks$query", ResponseKind.LIST, useProxy)
        val books = parseBooks(body, useProxy)
        val comics = books.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = item.text("id").toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val name = item.text("book_name").decodeHtml()
            val cover = item.text("cover_url").imageUrl(url)
            val tags = item.text("tags")
                .split('|').map { it.trim() }.filter { it.isNotBlank() }
            val last = item.text("last_chapter")
            val lastTime = item.text("last_time").toLongOrNull() ?: 0L
            val summary = item.text("summary").clean()
            val endFlag = item.text("end").toIntOrNull() ?: 0
            JmComic(
                id = -id,
                name = name,
                description = summary,
                tagList = tags,
                coverUrl = cover,
                updateAt = lastTime,
                chapters = if (last.isNotBlank()) {
                    listOf(ComicChapter(id = 0L, title = last))
                } else {
                    emptyList()
                },
                // 借用 uploader 字段显示状态，避免改动模型。
                uploader = if (endFlag == 1) "已完结" else "连载中",
            )
        }
        if (books.isNotEmpty() && comics.isEmpty()) fail("漫蛙官网列表格式已变更，暂时无法读取")
        ManwaListPage(comics = comics, hasMore = comics.isNotEmpty())
    }

    // ---------------- 搜索 ----------------

    suspend fun search(keyword: String, page: Int = 1): ApiResult<ManwaListPage> = result("搜索") { useProxy ->
        val query = buildString {
            append("?keyword=").append(keyword.encodeURLParameter())
            if (page > 1) append("&page=").append(page)
        }
        val (body, url) = fetch("/search$query", ResponseKind.PAGE, useProxy)
        val block = Regex("<ul\\b[^>]*class=[\"'][^\"']*\\bbook-list\\b[^\"']*[\"'][^>]*>([\\s\\S]*?)</ul>")
            .find(body)?.groupValues?.get(1)
            ?: fail("漫蛙官网未返回预期的搜索结果页，${retryHint(useProxy)}")
        val comics = Regex("<li[\\s\\S]*?/book/(\\d+)[\\s\\S]*?</li>")
            .findAll(block)
            .mapNotNull { match ->
                val item = match.value
                val id = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                val anchorTitle = Regex("/book/$id\"\\s+title=\"([^\"]*)\"")
                    .find(item)?.groupValues?.get(1).orEmpty()
                val title = Regex("book-list-info-title[^>]*>\\s*([^<]+)").find(item)
                    ?.groupValues?.get(1)?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: anchorTitle
                val cover = Regex("(?:data-original|src)=\"([^\"]+)\"").find(item)
                    ?.groupValues?.get(1)?.imageUrl(url).orEmpty()
                val author = Regex("book-list-info-bottom-item[^>]*>\\s*(?:作者[：:]\\s*)?([^<]+)")
                    .find(item)?.groupValues?.get(1)?.replace("...", "")?.trim().orEmpty()
                JmComic(
                    id = -id,
                    name = title,
                    authorList = listOf(author).filter { it.isNotBlank() && it != "N/A" },
                    coverUrl = cover,
                )
            }
            .distinctBy { it.id }
            .toList()
        ManwaListPage(comics = comics, hasMore = comics.isNotEmpty())
    }

    // ---------------- 详情 ----------------

    suspend fun detail(comicId: Int): ApiResult<JmComic> = result("详情加载") { useProxy ->
        val (body, url) = fetch("/book/$comicId", ResponseKind.PAGE, useProxy)
        val title = Regex("detail-main-info-title[^>]*>\\s*([^<]+)")
            .find(body)?.groupValues?.get(1)?.trim().orEmpty()
        if (title.isBlank()) fail("漫蛙官网未返回漫画详情，作品可能已下架或网站结构已变更")
        val cover = Regex("detail-main-cover[\\s\\S]{0,600}?(?:data-original|src)=\"([^\"]+)\"")
            .find(body)?.groupValues?.get(1)?.imageUrl(url).orEmpty()
        val tags = Regex("info-tag-span[^>]*>\\s*([^<]{1,40}?)\\s*<")
            .findAll(body).map { it.groupValues[1].trim() }.filter { it.isNotBlank() }.toList()
        val author = Regex("detail-main-info-author[\\s\\S]{0,300}?detail-main-info-value[^>]*>\\s*([^<]+)")
            .find(body)?.groupValues?.get(1)?.trim().orEmpty()
        val desc = Regex("class=\"[^\"]*detail-desc[^\"]*\"[^>]*>([\\s\\S]{0,3000}?)</div>")
            .find(body)?.groupValues?.get(1)?.clean().orEmpty()
        val chapters = Regex("href=\"/chapter/(\\d+)\"[^>]*title=\"([^\"]*)\"")
            .findAll(body)
            .mapNotNull { m ->
                val id = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                val name = m.groupValues[2].trim().ifBlank { "第 $id 话" }
                ComicChapter(id = -id, title = name)
            }
            .distinctBy { it.id }
            .toList()
        if (chapters.isEmpty()) fail("该漫画暂无章节")
        val updateAt = Regex("更新时间[：:]\\s*([\\d-]+)")
            .find(body)?.groupValues?.get(1)?.let { runCatching { it.take(10) }.getOrNull() } ?: ""
        JmComic(
            id = -comicId,
            name = title,
            authorList = listOf(author).filter { it.isNotBlank() },
            description = desc,
            tagList = tags,
            coverUrl = cover,
            chapters = chapters,
            uploader = if (updateAt.isNotBlank()) "更新 $updateAt" else "",
        )
    }

    // ---------------- 章节图片 ----------------

    suspend fun chapterImages(chapterId: Long): ApiResult<List<String>> = result("章节加载") { useProxy ->
        val (body, base) = fetch("/chapter/$chapterId", ResponseKind.PAGE, useProxy)
        val images = Regex("(?:data-r-src|data-original|src)=\"([^\"]+)\"")
            .findAll(body)
            .map { it.groupValues[1] }
            .filter { url ->
                url.contains("/upload") &&
                    Regex("\\.(jpg|jpeg|png|webp)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(url) &&
                    !url.contains("imagecover") &&
                    !url.contains("mwmissing")
            }
            .map { it.imageUrl(base) }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
        if (images.isEmpty()) fail("漫蛙官网未返回可识别的章节图片，章节可能不可用或网站结构已变更")
        images
    }

    // ---------------- 线路测速 ----------------

    /**
     * 测量指定访问模式能否取得真实的官网列表；失败返回 -1，不跨模式重试。
     */
    suspend fun measureLine(baseUrl: String, useProxy: Boolean = false): Int {
        if (!baseUrl.trim().trimEnd('/').equals(OFFICIAL_ORIGIN, ignoreCase = true)) return -1
        val mark = TimeSource.Monotonic.markNow()
        return try {
            withTimeoutOrNull(6_000) {
                val (body, _) = fetch(PROBE_PATH, ResponseKind.LIST, useProxy)
                val books = parseBooks(body, useProxy)
                if (books.any { element ->
                    (element as? JsonObject)?.text("id")?.toIntOrNull()?.let { it > 0 } == true
                }) mark.elapsedNow().inWholeMilliseconds.toInt().coerceAtLeast(1) else -1
            } ?: -1
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            -1
        }
    }

    /** 按指定访问模式测量当前官网。 */
    suspend fun measureAllLines(
        useProxy: Boolean = false,
        onLineMeasured: (String, Int) -> Unit = { _, _ -> },
    ): Map<String, Int> = coroutineScope {
        lines.map { line ->
            async {
                val result = line.baseUrl to measureLine(line.baseUrl, useProxy)
                onLineMeasured(result.first, result.second)
                result
            }
        }.awaitAll().toMap()
    }

    suspend fun fetchImage(url: String): ApiResult<ImageBitmap> = result("图片加载") { useProxy ->
        val bytes = imageBytes(url, useProxy)
        val bitmap = try {
            bytes.decodeToImageBitmap()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            fail("漫蛙图片解码失败")
        }
        if (bitmap.width <= 0 || bitmap.height <= 0) fail("漫蛙图片解码失败")
        bitmap
    }

    /** 下载漫蛙图片原始字节（供下载引擎落盘使用；含必要的 UA/Referer 与解密）。 */
    suspend fun downloadImageBytes(url: String): ByteArray {
        val useProxy = useProxy()
        return try {
            imageBytes(url, useProxy)
        } catch (error: Exception) {
            throw safeFailure(error, "图片下载", useProxy)
        }
    }

    private suspend fun imageBytes(url: String, useProxy: Boolean): ByteArray {
        val target = approvedUrl(url, image = true) ?: fail("漫蛙图片地址未经验证，已停止访问")
        val (response, _) = request(target, ResponseKind.IMAGE, useProxy)
        val raw = response.body<ByteArray>()
        if (raw.isEmpty()) fail("漫蛙官网未返回图片内容")
        return decryptImageBytesIfNeeded(raw).takeIf(::looksLikeImage)
            ?: fail("漫蛙官网未返回可识别的图片，${retryHint(useProxy)}")
    }

    /**
     * 对已下载的原始字节做「是否需要解密」判定。
     * 下载链路里若因域名判定失败走到了不解密的客户端，会拿到密文（头不是任何图片格式）；
     * 这里作为兜底：不是图片就尝试解密，解不开则原样返回。
     */
    fun decryptImageBytesIfNeeded(raw: ByteArray): ByteArray =
        if (looksLikeImage(raw)) raw else (decryptManwaImage(raw) ?: raw)

    /** 字节是否是合法图片头（供仓库层兜底判断用）。 */
    fun looksLikeImageBytes(bytes: ByteArray): Boolean = looksLikeImage(bytes)

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        if (bytes.size >= 12 && bytes.decodeToString(4, 8) == "ftyp" &&
            bytes.decodeToString(8, 12) in setOf("avif", "avis", "heic", "heix")
        ) return true
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        return (b0 == 0xFF && b1 == 0xD8) || // jpeg
            (b0 == 0x89 && b1 == 0x50) || // png
            (b0 == 0x52 && b1 == 0x49) || // webp RIFF
            (b0 == 0x47 && b1 == 0x49) // gif
    }

    // ---------------- 统一内容源接口适配 ----------------

    override suspend fun homeList(
        page: Int,
        tag: String,
        sort: String,
    ): ApiResult<ManwaListPage> = list(page = page, tag = tag, sort = sort)

    override suspend fun searchComics(
        keyword: String,
        page: Int,
    ): ApiResult<ManwaListPage> = search(keyword = keyword, page = page)

    override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> = detail(-comicId)

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> =
        chapterImages(-chapterId)

    override suspend fun loadImage(url: String): ApiResult<ImageBitmap> = fetchImage(url)
}

data class ManwaListPage(
    val comics: List<JmComic>,
    val hasMore: Boolean,
)
