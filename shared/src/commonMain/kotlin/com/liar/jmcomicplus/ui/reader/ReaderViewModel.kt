package com.liar.jmcomicplus.ui.reader

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.download.DownloadedLibrary
import com.liar.jmcomicplus.data.download.LocalChapterSource
import com.liar.jmcomicplus.data.download.PageDecodeOptions
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.ReadMode
import com.liar.jmcomicplus.data.model.ReaderTheme
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ChapterImages
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    data object Failed : ChapterSourceState
}

data class ReaderUiState(
    val isLoading: Boolean = true,
    val isError: Boolean = false,
    val errorMsg: String = "",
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
    val autoResumeReading: Boolean = true,
) {

    val currentChapter: ComicChapter?
        get() = chapters.getOrNull(currentIndex)

    val chapterTitle: String
        get() = currentChapter?.title ?: ""

    val currentPageCount: Int
        get() = currentChapter?.let {
            (sources[it.id] as? ChapterSourceState.Ready)?.source?.pageCount ?: 0
        } ?: 0
}

class ReaderViewModel(
    private val comicId: Long,
    private val entryChapterId: Long,
    private val repository: ComicRepository,
    private val downloadedLibrary: DownloadedLibrary = com.liar.jmcomicplus.di.AppContainer.downloadedLibrary,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderUiState())

    private val pageCache = LinkedHashMap<String, ImageBitmap>()

    private val loadingChapters = mutableSetOf<Long>()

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
            autoResumeReading = settings.autoResumeReading,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = _uiState.value,
    )

    init {
        repository.recordComicRead(comicId.toInt())
        loadChapters()
        loadChapter(entryChapterId, isEntry = true)
    }

    fun retryCurrent() {
        val state = _uiState.value
        val currentId = state.currentChapter?.id ?: entryChapterId
        _uiState.update { it.copy(isError = false, errorMsg = "") }
        when (state.sources[currentId]) {
            null, is ChapterSourceState.Failed -> loadChapter(currentId, isEntry = currentId == entryChapterId)
            else -> Unit
        }
    }

    fun switchChapter(targetId: Long) {
        val state = _uiState.value
        if (state.currentChapter?.id == targetId) return
        val targetIndex = state.chapters.indexOfFirst { it.id == targetId }
        if (targetIndex < 0) return
        _uiState.update { it.copy(currentIndex = targetIndex) }
        when (state.sources[targetId]) {
            null, is ChapterSourceState.Failed -> {
                _uiState.update { it.copy(isError = false, errorMsg = "") }
                loadChapter(targetId)
            }
            else -> Unit
        }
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

    fun pageKey(source: ChapterPageSource, index: Int): String? = when (source) {
        is ChapterPageSource.Network -> source.images.urls.getOrNull(index)
        is ChapterPageSource.LocalArchive -> {
            source.pageNames.getOrNull(index)?.let { "local:${source.chapterId}:$it" }
        }
    }

    suspend fun decodePage(chapterId: Long, index: Int): ApiResult<ImageBitmap> {
        val state = _uiState.value
        val source = (state.sources[chapterId] as? ChapterSourceState.Ready)?.source
            ?: return ApiResult.Error("章节未加载")
        val key = pageKey(source, index) ?: return ApiResult.Error("页面不存在")
        pageCache[key]?.let { return ApiResult.Success(it) }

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
        return when (result) {
            is ApiResult.Success -> {
                cachePage(key, result.data)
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
            val downloadedComic = downloadedLibrary.scan()
                .firstOrNull { it.comicId == comicId.toInt() && it.chapters.isNotEmpty() }
            if (downloadedComic != null) {
                val savedTitles = downloadedLibrary.chapterIndex(comicId.toInt())
                val downloadedById = downloadedComic.chapters.associateBy { it.chapterId }
                val chapters = savedTitles.entries.mapIndexedNotNull { index, (chapterId, title) ->
                    if (chapterId in downloadedById) ComicChapter(chapterId, title, sort = index) else null
                }.toMutableList()
                downloadedComic.chapters.forEach { chapter ->
                    if (chapters.none { it.id == chapter.chapterId }) {
                        chapters += ComicChapter(chapter.chapterId, "章节 ${chapters.size + 1}")
                    }
                }
                repository.recordLocalWatchHistory(
                    com.liar.jmcomicplus.data.model.JmComic(
                        id = downloadedComic.comicId,
                        name = downloadedComic.name,
                        chapters = chapters,
                    ),
                )
                _uiState.update { state ->
                    state.copy(
                        chapters = chapters,
                        currentIndex = chapters.indexOfFirst { it.id == entryChapterId }
                            .takeIf { it >= 0 } ?: 0,
                    )
                }
                ensureAdjacent(-1)
                ensureAdjacent(1)
                return@launch
            }
            if (comicId < 0) {
                val source = ComicSources.forComicId(comicId.toInt())
                when (val result = source.loadDetail(comicId.toInt())) {
                    is ApiResult.Success -> {
                        repository.recordLocalWatchHistory(result.data)
                        _uiState.update { state ->
                            state.copy(
                                chapters = result.data.chapters,
                                currentIndex = result.data.chapters
                                    .indexOfFirst { it.id == entryChapterId }
                                    .takeIf { it >= 0 } ?: state.currentIndex,
                            )
                        }
                    }
                    is ApiResult.Error -> Unit
                }
                return@launch
            }
            when (val result = repository.loadComicDetail(comicId.toInt())) {
                is ApiResult.Success -> {
                    repository.recordLocalWatchHistory(result.data)
                    _uiState.update { state ->
                        state.copy(
                            chapters = result.data.chapters,
                            currentIndex = result.data.chapters.indexOfFirst { it.id == entryChapterId }
                                .takeIf { it >= 0 } ?: state.currentIndex,
                        )
                    }
                    ensureAdjacent(-1)
                    ensureAdjacent(1)
                }
                is ApiResult.Error -> Unit
            }
        }
    }

    private fun loadChapter(targetId: Long, isEntry: Boolean = false) {
        if (!loadingChapters.add(targetId)) return
        _uiState.update { state ->
            state.copy(
                sources = state.sources + (targetId to ChapterSourceState.Loading),
            )
        }
        viewModelScope.launch {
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
            var loadError: String? = null
            // 已下载的章节必须优先读本地 CBZ：原来负数分支（漫蛙/Manga18FX）先走网络，
            // 导致"下载完成却打不开"（本地文件被完全忽略，网络慢或被墙就失败）。
            val source: ChapterPageSource? = localSource ?: if (targetId < 0) {
                when (val result = ComicSources.forChapterId(targetId).loadChapterImages(targetId)) {
                    is ApiResult.Success -> ChapterPageSource.Network(
                        ChapterImages(
                            urls = result.data,
                            scrambleId = Int.MAX_VALUE,
                            speed = "manwa",
                        ),
                    )
                    is ApiResult.Error -> {
                        loadError = result.message
                        null
                    }
                }
            } else {
                when (val result = repository.loadChapterImages(targetId)) {
                    is ApiResult.Success -> ChapterPageSource.Network(result.data, PageDecodeOptions.online(targetId, result.data))
                    is ApiResult.Error -> {
                        loadError = result.message
                        null
                    }
                }
            }
            loadingChapters.remove(targetId)
            _uiState.update { state ->
                val isCurrent = targetId == state.currentChapter?.id ||
                    (isEntry && state.currentChapter == null)
                if (source == null) {
                    state.copy(
                        sources = state.sources + (targetId to ChapterSourceState.Failed),
                        isError = if (isCurrent) true else state.isError,
                        errorMsg = if (isCurrent) loadError ?: "章节图片解析失败" else state.errorMsg,
                        isLoading = if (isEntry) false else state.isLoading,
                    )
                } else {
                    var updated = state.copy(
                        sources = state.sources + (targetId to ChapterSourceState.Ready(source)),
                        isError = if (isCurrent) false else state.isError,
                        errorMsg = if (isCurrent) "" else state.errorMsg,
                    )
                    if (isEntry && !resumeConsumed) {
                        resumeConsumed = true
                        val saved = repository.loadChapterProgress(comicId.toInt(), targetId) ?: 0
                        updated = updated.copy(
                            isLoading = false,
                            resumePageIndex = saved,
                        )
                    }
                    if (isCurrent && state.isLoading) {
                        updated = updated.copy(isLoading = false)
                    }
                    updated
                }
            }
        }
    }

    private fun cachePage(key: String, bitmap: ImageBitmap) {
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
