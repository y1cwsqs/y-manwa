package com.liar.jmcomicplus.data.network.mangaball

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
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Native access to MangaBall's public JSON and media; does not load the website or use accounts. */
object MangaBallApi : ComicSourceApi {
    override val title = "MangaBall"

    private val client by lazy {
        httpClientProxyOnly {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = 25_000
                connectTimeoutMillis = 12_000
                socketTimeoutMillis = 20_000
            }
        }
    }
    private val http = MangaBallHttp { readyClient() }
    private val refs by lazy { MangaBallRefIndex(AppContainer.databaseDriver) }
    private val indexWrites = Mutex()

    override suspend fun homeList(page: Int, tag: String, sort: String): ApiResult<ManwaListPage> = result {
        loadList(mangaBallListUrl(page, tag, sort), page)
    }

    override suspend fun searchComics(keyword: String, page: Int): ApiResult<ManwaListPage> = result {
        val query = keyword.trim()
        if (query.isEmpty()) ManwaListPage(emptyList(), hasMore = false)
        else loadList(mangaBallListUrl(page, keyword = query), page)
    }

    override suspend fun loadDetail(comicId: Int): ApiResult<JmComic> = result {
        val id = withContext(Dispatchers.IO) { refs.comicFor(comicId) }
            ?: error("MangaBall 作品尚未建立本地索引，请从列表或搜索重新进入")
        val detailBody = http.json(mangaBallDetailUrl(id))
        val detail = withContext(Dispatchers.Default) { parseMangaBallDetail(detailBody, id) }
        val chapterBody = http.chapterDirectory(id)
        val chapters = withContext(Dispatchers.Default) {
            parseMangaBallChapters(chapterBody, id) { ensureActive() }
        }
        val ids = writeIndex { checkActive -> chapterIdsFor(chapters.map(MangaBallChapter::ref), checkActive) }
        JmComic(
            id = comicId,
            name = detail.card.title,
            authorList = detail.authors,
            description = detail.description,
            tagList = detail.tags,
            coverUrl = detail.card.coverUrl,
            chapters = chapters.mapIndexed { index, chapter -> ComicChapter(id = ids[index], title = chapter.label, sort = index + 1) },
        )
    }

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<List<String>> = result {
        val ref = withContext(Dispatchers.IO) { refs.chapterFor(chapterId) }
            ?: error("MangaBall 章节尚未建立本地索引，请重新打开作品详情")
        val body = http.json(mangaBallChapterUrl(ref.remoteId))
        withContext(Dispatchers.Default) { parseMangaBallPages(body, ref) { ensureActive() } }
    }

    override suspend fun loadImage(url: String): ApiResult<ImageBitmap> = result { imageBytes(url).decodeToImageBitmap() }

    internal suspend fun imageBytes(url: String): ByteArray = http.image(url)

    private suspend fun loadList(url: Url, page: Int): ManwaListPage {
        val body = http.json(url)
        val listing = withContext(Dispatchers.Default) { parseMangaBallListing(body, page) }
        val ids = writeIndex { checkActive -> comicIdsFor(listing.cards.map(MangaBallCard::remoteId), checkActive) }
        return ManwaListPage(
            listing.cards.zip(ids) { card, id -> JmComic(id = id, name = card.title, coverUrl = card.coverUrl) },
            listing.hasMore,
        )
    }

    private suspend fun readyClient(): HttpClient {
        val state = ProxyController.state.value
        check(state.supported) { "当前平台不支持 MangaBall 所需的内置代理" }
        check(state.enabled) { "MangaBall 需要内置代理，请先启用代理" }
        if (!state.running || state.measuring) {
            val ready = withTimeoutOrNull(12_000) {
                ProxyController.state.first {
                    !it.enabled || (it.running && !it.measuring) || (!it.busy && it.error.isNotBlank())
                }
            }
            check(ready != null && ready.enabled && ready.running && !ready.measuring) {
                "MangaBall 内置代理未运行或未就绪，请检查代理设置后重试"
            }
        }
        return client
    }

    private suspend fun <T> writeIndex(block: MangaBallRefIndex.(() -> Unit) -> T): T = withContext(Dispatchers.IO) {
        val context = currentCoroutineContext()
        indexWrites.withLock {
            context.ensureActive()
            refs.block { context.ensureActive() }
        }
    }

    private suspend fun <T> result(block: suspend () -> T): ApiResult<T> = try {
        ApiResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: IllegalStateException) {
        ApiResult.Error(e.message ?: "MangaBall 请求失败")
    } catch (e: IllegalArgumentException) {
        ApiResult.Error(e.message?.takeIf { it.startsWith("MangaBall") || it.startsWith("无效的 MangaBall") }
            ?: "MangaBall 返回了无法读取的数据")
    } catch (_: Exception) {
        ApiResult.Error("MangaBall 连接失败，请检查内置代理后重试")
    }
}
