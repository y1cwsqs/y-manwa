package com.liar.jmcomicplus.data.network.nhentai

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.httpClient
import com.liar.jmcomicplus.data.network.httpClientProxyOnly
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage
import com.liar.jmcomicplus.proxy.ProxyController
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import kotlinx.serialization.SerializationException

/** Anonymous reads against nhentai's public v2 endpoints; no credentials or cookies. */
internal object NhentaiApi : ComicSourceApi {
    override val title = "nhentai"

    private const val SITE = "https://nhentai.net"
    private const val API = "$SITE/api/v2"
    private const val MAX_IMAGE_BYTES = 32L * 1024 * 1024
    private const val MAX_JSON_BYTES = 8L * 1024 * 1024
    private val imageTypes = setOf("image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif", "image/avif")
    private val languages = setOf("", "chinese", "english", "japanese")
    private val numberQuery = Regex("#-?[0-9]+")

    private val standardClient by lazy { httpClient { configureClient() } }
    private val proxyOnlyClient by lazy { httpClientProxyOnly { configureClient() } }

    private fun HttpClientConfig<*>.configureClient() {
        // Apply the same host and redirect policy to normal and proxy-only requests.
        followRedirects = false
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 25_000
            connectTimeoutMillis = 12_000
            socketTimeoutMillis = 20_000
        }
    }

    override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> = result {
        validatePage(page)
        if (tag !in languages) throw NhentaiFailure("不支持的语言筛选")
        if (sort != "recent" && sort != "popular") throw NhentaiFailure("不支持的排序")
        when {
            tag.isNotEmpty() -> searchPage("language:$tag", page, if (sort == "popular") "popular" else "date")
            sort == "popular" && page > 1 -> emptyPage()
            sort == "popular" -> parseNhentaiList(getJson("/galleries/popular"), page, popular = true)
            else -> parseNhentaiList(getJson("/galleries", "page" to page, "per_page" to 25), page)
        }
    }

    override suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage> = result {
        validatePage(page)
        val query = keyword.trim()
        when {
            query.isEmpty() -> emptyPage()
            numberQuery.matches(query) -> {
                val galleryId = query.drop(1).toIntOrNull()?.takeIf { nhentaiComicId(it.toLong()) != null }
                    ?: throw NhentaiFailure("漫画编号必须在 1 到 99,999,999 之间")
                if (page > 1) return@result emptyPage()
                val comic = try {
                    parseNhentaiGallery(getJson("/galleries/$galleryId"), galleryId)
                } catch (e: NhentaiHttpFailure) {
                    if (e.status == 404) return@result emptyPage()
                    throw e
                }
                ManwaListPage(listOf(comic), hasMore = false)
            }
            // Preserve the site's query syntax, e.g. tag:"two words" or language:english.
            else -> searchPage(query, page, "date")
        }
    }

    override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> = result {
        val galleryId = nhentaiGalleryId(comicId.toLong()) ?: throw NhentaiFailure("无效的漫画编号")
        parseNhentaiGallery(getJson("/galleries/$galleryId"), galleryId)
    }

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> = result {
        val galleryId = nhentaiGalleryId(chapterId) ?: throw NhentaiFailure("无效的章节编号")
        parseNhentaiPages(getJson("/galleries/$galleryId"), galleryId)
    }

    override suspend fun loadImage(url: String): ApiResult<ImageBitmap> = result {
        val bytes = fetchImageBytes(url)
        try {
            bytes.decodeToImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            throw NhentaiFailure("图片格式不受支持或内容已损坏")
        }
    }

    /** The download queue uses the same image allowlist, response checks and redirect policy as the reader. */
    suspend fun loadImageBytes(url: String): ApiResult<ByteArray> = result { fetchImageBytes(url) }

    private suspend fun fetchImageBytes(url: String): ByteArray {
        val safeUrl = nhentaiImageUrl(url) ?: throw NhentaiFailure("无效或不受信任的图片地址")
        return routedClient().prepareGet(safeUrl) {
            header(HttpHeaders.Accept, "image/*")
            header(HttpHeaders.Referrer, "$SITE/")
        }.execute { response ->
            response.checkStatus("图片")
            if (response.mediaType() !in imageTypes) throw NhentaiFailure("官网没有返回受支持的图片")
            val declaredLength = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            if (declaredLength != null && declaredLength > MAX_IMAGE_BYTES) throw NhentaiFailure("图片超过大小限制")
            val bytes = response.bodyAsChannel().readRemaining(MAX_IMAGE_BYTES + 1).readByteArray()
            if (bytes.size.toLong() > MAX_IMAGE_BYTES) throw NhentaiFailure("图片超过大小限制")
            if (bytes.isEmpty()) throw NhentaiFailure("图片内容为空")
            bytes
        }
    }

    private suspend fun searchPage(query: String, page: Int, sort: String): ManwaListPage =
        parseNhentaiList(getJson("/search", "query" to query, "sort" to sort, "page" to page), page)

    private suspend fun getJson(path: String, vararg parameters: Pair<String, Any>): String {
        return routedClient().prepareGet("$API$path") {
            header(HttpHeaders.Accept, "application/json")
            for ((key, value) in parameters) parameter(key, value)
        }.execute { response ->
            response.checkStatus("公开接口")
            val type = response.mediaType()
            if (type != "application/json" && !type.endsWith("+json")) {
                throw NhentaiFailure("官网未返回公开 JSON，请确认官网可正常访问或接口是否改版")
            }
            val bytes = response.bodyAsChannel().readRemaining(MAX_JSON_BYTES + 1).readByteArray()
            if (bytes.size.toLong() > MAX_JSON_BYTES) throw NhentaiFailure("官网返回的数据超过大小限制")
            bytes.decodeToString()
        }
    }

    private fun HttpResponse.mediaType(): String =
        headers[HttpHeaders.ContentType].orEmpty().substringBefore(';').trim().lowercase()

    private fun HttpResponse.checkStatus(resource: String) {
        val status = status.value
        if (headers["cf-mitigated"].equals("challenge", ignoreCase = true)) {
            throw NhentaiFailure("官网要求浏览器验证（HTTP $status），应用不会绕过验证")
        }
        if (this.status.isSuccess()) return
        val reason = when (status) {
            in 300..399 -> "官网返回重定向，应用未跟随"
            401, 403, 451 -> "官网拒绝公开访问，请确认官网可正常打开"
            404 -> "未找到该$resource"
            429 -> "请求过于频繁，请稍后再试"
            else -> "${resource}请求失败，请稍后再试"
        }
        throw NhentaiHttpFailure(status, "$reason（HTTP $status）")
    }

    private suspend fun routedClient(): io.ktor.client.HttpClient {
        val state = ProxyController.state.value
        if (!state.supported || !state.enabled) return standardClient
        if (state.running && !state.measuring) return proxyOnlyClient
        val ready = withTimeoutOrNull(12_000) {
            ProxyController.state.first { !it.enabled || (it.running && !it.measuring) || (!it.busy && it.error.isNotBlank()) }
        }
        if (ready == null || !ready.enabled || !ready.running || ready.measuring) {
            throw NhentaiFailure("内置代理未就绪，请检查代理设置后重试")
        }
        return proxyOnlyClient
    }

    private fun validatePage(page: Int) {
        if (page < 1) throw NhentaiFailure("无效的列表页码")
    }

    private fun emptyPage() = ManwaListPage(emptyList(), hasMore = false)

    private suspend fun <T> result(block: suspend () -> T): ApiResult<T> = try {
        ApiResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: NhentaiFailure) {
        ApiResult.Error("$title：${e.message}")
    } catch (e: NhentaiPayloadException) {
        ApiResult.Error("$title：${e.message}")
    } catch (_: SerializationException) {
        ApiResult.Error("$title：官网返回的数据格式不符，请确认公开接口是否改版")
    } catch (_: HttpRequestTimeoutException) {
        ApiResult.Error("$title：连接超时，请检查网络或代理设置")
    } catch (_: Exception) {
        ApiResult.Error("$title：连接失败，请检查网络、代理设置和官网是否可访问")
    }

    private open class NhentaiFailure(message: String) : IllegalStateException(message)
    private class NhentaiHttpFailure(val status: Int, message: String) : NhentaiFailure(message)
}
