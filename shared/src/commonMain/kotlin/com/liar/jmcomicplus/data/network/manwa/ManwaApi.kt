package com.liar.jmcomicplus.data.network.manwa

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import com.liar.jmcomicplus.data.network.dto.decodeHtml
import com.liar.jmcomicplus.data.network.httpClient
import com.liar.jmcomicplus.data.network.httpClientDirect
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.http.parametersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.TimeSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 漫蛙（ManWa）网页接口。
 *
 * 站点域名会不定期更换，按官方走失页顺序轮换；命中后记住可用域名。
 * 列表接口返回 JSON，其余（搜索/详情/章节）返回 HTML，这里用正则抽取。
 */
object ManwaApi : ComicSourceApi {

    override val title: String = "漫蛙"

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"

    /** 一条可选直连线路。 */
    data class ManwaLine(
        val label: String,
        val baseUrl: String,
    )

    /** 直连线路：仅保留支持旧版 /getBooks 接口的域名。官方新域名（mseeowpm/mmwwaapp/wz65）已改用 /api 新接口，不支持本接口。 */
    val lines = listOf(
        ManwaLine("manwaug.cc", "https://manwaug.cc"),
        ManwaLine("manwauh.cc", "https://manwauh.cc"),
        ManwaLine("manwaua.cc", "https://manwaua.cc"),
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val directClient: HttpClient by lazy {
        httpClientDirect {
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
            }
        }
    }

    private val proxyClient: HttpClient by lazy {
        httpClient {
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
            }
        }
    }

    private val measureClient: HttpClient by lazy {
        httpClientDirect {
            install(HttpTimeout) {
                requestTimeoutMillis = 6_000
                connectTimeoutMillis = 3_000
                socketTimeoutMillis = 6_000
            }
        }
    }

    @Volatile
    private var selectedHost: String? = null

    @Volatile
    private var useProxy: Boolean = false

    /** 登录会话 Cookie(PHPSESSID),由源账号登录流程注入。 */
    @Volatile
    private var sessionCookie: String? = null

    fun configureSession(cookie: String?) {
        sessionCookie = cookie?.takeIf { it.isNotBlank() }
        // 退出登录时一并清掉登录线路，避免残留域名影响下次会话判定。
        if (sessionCookie == null) {
            loginHost = null
            captchaHost = null
        }
    }

    fun currentSession(): String? = sessionCookie

    /**
     * 配置访问方式：指定直连线路，或切换走内置代理。
     *
     * @param host 直连线路 base url，空表示自动轮换。
     * @param useProxy 是否走内置代理。
     */
    fun configure(host: String?, useProxy: Boolean) {
        selectedHost = host?.takeIf { it.isNotBlank() }
        this.useProxy = useProxy
    }

    private fun activeClient(): HttpClient = if (useProxy) proxyClient else directClient

    private val hostMutex = Mutex()
    private var activeHost: String? = null

    /** 登录成功时所用的线路域名：漫蛙各镜像的 Cookie 互不共享，站内页必须走同一域名。 */
    @Volatile
    private var loginHost: String? = null

    /** 拉取验证码时命中的域名：登录必须复用同一域名，否则拿到的会话 Cookie 不属于登录域名。 */
    @Volatile
    private var captchaHost: String? = null

    /** 当前会话对应的线路域名（优先登录域名，其次活跃/选中域名）。 */
    fun sessionHost(): String? = loginHost ?: selectedHost ?: activeHost

    private suspend fun currentHost(): String? = hostMutex.withLock { activeHost }

    private suspend fun rememberHost(host: String) {
        hostMutex.withLock { activeHost = host }
    }

    private suspend fun fetch(path: String, wantJson: Boolean): Pair<String, String> {
        val preferred = selectedHost ?: currentHost()
        val ordered = buildList {
            preferred?.let { add(it) }
            lines.forEach { if (it.baseUrl != preferred) add(it.baseUrl) }
        }
        var lastError: Exception? = null
        // 选中的访问方式（代理/直连）打不开时，自动换另一种再试一轮，避免一条线路异常就整页失败。
        val clients = if (useProxy) {
            listOf(proxyClient, directClient)
        } else {
            listOf(directClient, proxyClient)
        }
        for (host in ordered) {
            for (client in clients) {
                try {
                    val response = client.get(host + path) {
                        header("User-Agent", USER_AGENT)
                        header("Referer", "$host/")
                        header("Accept", if (wantJson) {
                            "application/json, text/javascript, */*; q=0.01"
                        } else {
                            "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
                        })
                        header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.7")
                        if (wantJson) header("X-Requested-With", "XMLHttpRequest")
                        sessionCookie?.let { header("Cookie", it) }
                    }
                    val text = response.bodyAsText()
                    if (text.isBlank()) {
                        lastError = IllegalStateException("$host 返回空内容")
                        continue
                    }
                    if (isBlockedPage(text)) {
                        lastError = IllegalStateException("$host 被拦截或正在跳转")
                        continue
                    }
                    if (wantJson && !text.trimStart().startsWith("{")) {
                        lastError = IllegalStateException("$host 返回的不是列表数据")
                        continue
                    }
                    rememberHost(host)
                    return text to host
                } catch (e: Exception) {
                    lastError = e
                }
            }
        }
        throw lastError ?: IllegalStateException("漫蛙所有域名都连不上")
    }

    private fun isBlockedPage(text: String): Boolean {
        val sample = text.take(4000)
        return sample.contains("Just a moment", ignoreCase = true) ||
            sample.contains("challenge-platform", ignoreCase = true) ||
            sample.contains("cf-browser-verification", ignoreCase = true) ||
            sample.contains("网址跳转中", ignoreCase = true) ||
            sample.contains("江苏反诈", ignoreCase = true)
    }

    private fun String.clean(): String = replace(Regex("<[^>]+>"), "").decodeHtml().trim()

    private fun String.absolute(host: String): String = when {
        isBlank() -> ""
        // 保留原协议：部分镜像/CDN 仅支持 http，强制升级 https 会导致图片加载失败。
        // 明文访问由 network_security_config 的 cleartext 放行。
        startsWith("http://") || startsWith("https://") -> this
        startsWith("//") -> "https:$this"
        startsWith("/") -> host + this
        else -> "$host/$this"
    }

    // ---------------- 列表 / 分类 ----------------

    suspend fun list(
        page: Int,
        tag: String = "",
        gender: String = "-1",
        area: String = "",
        sort: String = "-1",
        end: String = "",
    ): ApiResult<ManwaListPage> = try {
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
        val (body, host) = fetch("/getBooks$query", wantJson = true)
        val root = json.parseToJsonElement(body.trim()).jsonObject
        val books = root["books"]?.jsonArray.orEmpty()
        val comics = books.mapNotNull { element ->
            val item = element.jsonObject
            val id = item["id"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return@mapNotNull null
            val name = item["book_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val cover = item["cover_url"]?.jsonPrimitive?.contentOrNull.orEmpty().absolute(host)
            val tags = item["tags"]?.jsonPrimitive?.contentOrNull.orEmpty()
                .split('|').map { it.trim() }.filter { it.isNotBlank() }
            val last = item["last_chapter"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val lastTime = item["last_time"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
            val summary = item["summary"]?.jsonPrimitive?.contentOrNull.orEmpty().clean()
            val endFlag = item["end"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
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
        ApiResult.Success(ManwaListPage(comics = comics, hasMore = comics.isNotEmpty()))
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: "漫蛙列表加载失败")
    }

    // ---------------- 搜索 ----------------

    suspend fun search(keyword: String, page: Int = 1): ApiResult<ManwaListPage> = try {
        val query = buildString {
            append("?keyword=").append(keyword.encodeURLParameter())
            if (page > 1) append("&page=").append(page)
        }
        val (body, host) = fetch("/search$query", wantJson = false)
        val start = body.indexOf("book-list")
        val block = if (start >= 0) {
            val end = body.indexOf("</ul>", start).let { if (it < 0) body.length else it }
            body.substring(start, end)
        } else {
            ""
        }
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
                    ?.groupValues?.get(1)?.absolute(host).orEmpty()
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
        ApiResult.Success(ManwaListPage(comics = comics, hasMore = comics.isNotEmpty()))
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: "漫蛙搜索失败")
    }

    // ---------------- 详情 ----------------

    suspend fun detail(comicId: Int): ApiResult<JmComic> = try {
        val (body, host) = fetch("/book/$comicId", wantJson = false)
        val title = Regex("detail-main-info-title[^>]*>\\s*([^<]+)")
            .find(body)?.groupValues?.get(1)?.trim().orEmpty()
        if (title.isBlank()) throw IllegalStateException("漫画不存在或已被删除")
        val cover = Regex("detail-main-cover[\\s\\S]{0,600}?(?:data-original|src)=\"([^\"]+)\"")
            .find(body)?.groupValues?.get(1)?.absolute(host).orEmpty()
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
        if (chapters.isEmpty()) throw IllegalStateException("该漫画暂无章节")
        val updateAt = Regex("更新时间[：:]\\s*([\\d-]+)")
            .find(body)?.groupValues?.get(1)?.let { runCatching { it.take(10) }.getOrNull() } ?: ""
        ApiResult.Success(
            JmComic(
                id = -comicId,
                name = title,
                authorList = listOf(author).filter { it.isNotBlank() },
                description = desc,
                tagList = tags,
                coverUrl = cover,
                chapters = chapters,
                uploader = if (updateAt.isNotBlank()) "更新 $updateAt" else "",
            ),
        )
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: "漫蛙详情加载失败")
    }

    // ---------------- 章节图片 ----------------

    suspend fun chapterImages(chapterId: Long): ApiResult<List<String>> = try {
        val (body, host) = fetch("/chapter/$chapterId", wantJson = false)
        val images = Regex("(?:data-r-src|data-original|src)=\"([^\"]+)\"")
            .findAll(body)
            .map { it.groupValues[1] }
            .filter { url ->
                url.contains("/upload") &&
                    Regex("\\.(jpg|jpeg|png|webp)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(url) &&
                    !url.contains("imagecover") &&
                    !url.contains("mwmissing")
            }
            .map { it.absolute(host) }
            .distinct()
            .toList()
        if (images.isEmpty()) throw IllegalStateException("章节里没有找到图片")
        ApiResult.Success(images)
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: "漫蛙章节加载失败")
    }

    // ---------------- 线路测速 ----------------

    /**
     * 直连线路测速：不经过代理（强制 NO_PROXY），直接访问该镜像域名的延迟。
     * 返回延迟 ms，-1 表示不可达或被拦截。与「内置代理」的节点测速是两套独立概念。
     */
    suspend fun measureLine(baseUrl: String): Int {
        // 直连优先：蜂窝网络可直连这些域名；代理节点未必可达，先直连更快更准。
        val clients = listOf(directClient, proxyClient)
        for (client in clients) {
            val mark = TimeSource.Monotonic.markNow()
            try {
                val response = client.get(
                    "$baseUrl/getBooks?page=1&tag=&end=&gender=-1&has_full=-1&area=&sort=-1&level=-1",
                ) {
                    header("User-Agent", USER_AGENT)
                    header("Referer", "$baseUrl/")
                    header("X-Requested-With", "XMLHttpRequest")
                }
                val text = response.bodyAsText()
                if (text.isBlank() || isBlockedPage(text) || !text.trimStart().startsWith("{")) {
                    continue
                }
                return mark.elapsedNow().inWholeMilliseconds.toInt()
            } catch (e: Exception) {
                // 换下一个 client 继续试
            }
        }
        return -1
    }

    /** 并发测速全部直连线路。 */
    suspend fun measureAllLines(): Map<String, Int> = coroutineScope {
        lines.map { line ->
            async { line.baseUrl to measureLine(line.baseUrl) }
        }.awaitAll().toMap()
    }

    suspend fun fetchImage(url: String): ApiResult<ImageBitmap> = try {
        val host = currentHost() ?: selectedHost ?: lines.first().baseUrl
        val response = activeClient().get(url) {
            header("User-Agent", USER_AGENT)
            header("Referer", "$host/")
            header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
        }
        val raw = response.body<ByteArray>()
        val bytes = if (looksLikeImage(raw)) raw else decryptManwaImage(raw) ?: raw
        if (bytes.size < 64) {
            ApiResult.Error("图片内容为空")
        } else {
            val decoded = runCatching { bytes.decodeToImageBitmap() }.getOrNull()
            val valid = decoded != null && runCatching {
                decoded.width > 0 && decoded.height > 0
            }.getOrDefault(false)
            if (valid) ApiResult.Success(decoded!!) else ApiResult.Error("图片解码失败")
        }
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: "漫蛙图片加载失败")
    }

    /** 下载漫蛙图片原始字节（供下载引擎落盘使用；含必要的 UA/Referer 与解密）。 */
    suspend fun downloadImageBytes(url: String): ByteArray {
        val host = currentHost() ?: selectedHost ?: lines.first().baseUrl
        val response = activeClient().get(url) {
            header("User-Agent", USER_AGENT)
            header("Referer", "$host/")
            header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
        }
        val raw = response.body<ByteArray>()
        return if (looksLikeImage(raw)) raw else decryptManwaImage(raw) ?: raw
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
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

    // ---------------- 登录 ----------------

    /** 拉取登录验证码图片(顺带建立登录会话 cookie),返回图片字节。 */
    suspend fun fetchCaptcha(): ByteArray? {
        val preferred = selectedHost ?: currentHost()
        val ordered = buildList {
            preferred?.let { add(it) }
            lines.forEach { if (it.baseUrl != preferred) add(it.baseUrl) }
        }
        val clients = if (useProxy) {
            listOf(proxyClient, directClient)
        } else {
            listOf(directClient, proxyClient)
        }
        for (host in ordered) {
            for (client in clients) {
                try {
                    val response = client.get("$host/captcha?rnd=${currentEpochSeconds()}") {
                        header("User-Agent", USER_AGENT)
                        header("Referer", "$host/login")
                        header("Accept", "image/avif,image/webp,image/png,image/svg+xml,image/*;q=0.8,*/*;q=0.5")
                    }
                    if (!response.status.isSuccess()) continue
                    val bytes: ByteArray = response.body()
                    if (bytes.size < 64) continue
                    val setCookies = response.headers.getAll(HttpHeaders.SetCookie).orEmpty()
                    val cookieHeader = setCookies.joinToString("; ") { it.substringBefore(";") }
                    if (cookieHeader.isNotBlank()) sessionCookie = cookieHeader
                    captchaHost = host
                    rememberHost(host)
                    return bytes
                } catch (_: Exception) {
                    // 换下一线路重试
                }
            }
        }
        return null
    }

    /** 漫蛙登录:用户名/邮箱 + 密码 + 验证码;成功返回会话 Cookie 串。 */
    suspend fun login(username: String, password: String, captcha: String): ApiResult<String> {
        // 优先复用验证码域名：会话 Cookie 是该域名下发的，换域名提交登录会丢失会话。
        val preferred = captchaHost ?: selectedHost ?: currentHost()
        val ordered = buildList {
            preferred?.let { add(it) }
            lines.forEach { if (it.baseUrl != preferred) add(it.baseUrl) }
        }
        val clients = if (useProxy) {
            listOf(proxyClient, directClient)
        } else {
            listOf(directClient, proxyClient)
        }
        var lastError: String? = null
        for (host in ordered) {
            for (client in clients) {
                try {
                    val response = client.submitFormWithBinaryData(
                        url = "$host/login",
                        formData = formData {
                            append("username", username)
                            append("password", password)
                            append("captcha", captcha)
                        },
                    ) {
                        header("User-Agent", USER_AGENT)
                        header("Referer", "$host/login")
                        header("X-Requested-With", "XMLHttpRequest")
                        header("Accept", "application/json, text/javascript, */*; q=0.01")
                        header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.7")
                        sessionCookie?.let { header("Cookie", it) }
                    }
                    val text = response.bodyAsText()
                    if (!response.status.isSuccess()) {
                        lastError = "服务器返回 ${response.status.value}"
                        continue
                    }
                    val jsonLike = text.trimStart().startsWith("{")
                    val msg = Regex("\"msg\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
                        ?: Regex("message[\"']?\\s*[:=]\\s*[\"']([^\"']+)[\"']").find(text)?.groupValues?.get(1)
                    val failed = jsonLike &&
                        !Regex("\"code\"\\s*:\\s*0").containsMatchIn(text) &&
                        !Regex("\"status\"\\s*:\\s*1").containsMatchIn(text) &&
                        !text.contains("success")
                    if (failed) {
                        lastError = msg ?: "用户名、密码或验证码有误"
                        continue
                    }
                    // 登录成功后，服务器会回写新的 Cookie（PHPSESSID + username + uid + passwd），
                    // 优先取登录响应的 Set-Cookie，缺失时退回验证码阶段的会话 Cookie。
                    val loginSetCookies = response.headers.getAll(HttpHeaders.SetCookie).orEmpty()
                    val loginCookie = loginSetCookies.joinToString("; ") { it.substringBefore(";") }
                    val cookie = loginCookie.ifBlank { sessionCookie.orEmpty() }
                    if (cookie.isBlank()) {
                        lastError = "登录响应缺少会话 Cookie"
                        continue
                    }
                    sessionCookie = cookie
                    // 登录响应带回新 Cookie 时，归属域名就是本次登录域名；
                    // 否则沿用验证码域名（会话 Cookie 实际来自那里）。
                    loginHost = if (loginCookie.isNotBlank()) host else (captchaHost ?: host)
                    rememberHost(host)
                    return ApiResult.Success(cookie)
                } catch (e: Exception) {
                    lastError = e.message
                }
            }
        }
        return ApiResult.Error(lastError ?: "漫蛙登录失败")
    }

    /** 拉取已登录漫蛙账号的个人信息（用户名/邮箱/用户ID），从 /ucenter 服务端渲染页解析。 */
    suspend fun fetchProfile(): ApiResult<ManwaUserProfile> {
        if (sessionCookie.isNullOrBlank()) return ApiResult.Error("未登录漫蛙")
        return try {
            val (html, _) = fetch("/ucenter", wantJson = false)
            val username = Regex("用户名\\s*[:：]\\s*([^<\\s]+)").find(html)?.groupValues?.get(1)?.trim().orEmpty()
            val email = Regex("([A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})").find(html)?.groupValues?.get(1).orEmpty()
            val uid = Regex("pub_user_id\\s*=\\s*'([0-9]+)'").find(html)?.groupValues?.get(1)
                ?.takeIf { it.isNotBlank() && it != "0" }.orEmpty()
            // 分类区分页模式：服务端注入 var category_page_mode=parseInt('X')，0=开启，1=关闭
            val pageMode = Regex("category_page_mode\\s*=\\s*parseInt\\('([0-9]+)'\\)")
                .find(html)?.groupValues?.get(1)
            val categoryPageModeOn = pageMode == "0"
            if (username.isBlank() && email.isBlank()) {
                ApiResult.Error("未取到账号信息，可能登录已失效")
            } else {
                ApiResult.Success(ManwaUserProfile(username, email, uid, categoryPageModeOn))
            }
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "拉取漫蛙账号信息失败")
        }
    }

    /** 拼出当前有效域名下的完整 URL，供 WebView 打开漫蛙站内页面（同步，供非挂起上下文调用）。 */
    fun resolveUrl(path: String): String {
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        // 站内页必须与登录 Cookie 同域名，否则漫蛙视为未登录并跳转首页。
        val host = loginHost ?: selectedHost ?: activeHost ?: lines.first().baseUrl
        return host + if (path.startsWith("/")) path else "/$path"
    }

    /** 切换「分类区分页模式」：mode="0" 开启，mode="1" 关闭。 */
    suspend fun changePageMode(mode: String): ApiResult<Unit> {
        if (sessionCookie.isNullOrBlank()) return ApiResult.Error("未登录漫蛙")
        val preferred = selectedHost ?: currentHost()
        val ordered = buildList {
            preferred?.let { add(it) }
            lines.forEach { if (it.baseUrl != preferred) add(it.baseUrl) }
        }
        val clients = if (useProxy) {
            listOf(proxyClient, directClient)
        } else {
            listOf(directClient, proxyClient)
        }
        var lastError: String? = null
        for (host in ordered) {
            for (client in clients) {
                try {
                    val response = client.submitForm(
                        url = "$host/users/change_page_mode",
                        formParameters = parametersOf("mode" to listOf(mode)),
                    ) {
                        header("User-Agent", USER_AGENT)
                        header("Referer", "$host/ucenter")
                        header("X-Requested-With", "XMLHttpRequest")
                        header("Accept", "application/json, text/javascript, */*; q=0.01")
                        sessionCookie?.let { header("Cookie", it) }
                    }
                    if (response.status.isSuccess()) {
                        rememberHost(host)
                        return ApiResult.Success(Unit)
                    }
                    lastError = "服务器返回 ${response.status.value}"
                } catch (e: Exception) {
                    lastError = e.message
                }
            }
        }
        return ApiResult.Error(lastError ?: "切换失败")
    }
}

data class ManwaUserProfile(
    val username: String = "",
    val email: String = "",
    val uid: String = "",
    val categoryPageModeOn: Boolean = true,
)

data class ManwaListPage(
    val comics: List<JmComic>,
    val hasMore: Boolean,
)
