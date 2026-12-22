package com.liar.jmcomicplus.ui.reader

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.download.DownloadedLibrary
import com.liar.jmcomicplus.data.download.LocalChapterSource
import com.liar.jmcomicplus.data.download.PageDecodeOptions
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.ReadMode
import com.liar.jmcomicplus.data.model.ReaderTheme
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ChapterImages
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface ChapterPageSource {

    val pageCount: Int

    data class Network(
        val images: ChapterImages,
        val decode: PageDecodeOptions? = null,
    ) : ChapterPageSource {
        override val pageCount: Int = images.urls.size
    }

    data class LocalArchive(
        val archive: LocalChapterSource,
        val chapterId: Long,
        val decode: PageDecodeOptions,
        val sourceNames: List<String>,
    ) : ChapterPageSource {
        val pageNames: List<String> get() = archive.pageNames
        override val pageCount: Int get() = pageNames.size
    }
}

sealed interface ChapterSourceState {
    data class Ready(val source: ChapterPageSource) : ChapterSourceState
    data object Loading : ChapterSourceState
    data class Failed(val message: String) : ChapterSourceState
}

data class ReaderUiState(
    val chapters: List<ComicChapter> = emptyList(),
    val currentIndex: Int = -1,
    val sources: Map<Long, ChapterSourceState> = emptyMap(),
    val resumePageIndex: Int? = null,

    val readMode: ReadMode = ReadMode.Webtoon,
    val chapterCatalogDescending: Boolean = false,
    val showPageNumber: Boolean = false,
    val readerTheme: ReaderTheme = ReaderTheme.Auto,
    val doubleTapZoom: Boolean = true,
    val keepScreenOn: Boolean = false,
    val readerFullscreen: Boolean = false,
    val volumeKeyPaging: Boolean = false,
    val quickChapterSwitch: Boolean = true,
    val tapToTurnPage: Boolean = true,
) {

    val currentChapter: ComicChapter?
        get() = chapters.getOrNull(currentIndex)

    val chapterTitle: String
        get() = currentChapter?.title ?: ""

    val currentSource: ChapterSourceState?
        get() = currentChapter?.let { sources[it.id] }

    val currentPageCount: Int
        get() = (currentSource as? ChapterSourceState.Ready)?.source?.pageCount ?: 0

    // A catalog refresh may finish after the requested chapter has already opened.
    internal fun withCatalog(catalog: List<ComicChapter>): ReaderUiState {
        val index = catalog.indexOfFirst { it.id == currentChapter?.id }
        return if (index < 0) this else copy(chapters = catalog, currentIndex = index)
    }
}

class ReaderViewModel(
    private val comicId: Long,
    private val entryChapterId: Long,
    private val repository: ComicRepository,
    private val downloadedLibrary: DownloadedLibrary = com.liar.jmcomicplus.di.AppContainer.downloadedLibrary,
    private val downloadedEntry: Boolean = false,
) : ViewModel() {

    private val validEntry = comicId != 0L && entryChapterId != 0L
    // A slow, incomplete or unavailable detail request must not block a known chapter ID.
    private val _uiState = MutableStateFlow(ReaderUiState(
        chapters = listOf(ComicChapter(entryChapterId, "")),
        currentIndex = 0,
    ))

    private val pageCache = LinkedHashMap<Pair<Long, Int>, ImageBitmap>()
    private val pageCacheMutex = Mutex()
    private val downloadedCache = HashMap<Long, Boolean>()

    private var resumeConsumed = false

    val uiState: StateFlow<ReaderUiState> = combine(
        repository.settings,
        _uiState,
    ) { settings, state ->
        state.copy(
            readMode = settings.readMode,
            chapterCatalogDescending = settings.chapterCatalogDescending,
            showPageNumber = settings.showPageNumber,
            readerTheme = settings.readerTheme,
            doubleTapZoom = settings.doubleTapZoom,
            keepScreenOn = settings.keepScreenOn,
            readerFullscreen = settings.readerFullscreen,
            volumeKeyPaging = settings.volumeKeyPaging,
            quickChapterSwitch = settings.quickChapterSwitch,
            tapToTurnPage = settings.tapToTurnPage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = _uiState.value,
    )

    init {
        if (validEntry) {
            repository.recordComicRead(comicId.toInt())
            loadChapters()
        }
        loadChapter(entryChapterId)
    }

    fun retryCurrent() {
        _uiState.value.currentChapter?.id?.let(::loadChapter)
    }

    fun switchChapter(targetId: Long) {
        val state = _uiState.value
        if (state.currentChapter?.id == targetId) return
        val targetIndex = state.chapters.indexOfFirst { it.id == targetId }
        if (targetIndex < 0) return
        resumeConsumed = true
        _uiState.update { it.copy(currentIndex = targetIndex, resumePageIndex = null) }
        loadChapter(targetId)
        ensureAdjacent(-1)
        ensureAdjacent(1)
    }

    fun ensureAdjacent(offset: Int) {
        val state = _uiState.value
        val target = state.chapters.getOrNull(state.currentIndex + offset) ?: return
        if (state.sources[target.id] != null) return
        loadChapter(target.id)
    }

    fun previousChapter(): ComicChapter? {
        val state = _uiState.value
        return state.chapters.getOrNull(state.currentIndex - 1)?.also { switchChapter(it.id) }
    }

    fun nextChapter(): ComicChapter? {
        val state = _uiState.value
        return state.chapters.getOrNull(state.currentIndex + 1)?.also { switchChapter(it.id) }
    }

    fun isChapterDownloaded(chapterId: Long): Boolean {
        downloadedCache[chapterId]?.let { return it }
        val downloaded = downloadedLibrary.localChapter(comicId.toInt(), chapterId) != null
        downloadedCache[chapterId] = downloaded
        return downloaded
    }

    suspend fun decodePage(chapterId: Long, index: Int): ApiResult<ImageBitmap> {
        val state = _uiState.value
        val source = (state.sources[chapterId] as? ChapterSourceState.Ready)?.source
            ?: return ApiResult.Error("章节未加载")
        if (index !in 0 until source.pageCount) return ApiResult.Error("页面不存在")
        val key = chapterId to index
        pageCacheMutex.withLock { pageCache[key] }?.let { return ApiResult.Success(it) }

        val result = when (source) {
            is ChapterPageSource.LocalArchive -> {
                val bytes = withContext(Dispatchers.Default) { runCatching { source.archive.readPage(index) }.getOrNull() }
                    ?: return ApiResult.Error("本地章节读取失败，请重新下载这话")
                repository.decodeChapterBytes(
                    bytes, source.decode.photoId, source.decode.scrambleId,
                    source.sourceNames[index], source.decode.needsUnscramble,
                )
            }
            is ChapterPageSource.Network -> {
                val url = source.images.urls.getOrNull(index)
                    ?: return ApiResult.Error("页面不存在")
                if (chapterId < 0) ComicSources.forChapterId(chapterId).loadImage(url)
                else {
                    val decode = source.decode ?: return ApiResult.Error("缺少章节图片信息")
                    repository.decodeChapterImage(url, decode.photoId, decode.scrambleId, decode.needsUnscramble)
                }
            }
        }
        currentCoroutineContext().ensureActive()
        return when (result) {
            is ApiResult.Success -> {
                pageCacheMutex.withLock { cachePage(key, result.data) }
                result
            }
            is ApiResult.Error -> result
        }
    }

    fun reportReadingProgress(chapterId: Long, pageIndex: Int) {
        repository.saveReadingProgress(comicId.toInt(), chapterId, pageIndex)
    }

    private fun loadChapters() {
        viewModelScope.launch {
            val onlineComic = if (downloadedEntry) null else try {
                val id = comicId.toInt()
                val result = if (id < 0) ComicSources.forComicId(id).loadDetail(id) else repository.loadComicDetail(id)
                (result as? ApiResult.Success)?.data?.takeIf { it.id == id }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null // The chapter can still be read without the supplementary directory.
            }
            currentCoroutineContext().ensureActive()
            val comic = onlineComic ?: loadDownloadedCatalog() ?: return@launch
            repository.recordLocalWatchHistory(comic)
            val chapters = comic.chapters.filter { it.id != 0L }.distinctBy(ComicChapter::id)
            _uiState.update { it.withCatalog(chapters) }
            if (onlineComic == null || comicId >= 0) {
                ensureAdjacent(-1)
                ensureAdjacent(1)
            }
        }
    }

    private suspend fun loadDownloadedCatalog(): JmComic? = withContext(Dispatchers.Default) {
        val id = comicId.toInt()
        val downloadedComic = downloadedLibrary.scan()
            .firstOrNull { it.comicId == id && it.chapters.any { chapter -> chapter.chapterId == entryChapterId } }
            ?: return@withContext null
        val savedTitles = downloadedLibrary.chapterIndex(id)
        val downloadedIds = downloadedComic.chapters.mapTo(linkedSetOf()) { it.chapterId }
        val chapters = buildList {
            savedTitles.forEach { (chapterId, title) ->
                if (downloadedIds.remove(chapterId)) add(ComicChapter(chapterId, title, sort = size + 1))
            }
            downloadedIds.forEach { add(ComicChapter(it, "章节 ${size + 1}", sort = size + 1)) }
        }
        JmComic(id = id, name = downloadedComic.name, chapters = chapters)
    }

    private fun loadChapter(targetId: Long) {
        val existing = _uiState.value.sources[targetId]
        if (existing is ChapterSourceState.Ready || existing is ChapterSourceState.Loading) return
        _uiState.update { state ->
            state.copy(sources = state.sources + (targetId to ChapterSourceState.Loading))
        }
        viewModelScope.launch {
            val result = try {
                loadPageSource(targetId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ApiResult.Error("章节图片加载失败，请重试")
            }
            currentCoroutineContext().ensureActive()
            val source = when (result) {
                is ApiResult.Success -> if (result.data.pageCount > 0) {
                    ChapterSourceState.Ready(result.data)
                } else {
                    ChapterSourceState.Failed("此章节没有可阅读的图片")
                }
                is ApiResult.Error -> ChapterSourceState.Failed(result.message.ifBlank { "章节图片加载失败，请重试" })
            }
            var resumePageIndex = _uiState.value.resumePageIndex
            if (source is ChapterSourceState.Ready && targetId == entryChapterId &&
                _uiState.value.currentChapter?.id == targetId && !resumeConsumed
            ) {
                resumeConsumed = true
                if (repository.settings.value.autoResumeReading) {
                    resumePageIndex = repository.loadChapterProgress(comicId.toInt(), targetId)
                        ?.takeIf { it in 0 until source.source.pageCount }
                }
            }
            _uiState.update { state ->
                state.copy(
                    sources = state.sources + (targetId to source),
                    resumePageIndex = resumePageIndex,
                )
            }
        }
    }

    private suspend fun loadPageSource(targetId: Long): ApiResult<ChapterPageSource> {
        if (!validEntry || targetId == 0L) return ApiResult.Error("无效的章节，请重新打开作品详情")
        val localSource = withContext(Dispatchers.Default) {
            downloadedLibrary.localChapter(comicId.toInt(), targetId)?.let { archive ->
                val info = archive.pageInfo?.takeIf { it.chapterId == targetId }
                ChapterPageSource.LocalArchive(
                    archive = archive,
                    chapterId = targetId,
                    decode = info?.decode ?: PageDecodeOptions.legacy(targetId),
                    sourceNames = info?.sourceNames ?: archive.pageNames,
                )
            }
        }
        if (localSource != null) return ApiResult.Success(localSource)
        if (downloadedEntry) return ApiResult.Error("本地章节不存在或无法读取，请重新下载这话")
        val source = ComicSources.forChapterId(targetId)
        if (source !== ComicSources.forComicId(comicId.toInt())) {
            return ApiResult.Error("章节与作品来源不一致，请重新打开作品详情")
        }
        return if (targetId < 0) {
            when (val result = source.loadChapterImages(targetId)) {
                is ApiResult.Success -> ApiResult.Success(
                    ChapterPageSource.Network(ChapterImages(urls = result.data, scrambleId = Int.MAX_VALUE, speed = "manwa")),
                )
                is ApiResult.Error -> result
            }
        } else {
            when (val result = repository.loadChapterImages(targetId)) {
                is ApiResult.Success -> ApiResult.Success(
                    ChapterPageSource.Network(result.data, PageDecodeOptions.online(targetId, result.data)),
                )
                is ApiResult.Error -> result
            }
        }
    }

    private fun cachePage(key: Pair<Long, Int>, bitmap: ImageBitmap) {
        pageCache.remove(key)
        pageCache[key] = bitmap
        while (pageCache.size > MAX_CACHED_PAGES) {
            pageCache.remove(pageCache.keys.first())
        }
    }

    fun setReadMode(mode: ReadMode) {
        repository.updateSettings { it.copy(readMode = mode) }
    }

    fun setChapterCatalogDescending(descending: Boolean) {
        repository.updateSettings { it.copy(chapterCatalogDescending = descending) }
    }

    fun setShowPageNumber(enabled: Boolean) {
        repository.updateSettings { it.copy(showPageNumber = enabled) }
    }

    fun setReaderTheme(theme: ReaderTheme) {
        repository.updateSettings { it.copy(readerTheme = theme) }
    }

    fun setDoubleTapZoom(enabled: Boolean) {
        repository.updateSettings { it.copy(doubleTapZoom = enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        repository.updateSettings { it.copy(keepScreenOn = enabled) }
    }

    fun setReaderFullscreen(enabled: Boolean) {
        repository.updateSettings { it.copy(readerFullscreen = enabled) }
    }

    fun setVolumeKeyPaging(enabled: Boolean) {
        repository.updateSettings { it.copy(volumeKeyPaging = enabled) }
    }

    fun setQuickChapterSwitch(enabled: Boolean) {
        repository.updateSettings { it.copy(quickChapterSwitch = enabled) }
    }

    fun setTapToTurnPage(enabled: Boolean) {
        repository.updateSettings { it.copy(tapToTurnPage = enabled) }
    }

    private companion object {
        const val MAX_CACHED_PAGES = 60
    }
}
