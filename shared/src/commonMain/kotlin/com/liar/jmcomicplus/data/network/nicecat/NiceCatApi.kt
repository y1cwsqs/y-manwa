package com.liar.jmcomicplus.data.network.nicecat

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.decodeToImageBitmap
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.RelatedComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.httpClientProxyOnly
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage
import com.liar.jmcomicplus.proxy.ProxyController
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray

/** Anonymous public NiceCat pages only; no account or reader credentials are used. */
internal object NiceCatApi : ComicSourceApi {
    override val title = "NiceCat"

    private const val MAX_HTML_BYTES = 2L * 1024 * 1024
    private const val MAX_POSTER_BYTES = 12L * 1024 * 1024
    private const val BINARY_POSTER_TYPE = "application/octet-stream"
    private val posterTypes = setOf("image/webp", "image/jpeg", "image/jpg", "image/png", "image/avif", "image/gif")

    private val client by lazy {
        httpClientProxyOnly {
            followRedirects = false
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 8_000
                requestTimeoutMillis = 20_000
                socketTimeoutMillis = 15_000
            }
        }
    }

    override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> = result {
        require(page >= 1) { "无效的 NiceCat 页码" }
        // The public HTML has no URL for subsequent batches. Do not repeat the first page.
        if (page != 1) return@result emptyPage()
        val path = niceCatCatalogPath(page, tag) ?: error("NiceCat 不支持此目录")
        val html = fetchHtml(path)
        val cards = parseNiceCatCatalog(html).orEmpty()
        check(cards.isNotEmpty()) { "未能解析 NiceCat 的公开目录，网站结构可能已变更" }
        ManwaListPage(cards.map { it.asComic() }, hasMore = false)
    }

    override suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage> = result {
        require(page >= 1) { "无效的 NiceCat 页码" }
        val query = keyword.trim()
        if (query.isEmpty() || page != 1) return@result emptyPage()
        require(query != "." && query != ".." && query.length <= 200 && query.none(Char::isISOControl)) {
            "NiceCat 搜索关键词无效或过长"
        }
        val html = fetchHtml("/search/all/content/${query.encodeURLPathPart()}")
        val cards = parseNiceCatSearch(html, query) ?: error("未能解析 NiceCat 的公开搜索结果，网站结构可能已变更")
        ManwaListPage(cards.map { it.asComic() }, hasMore = false)
    }

    override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> = result {
        require(isNiceCatId(comicId.toLong())) { "无效的 NiceCat 漫画编号" }
        val webId = NiceCatIdStore.webIdFor(comicId)
            ?: error("未找到此 NiceCat 漫画的本地索引，请从目录或搜索重新打开")
        val path = niceCatDetailPath(webId) ?: error("无效的 NiceCat 漫画编号")
        val detail = parseNiceCatDetail(fetchHtml(path), webId)
            ?: error("未能解析 NiceCat 的公开详情，漫画可能已下架或网站结构已变更")
        JmComic(
            id = comicId,
            name = detail.card.name,
            authorList = detail.artists,
            description = detail.alternateName.takeIf { it.isNotBlank() }?.let { "别名：$it" }.orEmpty(),
            tagList = detail.tags,
            roleList = detail.characters,
            workList = detail.works,
            uploader = detail.uploader,
            coverUrl = detail.card.poster,
            relatedComics = detail.related.map {
                RelatedComic(id = NiceCatIdStore.comicIdFor(it.webId), name = it.name, coverUrl = it.poster)
            },
            chapters = emptyList(),
        )
    }

    fun detailUrl(comicId: Int): String? = officialUrl(comicId, ::niceCatDetailPath)

    fun readerUrl(comicId: Int): String? = officialUrl(comicId, ::niceCatReaderPath)

    private fun officialUrl(comicId: Int, path: (String) -> String?): String? {
        if (!isNiceCatId(comicId.toLong())) return null
        val webId = try {
            NiceCatIdStore.webIdFor(comicId)
        } catch (_: Exception) {
            null
        }
        return webId?.let(path)?.let { "$NICECAT_ORIGIN$it" }
    }

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> =
        ApiResult.Error("NiceCat 的公开网页未提供可直接读取的正文，请使用详情页的官网阅读入口")

    override suspend fun loadImage(url: String): ApiResult<ImageBitmap> = result {
        imageBytes(url).decodeToImageBitmap()
    }

    /** The only supported media are the public posters found in catalog and detail HTML. */
    internal suspend fun imageBytes(url: String): ByteArray {
        val safeUrl = niceCatPosterUrl(url) ?: error("无效的 NiceCat 封面地址")
        awaitProxy()
        return client.prepareGet(safeUrl) {
            header(HttpHeaders.Accept, "image/*")
            header(HttpHeaders.Referrer, "$NICECAT_ORIGIN/")
        }.execute { response ->
            response.checkStatus()
            val type = response.mediaType()
            check(type in posterTypes || type == BINARY_POSTER_TYPE) { "NiceCat 未返回受支持的封面格式" }
            val bytes = response.readBounded(MAX_POSTER_BYTES)
            // The poster CDN serves extensionless WebP files as application/octet-stream.
            check(type != BINARY_POSTER_TYPE || niceCatHasWebpHeader(bytes)) { "NiceCat 未返回受支持的封面格式" }
            bytes
        }
    }

    private suspend fun fetchHtml(path: String): String {
        awaitProxy()
        return client.prepareGet("$NICECAT_ORIGIN$path") {
            header(HttpHeaders.Accept, "text/html,application/xhtml+xml")
        }.execute { response ->
            response.checkStatus()
            check(response.mediaType() in setOf("text/html", "application/xhtml+xml")) { "NiceCat 未返回公开网页" }
            response.readBounded(MAX_HTML_BYTES).decodeToString()
        }
    }

    private fun HttpResponse.mediaType(): String =
        headers[HttpHeaders.ContentType].orEmpty().substringBefore(';').trim().lowercase()

    private fun HttpResponse.checkStatus() {
        if (headers["cf-mitigated"].equals("challenge", ignoreCase = true)) {
            error("NiceCat 要求浏览器验证，请在官网操作")
        }
        if (status.isSuccess()) return
        val reason = when (status.value) {
            in 300..399 -> "NiceCat 返回重定向，应用未跟随"
            401, 403, 451 -> "NiceCat 拒绝公开访问，请确认官网可正常打开"
            404 -> "未找到此 NiceCat 页面"
            429 -> "NiceCat 请求过于频繁，请稍后再试"
            else -> "NiceCat 请求失败，请稍后再试"
        }
        error("$reason（HTTP ${status.value}）")
    }

    private suspend fun HttpResponse.readBounded(limit: Long): ByteArray {
        val length = headers[HttpHeaders.ContentLength]?.toLongOrNull()
        check(length == null || length <= limit) { "NiceCat 返回的内容超过大小限制" }
        val bytes = bodyAsChannel().readRemaining(limit + 1).readByteArray()
        check(bytes.isNotEmpty()) { "NiceCat 返回的内容为空" }
        check(bytes.size.toLong() <= limit) { "NiceCat 返回的内容超过大小限制" }
        return bytes
    }

    private suspend fun awaitProxy() {
        val state = ProxyController.state.value
        check(state.supported) { "此平台暂不支持 NiceCat 所需的内置代理" }
        check(state.enabled) { "NiceCat 需使用内置代理，请先开启代理" }
        if (state.running && !state.measuring) return
        val ready = withTimeoutOrNull(12_000) {
            ProxyController.state.first { !it.enabled || (it.running && !it.measuring) || (!it.busy && it.error.isNotBlank()) }
        }
        check(ready?.enabled == true && ready.running && !ready.measuring) { "内置代理未就绪，请检查代理设置后重试" }
    }

    private suspend fun <T> result(block: suspend () -> T): ApiResult<T> = try {
        ApiResult.Success(withContext(Dispatchers.IO) { block() })
    } catch (e: CancellationException) {
        throw e
    } catch (e: IllegalStateException) {
        ApiResult.Error(e.message ?: "NiceCat 加载失败")
    } catch (e: IllegalArgumentException) {
        ApiResult.Error(e.message ?: "NiceCat 请求参数无效")
    } catch (_: Exception) {
        ApiResult.Error("NiceCat 加载失败，请检查网络及代理设置后重试")
    }

    private fun NiceCatCard.asComic(): JmComic = JmComic(id = NiceCatIdStore.comicIdFor(webId), name = name, coverUrl = poster)
    private fun emptyPage() = ManwaListPage(emptyList(), hasMore = false)
}
