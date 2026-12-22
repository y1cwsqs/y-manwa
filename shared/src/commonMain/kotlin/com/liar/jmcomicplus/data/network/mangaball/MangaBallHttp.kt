package com.liar.jmcomicplus.data.network.mangaball

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray

private const val DIRECTORY_LIMIT = 24L * 1024 * 1024
private const val JSON_LIMIT = 5L * 1024 * 1024
private const val IMAGE_LIMIT = 32L * 1024 * 1024
private const val USER_AGENT = "YComic/1.0 (MangaBall reader)"
private val imageTypes = setOf("image/jpeg", "image/png", "image/webp", "image/avif", "image/gif")

/** The caller must supply a proxy-only client with redirects disabled. No sessions or challenge handling. */
internal class MangaBallHttp(private val readyClient: suspend () -> HttpClient) {
    suspend fun json(url: Url): String = json(url, null, JSON_LIMIT)

    suspend fun chapterDirectory(titleId: String): String {
        require(isMangaBallRemoteId(titleId))
        return json(
            Url("$MANGABALL_BASE/api/v1/chapter/chapter-listing-by-title-id"),
            """{"title_id":"$titleId"}""".encodeToByteArray(),
            DIRECTORY_LIMIT,
        )
    }

    private suspend fun json(url: Url, body: ByteArray?, limit: Long): String {
        check(url.protocol == URLProtocol.HTTPS && url.host == "mangaball.net" && url.port == 443 &&
            url.user == null && url.password == null && url.encodedPath.startsWith("/api/v1/"))
        return request(url, body, image = false, limit = limit).decodeToString(throwOnInvalidSequence = true)
    }

    suspend fun image(rawUrl: String): ByteArray {
        val url = mangaBallImageUrl(rawUrl) ?: error("无效的 MangaBall 图片地址")
        return request(url, null, image = true, limit = IMAGE_LIMIT)
    }

    private suspend fun request(url: Url, body: ByteArray?, image: Boolean, limit: Long): ByteArray =
        readyClient().prepareRequest(url) {
            method = if (body == null) HttpMethod.Get else HttpMethod.Post
            header(HttpHeaders.UserAgent, USER_AGENT)
            if (image) {
                header(HttpHeaders.Accept, "image/avif,image/webp,image/*")
                header(HttpHeaders.Referrer, "$MANGABALL_BASE/")
            } else {
                header(HttpHeaders.Accept, "application/json")
                header("X-Requested-With", "XMLHttpRequest")
            }
            // The site expects the bare application/json content type (without a charset suffix).
            if (body != null) setBody(ByteArrayContent(body, ContentType.Application.Json))
        }.execute { response ->
            response.checkStatus()
            val mediaType = response.headers[HttpHeaders.ContentType].orEmpty().substringBefore(';').trim().lowercase()
            check(if (image) mediaType in imageTypes else mediaType == "application/json") {
                if (image) "MangaBall 未返回受支持的公开图片" else "MangaBall 未返回公开 JSON 数据"
            }
            response.readBounded(limit)
        }
}

private fun HttpResponse.checkStatus() {
    val code = status.value
    check(!headers["cf-mitigated"].equals("challenge", ignoreCase = true)) { "MangaBall 要求浏览器验证，应用未继续" }
    if (status.isSuccess()) return
    val reason = when (code) {
        in 300..399 -> "MangaBall 返回重定向，应用未跟随"
        401, 403, 451 -> "MangaBall 拒绝公开访问，应用未继续"
        404 -> "未找到此 MangaBall 资源"
        429 -> "MangaBall 访问过于频繁，请稍后再试"
        else -> "MangaBall 请求失败"
    }
    error("$reason（HTTP $code）")
}

private suspend fun HttpResponse.readBounded(limit: Long): ByteArray {
    val size = headers[HttpHeaders.ContentLength]?.toLongOrNull()
    check(size == null || size in 1..limit) { "MangaBall 返回内容为空或超过大小限制" }
    val bytes = bodyAsChannel().readRemaining(limit + 1).readByteArray()
    check(bytes.isNotEmpty() && bytes.size.toLong() <= limit) { "MangaBall 返回内容为空或超过大小限制" }
    return bytes
}
