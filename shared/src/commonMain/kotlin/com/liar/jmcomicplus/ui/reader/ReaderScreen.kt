package com.liar.jmcomicplus.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.generated.resources.detail_chapters
import com.liar.jmcomicplus.data.model.ReadMode
import com.liar.jmcomicplus.data.model.ReaderTheme
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.common_back
import com.liar.jmcomicplus.generated.resources.reader_background
import com.liar.jmcomicplus.generated.resources.reader_double_tap_zoom
import com.liar.jmcomicplus.generated.resources.reader_double_tap_zoom_hint
import com.liar.jmcomicplus.generated.resources.reader_fullscreen
import com.liar.jmcomicplus.generated.resources.reader_fullscreen_hint
import com.liar.jmcomicplus.generated.resources.reader_image_failed_hint
import com.liar.jmcomicplus.generated.resources.reader_keep_screen_on
import com.liar.jmcomicplus.generated.resources.reader_keep_screen_on_hint
import com.liar.jmcomicplus.generated.resources.reader_next_chapter
import com.liar.jmcomicplus.generated.resources.reader_previous_chapter
import com.liar.jmcomicplus.generated.resources.reader_quick_chapter_switch
import com.liar.jmcomicplus.generated.resources.reader_quick_chapter_switch_hint
import com.liar.jmcomicplus.generated.resources.reader_read_mode
import com.liar.jmcomicplus.generated.resources.reader_settings_title
import com.liar.jmcomicplus.generated.resources.reader_show
import com.liar.jmcomicplus.generated.resources.reader_show_page_number
import com.liar.jmcomicplus.generated.resources.reader_show_page_number_hint
import com.liar.jmcomicplus.generated.resources.reader_system
import com.liar.jmcomicplus.generated.resources.reader_tap_to_turn_page
import com.liar.jmcomicplus.generated.resources.reader_tap_to_turn_page_hint
import com.liar.jmcomicplus.generated.resources.reader_title
import com.liar.jmcomicplus.generated.resources.reader_transition_current
import com.liar.jmcomicplus.generated.resources.reader_transition_finished
import com.liar.jmcomicplus.generated.resources.reader_transition_next
import com.liar.jmcomicplus.generated.resources.reader_transition_no_next
import com.liar.jmcomicplus.generated.resources.reader_transition_no_previous
import com.liar.jmcomicplus.generated.resources.reader_transition_previous
import com.liar.jmcomicplus.generated.resources.reader_volume_key_paging
import com.liar.jmcomicplus.generated.resources.reader_volume_key_paging_hint
import com.liar.jmcomicplus.ui.adaptive.mouseDragPager
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
import com.liar.jmcomicplus.ui.components.ContainedLoading
import com.liar.jmcomicplus.ui.components.ErrorState
import com.liar.jmcomicplus.ui.components.LoadingState
import com.liar.jmcomicplus.ui.platform.setKeepScreenOn
import com.liar.jmcomicplus.ui.platform.setReaderFullscreen
import com.liar.jmcomicplus.ui.widget.DataSelector
import com.liar.jmcomicplus.ui.widget.LocalContainerColor
import com.liar.jmcomicplus.ui.widget.LocalSettingsState
import com.liar.jmcomicplus.ui.widget.SettingsVisualState
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.widget.enhanced.EnhancedTopAppBar
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceRowSwitch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.compose.resources.stringResource

private sealed interface ReaderItem {

    val key: String

    data class Page(
        val chapter: ComicChapter,
        val index: Int,
    ) : ReaderItem {
        override val key: String = "page-${chapter.id}-$index"
    }

    data class TransitionPrev(
        val current: ComicChapter,
        val previous: ComicChapter?,
    ) : ReaderItem {
        override val key: String = "transition-prev-${current.id}-${previous?.id ?: -1}"
    }

    data class TransitionNext(
        val current: ComicChapter,
        val next: ComicChapter?,
    ) : ReaderItem {
        override val key: String = "transition-next-${current.id}-${next?.id ?: -1}"
    }
}

@Composable
fun ReaderScreen(
    comicId: Long,
    chapterId: Long,
    onBack: () -> Unit,
    viewModel: ReaderViewModel = viewModel(key = "reader-$comicId-$chapterId") {
        ReaderViewModel(comicId, chapterId, AppContainer.repository)
    },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var barsVisible by rememberSaveable { mutableStateOf(true) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showChapterCatalog by rememberSaveable { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(0) }
    var isSeekingPage by remember { mutableStateOf(false) }
    var targetJump by remember { mutableStateOf<Pair<Long, Int>?>(null) }

    val readerBackground = when (uiState.readerTheme) {
        ReaderTheme.Auto -> MaterialTheme.colorScheme.background
        ReaderTheme.White -> Color.White
        ReaderTheme.Gray -> Color(0xFF2B2B2B)
        ReaderTheme.Black -> Color.Black
    }

    DisposableEffect(uiState.keepScreenOn) {
        setKeepScreenOn(uiState.keepScreenOn)
        onDispose { setKeepScreenOn(false) }
    }
    DisposableEffect(uiState.readerFullscreen) {
        setReaderFullscreen(uiState.readerFullscreen)
        onDispose { setReaderFullscreen(false) }
    }

    fun jumpToChapter(chapter: ComicChapter?) {
        if (chapter == null) return
        currentPage = 0
        targetJump = chapter.id to 0
        viewModel.switchChapter(chapter.id)
    }

    val goPreviousPage: () -> Unit = {
        if (currentPage > 0) {
            currentPage = currentPage - 1
        } else if (uiState.quickChapterSwitch) {
            jumpToChapter(viewModel.previousChapter())
        }
    }
    val goNextPage: () -> Unit = {
        val total = uiState.currentPageCount
        if (currentPage < total - 1) {
            currentPage = currentPage + 1
        } else if (uiState.quickChapterSwitch) {
            jumpToChapter(viewModel.nextChapter())
        }
    }

    fun handleTap(position: Offset, containerHeight: Int) {
        if (!uiState.tapToTurnPage || containerHeight <= 0) {
            barsVisible = !barsVisible
            return
        }
        val y = position.y
        when {
            y < containerHeight / 3f -> goPreviousPage()
            y > containerHeight * 2f / 3f -> goNextPage()
            else -> barsVisible = !barsVisible
        }
    }

    val containerHeightState = remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readerBackground)
            .onSizeChanged { containerHeightState.intValue = it.height }
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                val pageMode = uiState.readMode == ReadMode.PageLTR ||
                    uiState.readMode == ReadMode.PageRTL ||
                    uiState.readMode == ReadMode.PageVertical
                when (keyEvent.key) {
                    Key.VolumeUp -> {
                        if (!uiState.volumeKeyPaging) false
                        else {
                            goPreviousPage()
                            true
                        }
                    }
                    Key.VolumeDown -> {
                        if (!uiState.volumeKeyPaging) false
                        else {
                            goNextPage()
                            true
                        }
                    }
                    Key.DirectionLeft, Key.DirectionUp -> {
                        if (!pageMode) false
                        else {
                            goPreviousPage()
                            true
                        }
                    }
                    Key.DirectionRight, Key.DirectionDown -> {
                        if (!pageMode) false
                        else {
                            goNextPage()
                            true
                        }
                    }
                    Key.PageUp -> {
                        goPreviousPage()
                        true
                    }
                    Key.PageDown -> {
                        goNextPage()
                        true
                    }
                    else -> false
                }
            },
    ) {
        val currentSource = uiState.currentChapter?.let { uiState.sources[it.id] }
        when {
            currentSource == null && uiState.isLoading -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                LoadingState()
            }
            currentSource is ChapterSourceState.Failed || uiState.isError -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(
                    message = uiState.errorMsg,
                    onRetry = viewModel::retryCurrent,
                )
            }
            currentSource == null -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                LoadingState()
            }
            else -> {
                val items = remember(
                    uiState.chapters,
                    uiState.currentIndex,
                    uiState.sources,
                    uiState.quickChapterSwitch,
                ) {
                    buildReaderItems(uiState)
                }
                ReaderPageSequence(
                    items = items,
                    uiState = uiState,
                    readerBackground = readerBackground,
                    decode = { chapterId, index ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            viewModel.decodePage(chapterId, index)
                        }
                    },
                    currentPage = currentPage,
                    seekTarget = if (isSeekingPage) currentPage else -1,
                    onPageSelected = { chapterId, page ->
                        currentPage = page
                        if (!isSeekingPage) {
                            viewModel.reportReadingProgress(chapterId, page)
                        }
                    },
                    onSwitchChapter = { targetId ->
                        viewModel.switchChapter(targetId)
                    },
                    onEnsureAdjacent = viewModel::ensureAdjacent,
                    isChapterDownloaded = viewModel::isChapterDownloaded,
                    onChapterClick = { chapter -> jumpToChapter(chapter) },
                    targetJump = targetJump,
                    onTargetJumpConsumed = { targetJump = null },
                    onTap = { position -> handleTap(position, containerHeightState.intValue) },
                    onWheel = { delta ->
                        when (uiState.readMode) {
                            ReadMode.PageLTR, ReadMode.PageRTL, ReadMode.PageVertical -> {
                                if (delta > 0f) goNextPage() else goPreviousPage()
                                true
                            }
                            ReadMode.Webtoon, ReadMode.WebtoonGap -> false
                        }
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = barsVisible && uiState.showPageNumber && uiState.currentPageCount > 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            PageNumberOverlay(
                currentPage = currentPage,
                total = uiState.currentPageCount,
                modifier = Modifier.padding(bottom = 152.dp),
            )
        }

        AnimatedVisibility(
            visible = barsVisible,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            EnhancedTopAppBar(
                title = { Text(uiState.chapterTitle.ifBlank { stringResource(Res.string.reader_title) }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.common_back),
                        )
                    }
                },
                actions = {
                    IconButton(enabled = uiState.chapters.isNotEmpty(), onClick = { showChapterCatalog = true }) {
                        Icon(Icons.Outlined.ListAlt, contentDescription = stringResource(Res.string.detail_chapters))
                    }
                },
                drawStroke = false,
            )
        }

        AnimatedVisibility(
            visible = barsVisible,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ReaderSettingsBar(
                currentPage = currentPage,
                pageCount = uiState.currentPageCount,
                canGoPreviousChapter = uiState.currentIndex > 0,
                canGoNextChapter = uiState.currentIndex in 0 until uiState.chapters.lastIndex,
                onPageChange = { currentPage = it },
                onSeekStart = { isSeekingPage = true },
                onSeekEnd = {
                    isSeekingPage = false
                    val currentId = uiState.currentChapter?.id
                    if (currentId != null) {
                        viewModel.reportReadingProgress(currentId, currentPage)
                    }
                },
                onPreviousChapter = {
                    jumpToChapter(viewModel.previousChapter())
                },
                onNextChapter = {
                    jumpToChapter(viewModel.nextChapter())
                },
                onToggleMode = {
                    viewModel.setReadMode(
                        if (uiState.readMode == ReadMode.Webtoon) ReadMode.PageLTR else ReadMode.Webtoon,
                    )
                },
                showPageNumber = uiState.showPageNumber,
                onTogglePageNumber = { viewModel.setShowPageNumber(!uiState.showPageNumber) },
                readerFullscreen = uiState.readerFullscreen,
                onToggleFullscreen = { viewModel.setReaderFullscreen(!uiState.readerFullscreen) },
                onOpenSettings = { showSettings = true },
            )
        }

        if (showChapterCatalog && uiState.chapters.isNotEmpty()) {
            ReaderChapterCatalog(
                chapters = uiState.chapters,
                currentChapterId = uiState.currentChapter?.id,
                descending = uiState.chapterCatalogDescending,
                onOrderChange = viewModel::setChapterCatalogDescending,
                onChapterClick = { chapter ->
                    showChapterCatalog = false
                    if (chapter.id != uiState.currentChapter?.id) jumpToChapter(chapter)
                },
                onDismiss = { showChapterCatalog = false },
            )
        }

        if (showSettings) {
            ReaderSettingsSheet(
                uiState = uiState,
                onDismiss = { showSettings = false },
                onReadModeChange = viewModel::setReadMode,
                onShowPageNumberChange = viewModel::setShowPageNumber,
                onReaderThemeChange = viewModel::setReaderTheme,
                onDoubleTapZoomChange = viewModel::setDoubleTapZoom,
                onKeepScreenOnChange = viewModel::setKeepScreenOn,
                onReaderFullscreenChange = viewModel::setReaderFullscreen,
                onVolumeKeyPagingChange = viewModel::setVolumeKeyPaging,
                onQuickChapterSwitchChange = viewModel::setQuickChapterSwitch,
                onTapToTurnPageChange = viewModel::setTapToTurnPage,
            )
        }
    }
}

private fun buildReaderItems(uiState: ReaderUiState): List<ReaderItem> {
    val chapters = uiState.chapters
    val index = uiState.currentIndex
    if (index !in chapters.indices) return emptyList()
    val current = chapters[index]
    val previous = chapters.getOrNull(index - 1)
    val next = chapters.getOrNull(index + 1)
    val quick = uiState.quickChapterSwitch
    val sources = uiState.sources

    fun pagesOf(chapter: ComicChapter): List<ReaderItem.Page>? =
        (sources[chapter.id] as? ChapterSourceState.Ready)?.source?.let { source ->
            (0 until source.pageCount).map { pageIndex -> ReaderItem.Page(chapter, pageIndex) }
        }

    return buildList {
        // 当前话页面还没解析出来时不要只生成一个过场页，否则锚点会被过场页带走。
        val currentPages = pagesOf(current) ?: return@buildList
        if (!quick) {
            addAll(currentPages)
            return@buildList
        }
        // No leading transition page: open straight on page 1.
        if (previous != null) {
            pagesOf(previous)?.let { prevPages ->
                addAll(prevPages)
                add(ReaderItem.TransitionNext(previous, current))
            }
        }
        addAll(currentPages)
        if (next == null) {
            add(ReaderItem.TransitionNext(current, null))
        } else {
            add(ReaderItem.TransitionNext(current, next))
            pagesOf(next)?.let { addAll(it) }
        }
    }
}

private fun anchorTargetIndex(
    items: List<ReaderItem>,
    anchorKey: String?,
    currentChapterId: Long,
    resumePageIndex: Int?,
): Int {
    anchorKey?.let { key ->
        items.indexOfFirst { it.key == key }
            .takeIf { it >= 0 }
            ?.let { return it }
    }
    val resume = resumePageIndex ?: 0
    items.indexOfFirst { it is ReaderItem.Page && it.chapter.id == currentChapterId && it.index == resume }
        .takeIf { it >= 0 }
        ?.let { return it }
    return items.indexOfFirst { it is ReaderItem.Page && it.chapter.id == currentChapterId }
}

@Composable
private fun AnchorRestoreEffect(
    items: List<ReaderItem>,
    targetJump: Pair<Long, Int>?,
    currentChapterId: Long,
    resumePageIndex: Int?,
    anchorKey: MutableState<String?>,
    onTargetJumpConsumed: () -> Unit,
    restoreReady: MutableState<Boolean>,
    currentIndex: () -> Int,
    scrollTo: suspend (Int) -> Unit,
) {
    LaunchedEffect(items, targetJump) {
        restoreReady.value = false
        targetJump?.let { jump ->
            val index = items.indexOfFirst {
                it is ReaderItem.Page && it.chapter.id == jump.first && it.index == jump.second
            }
            if (index >= 0) {
                anchorKey.value = items[index].key
                onTargetJumpConsumed()
                if (index != currentIndex()) scrollTo(index)
            }
            restoreReady.value = true
            return@LaunchedEffect
        }
        val target = anchorTargetIndex(
            items = items,
            anchorKey = anchorKey.value,
            currentChapterId = currentChapterId,
            resumePageIndex = resumePageIndex,
        )
        if (target >= 0 && target != currentIndex()) scrollTo(target)
        restoreReady.value = true
    }
}

@Composable
private fun ReaderPageSequence(
    items: List<ReaderItem>,
    uiState: ReaderUiState,
    readerBackground: Color,
    decode: suspend (Long, Int) -> ApiResult<ImageBitmap>,
    currentPage: Int,
    seekTarget: Int,
    onPageSelected: (Long, Int) -> Unit,
    onSwitchChapter: (Long) -> Unit,
    onEnsureAdjacent: (Int) -> Unit,
    isChapterDownloaded: (Long) -> Boolean,
    onChapterClick: (ComicChapter) -> Unit,
    targetJump: Pair<Long, Int>?,
    onTargetJumpConsumed: () -> Unit,
    onTap: (Offset) -> Unit,
    onWheel: (Float) -> Boolean,
) {
    val anchorKeyState = remember { mutableStateOf<String?>(null) }
    var anchorKey by anchorKeyState
    var visibleItem by remember { mutableStateOf<ReaderItem?>(null) }
    val restoreReadyState = remember { mutableStateOf(false) }
    var restoreReady by restoreReadyState

    val currentChapterId = uiState.currentChapter?.id ?: -1L
    val zoomState = remember { mutableFloatStateOf(1f) }

    fun pageTargetIndex(page: Int): Int =
        items.indexOfFirst {
            it is ReaderItem.Page && it.chapter.id == currentChapterId && it.index == page
        }

    LaunchedEffect(visibleItem) {
        if (seekTarget >= 0) return@LaunchedEffect
        val item = visibleItem ?: return@LaunchedEffect
        when (item) {
            is ReaderItem.Page -> {
                val currentId = uiState.currentChapter?.id
                if (item.chapter.id == currentId) {
                    onPageSelected(item.chapter.id, item.index)
                    val pageCount =
                        (uiState.sources[item.chapter.id] as? ChapterSourceState.Ready)?.source?.pageCount ?: 0
                    if (item.index <= 2) onEnsureAdjacent(-1)
                    if (pageCount > 0 && item.index >= pageCount - 3) onEnsureAdjacent(1)
                } else {
                    delay(200)
                    if (visibleItem == item) {
                        onSwitchChapter(item.chapter.id)
                        onPageSelected(item.chapter.id, item.index)
                    }
                }
            }
            is ReaderItem.TransitionPrev -> onEnsureAdjacent(-1)
            is ReaderItem.TransitionNext -> onEnsureAdjacent(1)
        }
    }

    // Decode the next pages into pageCache ahead of time.
    LaunchedEffect(visibleItem, items) {
        val current = visibleItem as? ReaderItem.Page ?: return@LaunchedEffect
        val anchor = items.indexOfFirst { it.key == current.key }
        if (anchor < 0) return@LaunchedEffect
        val targets = buildList {
            for (step in 1..14) {
                (items.getOrNull(anchor + step) as? ReaderItem.Page)?.let { add(it) }
            }
            for (step in 1..5) {
                (items.getOrNull(anchor - step) as? ReaderItem.Page)?.let { add(it) }
            }
        }
        coroutineScope {
            val gate = Semaphore(4)
            targets.forEach { page ->
                launch {
                    gate.withPermit { decode(page.chapter.id, page.index) }
                }
            }
        }
    }

    ZoomableImage(
        modifier = Modifier.fillMaxSize(),
        doubleTapZoom = uiState.doubleTapZoom,
        onTap = onTap,
        onWheel = onWheel,
        zoomState = zoomState,
    ) {
        when (uiState.readMode) {
            ReadMode.PageLTR, ReadMode.PageRTL -> {
                val pagerState = rememberPagerState(pageCount = { items.size })
                AnchorRestoreEffect(
                    items = items,
                    targetJump = targetJump,
                    currentChapterId = currentChapterId,
                    resumePageIndex = uiState.resumePageIndex,
                    anchorKey = anchorKeyState,
                    onTargetJumpConsumed = onTargetJumpConsumed,
                    restoreReady = restoreReadyState,
                    currentIndex = { pagerState.currentPage },
                    scrollTo = { pagerState.scrollToPage(it) },
                )
                LaunchedEffect(items, restoreReady) {
                    if (!restoreReady) return@LaunchedEffect
                    snapshotFlow { pagerState.currentPage }.collect { page ->
                        items.getOrNull(page)?.let { item ->
                            if (item is ReaderItem.Page) anchorKey = item.key
                            visibleItem = item
                        }
                    }
                }
                LaunchedEffect(currentPage, currentChapterId) {
                    if (seekTarget >= 0) return@LaunchedEffect
                    val target = pageTargetIndex(currentPage)
                    if (target >= 0 && target != pagerState.currentPage) {
                        pagerState.scrollToPage(target)
                    }
                }
                LaunchedEffect(items, seekTarget, currentChapterId) {
                    if (seekTarget < 0) return@LaunchedEffect
                    val target = pageTargetIndex(seekTarget)
                    if (target >= 0 && target != pagerState.currentPage) {
                        pagerState.scrollToPage(target)
                    }
                }
                HorizontalPager(
                    state = pagerState,
                    reverseLayout = uiState.readMode == ReadMode.PageRTL,
                    key = { items[it].key },
                    modifier = Modifier
                        .fillMaxSize()
                        .mouseDragPager(
                            state = pagerState,
                            orientation = Orientation.Horizontal,
                            enabled = { zoomState.floatValue <= 1f },
                        ),
                ) { itemIndex ->
                    ReaderItemPage(
                        item = items[itemIndex],
                        readerBackground = readerBackground,
                        decode = decode,
                        fillViewport = true,
                        isChapterDownloaded = isChapterDownloaded,
                        onChapterClick = onChapterClick,
                    )
                }
            }

            ReadMode.PageVertical -> {
                val pagerState = rememberPagerState(pageCount = { items.size })
                AnchorRestoreEffect(
                    items = items,
                    targetJump = targetJump,
                    currentChapterId = currentChapterId,
                    resumePageIndex = uiState.resumePageIndex,
                    anchorKey = anchorKeyState,
                    onTargetJumpConsumed = onTargetJumpConsumed,
                    restoreReady = restoreReadyState,
                    currentIndex = { pagerState.currentPage },
                    scrollTo = { pagerState.scrollToPage(it) },
                )
                LaunchedEffect(items, restoreReady) {
                    if (!restoreReady) return@LaunchedEffect
                    snapshotFlow { pagerState.currentPage }.collect { page ->
                        items.getOrNull(page)?.let { item ->
                            if (item is ReaderItem.Page) anchorKey = item.key
                            visibleItem = item
                        }
                    }
                }
                LaunchedEffect(currentPage, currentChapterId) {
                    if (seekTarget >= 0) return@LaunchedEffect
                    val target = pageTargetIndex(currentPage)
                    if (target >= 0 && target != pagerState.currentPage) {
                        pagerState.scrollToPage(target)
                    }
                }
                LaunchedEffect(items, seekTarget, currentChapterId) {
                    if (seekTarget < 0) return@LaunchedEffect
                    val target = pageTargetIndex(seekTarget)
                    if (target >= 0 && target != pagerState.currentPage) {
                        pagerState.scrollToPage(target)
                    }
                }
                VerticalPager(
                    state = pagerState,
                    key = { items[it].key },
                    modifier = Modifier
                        .fillMaxSize()
                        .mouseDragPager(
                            state = pagerState,
                            orientation = Orientation.Vertical,
                            enabled = { zoomState.floatValue <= 1f },
                        ),
                ) { itemIndex ->
                    ReaderItemPage(
                        item = items[itemIndex],
                        readerBackground = readerBackground,
                        decode = decode,
                        fillViewport = true,
                        isChapterDownloaded = isChapterDownloaded,
                        onChapterClick = onChapterClick,
                    )
                }
            }

            ReadMode.Webtoon, ReadMode.WebtoonGap -> {
                val listState = rememberLazyListState()
                AnchorRestoreEffect(
                    items = items,
                    targetJump = targetJump,
                    currentChapterId = currentChapterId,
                    resumePageIndex = uiState.resumePageIndex,
                    anchorKey = anchorKeyState,
                    onTargetJumpConsumed = onTargetJumpConsumed,
                    restoreReady = restoreReadyState,
                    currentIndex = { listState.firstVisibleItemIndex },
                    scrollTo = { listState.scrollToItem(it) },
                )
                LaunchedEffect(items, restoreReady) {
                    if (!restoreReady) return@LaunchedEffect
                    snapshotFlow { listState.firstVisibleItemIndex }.collect { index ->
                        items.getOrNull(index)?.let { item ->
                            if (item is ReaderItem.Page) anchorKey = item.key
                            visibleItem = item
                        }
                    }
                }
                LaunchedEffect(currentPage, currentChapterId) {
                    if (seekTarget >= 0) return@LaunchedEffect
                    val target = pageTargetIndex(currentPage)
                    if (target >= 0 && target != listState.firstVisibleItemIndex) {
                        listState.scrollToItem(target)
                    }
                }
                LaunchedEffect(items, seekTarget, currentChapterId) {
                    if (seekTarget < 0) return@LaunchedEffect
                    val target = pageTargetIndex(seekTarget)
                    if (target >= 0 && target != listState.firstVisibleItemIndex) {
                        listState.scrollToItem(target)
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .mouseDragScroll(
                            orientation = Orientation.Vertical,
                            state = listState,
                            enabled = { zoomState.floatValue <= 1f },
                        ),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(
                        if (uiState.readMode == ReadMode.WebtoonGap) 14.dp else 0.dp,
                    ),
                ) {
                    itemsIndexed(items, key = { _, item -> item.key }) { _, item ->
                        val isTransition = item is ReaderItem.TransitionPrev ||
                            item is ReaderItem.TransitionNext
                        if (isTransition) {
                            Box(modifier = Modifier.fillParentMaxSize()) {
                                ReaderItemPage(
                                    item = item,
                                    readerBackground = readerBackground,
                                    decode = decode,
                                    fillViewport = true,
                                    isChapterDownloaded = isChapterDownloaded,
                                    onChapterClick = onChapterClick,
                                )
                            }
                        } else {
                            Box(modifier = Modifier.fillParentMaxWidth(), contentAlignment = Alignment.Center) {
                                ReaderItemPage(
                                    item = item,
                                    readerBackground = readerBackground,
                                    decode = decode,
                                    fillViewport = false,
                                    isChapterDownloaded = isChapterDownloaded,
                                    onChapterClick = onChapterClick,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderItemPage(
    item: ReaderItem,
    readerBackground: Color,
    decode: suspend (Long, Int) -> ApiResult<ImageBitmap>,
    fillViewport: Boolean,
    isChapterDownloaded: (Long) -> Boolean,
    onChapterClick: (ComicChapter) -> Unit,
) {
    when (item) {
        is ReaderItem.TransitionPrev -> TransitionItemView(
            item = item,
            readerBackground = readerBackground,
            isChapterDownloaded = isChapterDownloaded,
            onChapterClick = onChapterClick,
            modifier = Modifier.fillMaxSize(),
        )
        is ReaderItem.TransitionNext -> TransitionItemView(
            item = item,
            readerBackground = readerBackground,
            isChapterDownloaded = isChapterDownloaded,
            onChapterClick = onChapterClick,
            modifier = Modifier.fillMaxSize(),
        )
        is ReaderItem.Page -> ReaderPageImage(
            chapterId = item.chapter.id,
            index = item.index,
            decode = decode,
            fillViewport = fillViewport,
        )
    }
}

@Composable
private fun TransitionItemView(
    item: ReaderItem,
    readerBackground: Color,
    isChapterDownloaded: (Long) -> Boolean,
    onChapterClick: (ComicChapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val transitionFinished = stringResource(Res.string.reader_transition_finished)
    val transitionPrevious = stringResource(Res.string.reader_transition_previous)
    val transitionCurrent = stringResource(Res.string.reader_transition_current)
    val transitionNext = stringResource(Res.string.reader_transition_next)
    val noPrevious = stringResource(Res.string.reader_transition_no_previous)
    val noNext = stringResource(Res.string.reader_transition_no_next)

    when (item) {
        is ReaderItem.TransitionPrev -> ChapterTransitionView(
            topLabel = transitionPrevious,
            topChapter = item.previous,
            topDownloaded = item.previous?.let { isChapterDownloaded(it.id) } ?: false,
            bottomLabel = transitionCurrent,
            bottomChapter = item.current,
            bottomDownloaded = isChapterDownloaded(item.current.id),
            fallbackLabel = noPrevious,
            contrastColor = readerBackground.contrastColor(),
            onChapterClick = onChapterClick,
            modifier = modifier,
        )
        is ReaderItem.TransitionNext -> ChapterTransitionView(
            topLabel = transitionFinished,
            topChapter = item.current,
            topDownloaded = isChapterDownloaded(item.current.id),
            bottomLabel = transitionNext,
            bottomChapter = item.next,
            bottomDownloaded = item.next?.let { isChapterDownloaded(it.id) } ?: false,
            fallbackLabel = noNext,
            contrastColor = readerBackground.contrastColor(),
            onChapterClick = onChapterClick,
            modifier = modifier,
        )
        else -> Unit
    }
}

private fun Color.contrastColor(): Color =
    if (luminance() > 0.5f) Color.Black else Color.White

@Composable
private fun ChapterTransitionView(
    topLabel: String,
    topChapter: ComicChapter?,
    topDownloaded: Boolean,
    bottomLabel: String,
    bottomChapter: ComicChapter?,
    bottomDownloaded: Boolean,
    fallbackLabel: String,
    contrastColor: Color,
    onChapterClick: (ComicChapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides contrastColor,
    ) {
        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
            Column(
                modifier = modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (topChapter != null) {
                    TransitionChapterBlock(
                        header = topLabel,
                        chapter = topChapter,
                        downloaded = topDownloaded,
                        contrastColor = contrastColor,
                        onChapterClick = onChapterClick,
                    )
                } else {
                    TransitionNoChapterCard(
                        text = fallbackLabel,
                        contrastColor = contrastColor,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }

                Spacer(Modifier.height(24.dp))

                if (bottomChapter != null) {
                    TransitionChapterBlock(
                        header = bottomLabel,
                        chapter = bottomChapter,
                        downloaded = bottomDownloaded,
                        contrastColor = contrastColor,
                        onChapterClick = onChapterClick,
                    )
                } else {
                    TransitionNoChapterCard(
                        text = fallbackLabel,
                        contrastColor = contrastColor,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
    }
}

@Composable
private fun TransitionChapterBlock(
    header: String,
    chapter: ComicChapter,
    downloaded: Boolean,
    contrastColor: Color,
    onChapterClick: (ComicChapter) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onChapterClick(chapter) }
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = header,
            style = MaterialTheme.typography.titleMedium,
            color = contrastColor,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (downloaded) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = contrastColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = chapter.title,
                fontSize = 20.sp,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge,
                color = contrastColor,
            )
        }
    }
}

@Composable
private fun TransitionNoChapterCard(
    text: String,
    contrastColor: Color,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        modifier = modifier,
        border = BorderStroke(
            width = 1.dp,
            color = contrastColor.copy(alpha = 0.3f),
        ),
        colors = androidx.compose.material3.CardDefaults.outlinedCardColors(
            containerColor = Color.Transparent,
            contentColor = contrastColor,
        ),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                tint = MaterialTheme.colorScheme.primary,
                contentDescription = null,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = contrastColor,
            )
        }
    }
}

@Composable
private fun ReaderPageImage(
    chapterId: Long,
    index: Int,
    decode: suspend (Long, Int) -> ApiResult<ImageBitmap>,
    fillViewport: Boolean,
) {
    val pageKey = remember(chapterId, index) { "page-$chapterId-$index" }
    var bitmap by remember(pageKey) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(pageKey) { mutableStateOf(false) }
    var retryNonce by remember(pageKey) { mutableIntStateOf(0) }

    LaunchedEffect(pageKey, retryNonce) {
        failed = false
        bitmap = null
        when (val result = decode(chapterId, index)) {
            is ApiResult.Success -> bitmap = result.data
            is ApiResult.Error -> failed = true
        }
    }

    val current = bitmap?.let { candidate ->
        runCatching { candidate.takeIf { it.width > 0 && it.height > 0 } }.getOrNull()
    }
    if (current != null) {
        Image(
            bitmap = current,
            contentDescription = null,
            modifier = if (fillViewport) {
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            } else {
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 900.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            },
            contentScale = if (fillViewport) ContentScale.Fit else ContentScale.FillWidth,
        )
    } else if (failed) {
        Box(
            modifier = if (fillViewport) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 900.dp)
                    .height(220.dp)
            },
            contentAlignment = Alignment.Center,
        ) {
            TextButton(
                onClick = {
                    failed = false
                    bitmap = null
                    retryNonce += 1
                },
            ) {
                Text(stringResource(Res.string.reader_image_failed_hint))
            }
        }
    } else {
        Box(
            modifier = if (fillViewport) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 900.dp)
                    .height(220.dp)
            },
            contentAlignment = Alignment.Center,
        ) {
            ContainedLoading()
        }
    }
}

@Composable
private fun PageNumberOverlay(
    currentPage: Int,
    total: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
    ) {
        Text(
            text = "${currentPage + 1} / $total",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ReaderSettingsBar(
    currentPage: Int,
    pageCount: Int,
    canGoPreviousChapter: Boolean,
    canGoNextChapter: Boolean,
    onPageChange: (Int) -> Unit,
    onSeekStart: () -> Unit,
    onSeekEnd: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onToggleMode: () -> Unit,
    showPageNumber: Boolean,
    onTogglePageNumber: () -> Unit,
    readerFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(tonalElevation = 3.dp) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ChapterNavigator(
                    currentPage = currentPage,
                    pageCount = pageCount,
                    canGoPreviousChapter = canGoPreviousChapter,
                    canGoNextChapter = canGoNextChapter,
                    onPageChange = onPageChange,
                    onSeekStart = onSeekStart,
                    onSeekEnd = onSeekEnd,
                    onPreviousChapter = onPreviousChapter,
                    onNextChapter = onNextChapter,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BottomBarIcon(
                        icon = Icons.Outlined.ViewCarousel,
                        contentDescription = stringResource(Res.string.reader_read_mode),
                        onClick = onToggleMode,
                    )
                    BottomBarIcon(
                        icon = Icons.Outlined.Numbers,
                        contentDescription = stringResource(Res.string.reader_show_page_number),
                        selected = showPageNumber,
                        onClick = onTogglePageNumber,
                    )
                    BottomBarIcon(
                        icon = if (readerFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        contentDescription = stringResource(Res.string.reader_fullscreen),
                        selected = readerFullscreen,
                        onClick = onToggleFullscreen,
                    )
                    BottomBarIcon(
                        icon = Icons.Outlined.Settings,
                        contentDescription = stringResource(Res.string.reader_settings_title),
                        onClick = onOpenSettings,
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBarIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.size(22.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ChapterNavigator(
    currentPage: Int,
    pageCount: Int,
    canGoPreviousChapter: Boolean,
    canGoNextChapter: Boolean,
    onPageChange: (Int) -> Unit,
    onSeekStart: () -> Unit,
    onSeekEnd: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledIconButton(
            onClick = onPreviousChapter,
            enabled = canGoPreviousChapter,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(Res.string.reader_previous_chapter),
            )
        }

        if (pageCount > 1) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(24.dp),
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${currentPage + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = currentPage.toFloat(),
                    onValueChange = { value ->
                        onSeekStart()
                        onPageChange(value.toInt().coerceIn(0, pageCount - 1))
                    },
                    onValueChangeFinished = onSeekEnd,
                    valueRange = 0f..(pageCount - 1).toFloat(),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                )
                Text(
                    text = "$pageCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        FilledIconButton(
            onClick = onNextChapter,
            enabled = canGoNextChapter,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = stringResource(Res.string.reader_next_chapter),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(
    uiState: ReaderUiState,
    onDismiss: () -> Unit,
    onReadModeChange: (ReadMode) -> Unit,
    onShowPageNumberChange: (Boolean) -> Unit,
    onReaderThemeChange: (ReaderTheme) -> Unit,
    onDoubleTapZoomChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onReaderFullscreenChange: (Boolean) -> Unit,
    onVolumeKeyPagingChange: (Boolean) -> Unit,
    onQuickChapterSwitchChange: (Boolean) -> Unit,
    onTapToTurnPageChange: (Boolean) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val tab = pagerState.currentPage
    val containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    CompositionLocalProvider(
        LocalSettingsState provides SettingsVisualState(drawContainerShadows = false),
        LocalContainerColor provides MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        ModalBottomSheet(onDismissRequest = onDismiss) {
            PrimaryTabRow(selectedTabIndex = tab) {
                listOf(
                    stringResource(Res.string.reader_read_mode),
                    stringResource(Res.string.reader_show),
                    stringResource(Res.string.reader_system),
                ).forEachIndexed { index, label ->
                    Tab(
                        selected = tab == index,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        text = { Text(label) },
                    )
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 420.dp),
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    when (page) {
                        0 -> {
                            DataSelector(
                                value = uiState.readMode,
                                onValueChange = onReadModeChange,
                                entries = ReadMode.entries.toList(),
                                title = stringResource(Res.string.reader_read_mode),
                                titleIcon = Icons.Outlined.ViewCarousel,
                                itemContentText = { it.label },
                                shape = ShapeDefaults.byIndex(0, 3),
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                            DataSelector(
                                value = uiState.readerTheme,
                                onValueChange = onReaderThemeChange,
                                entries = ReaderTheme.entries.toList(),
                                title = stringResource(Res.string.reader_background),
                                titleIcon = Icons.Outlined.LightMode,
                                itemContentText = { it.label },
                                shape = ShapeDefaults.byIndex(1, 3),
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                            PreferenceRowSwitch(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                title = stringResource(Res.string.reader_double_tap_zoom),
                                subtitle = stringResource(Res.string.reader_double_tap_zoom_hint),
                                startIcon = Icons.Outlined.ZoomIn,
                                shape = ShapeDefaults.byIndex(2, 6),
                                containerColor = containerColor,
                                autoShadowElevation = 0.dp,
                                checked = uiState.doubleTapZoom,
                                onCheckedChange = onDoubleTapZoomChange,
                            )
                            PreferenceRowSwitch(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                title = stringResource(Res.string.reader_tap_to_turn_page),
                                subtitle = stringResource(Res.string.reader_tap_to_turn_page_hint),
                                startIcon = Icons.Outlined.TouchApp,
                                shape = ShapeDefaults.byIndex(3, 6),
                                containerColor = containerColor,
                                autoShadowElevation = 0.dp,
                                checked = uiState.tapToTurnPage,
                                onCheckedChange = onTapToTurnPageChange,
                            )
                            PreferenceRowSwitch(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                title = stringResource(Res.string.reader_volume_key_paging),
                                subtitle = stringResource(Res.string.reader_volume_key_paging_hint),
                                startIcon = Icons.Outlined.VolumeUp,
                                shape = ShapeDefaults.byIndex(4, 6),
                                containerColor = containerColor,
                                autoShadowElevation = 0.dp,
                                checked = uiState.volumeKeyPaging,
                                onCheckedChange = onVolumeKeyPagingChange,
                            )
                            PreferenceRowSwitch(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                title = stringResource(Res.string.reader_quick_chapter_switch),
                                subtitle = stringResource(Res.string.reader_quick_chapter_switch_hint),
                                startIcon = Icons.Outlined.FastForward,
                                shape = ShapeDefaults.byIndex(5, 6),
                                containerColor = containerColor,
                                autoShadowElevation = 0.dp,
                                checked = uiState.quickChapterSwitch,
                                onCheckedChange = onQuickChapterSwitchChange,
                            )
                        }
                        1 -> PreferenceRowSwitch(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            title = stringResource(Res.string.reader_show_page_number),
                            subtitle = stringResource(Res.string.reader_show_page_number_hint),
                            startIcon = Icons.Outlined.Numbers,
                            shape = ShapeDefaults.byIndex(0, 1),
                            containerColor = containerColor,
                            autoShadowElevation = 0.dp,
                            checked = uiState.showPageNumber,
                            onCheckedChange = onShowPageNumberChange,
                        )
                        else -> {
                            PreferenceRowSwitch(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                title = stringResource(Res.string.reader_keep_screen_on),
                                subtitle = stringResource(Res.string.reader_keep_screen_on_hint),
                                startIcon = Icons.Outlined.BrightnessHigh,
                                shape = ShapeDefaults.byIndex(0, 2),
                                containerColor = containerColor,
                                autoShadowElevation = 0.dp,
                                checked = uiState.keepScreenOn,
                                onCheckedChange = onKeepScreenOnChange,
                            )
                            PreferenceRowSwitch(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                title = stringResource(Res.string.reader_fullscreen),
                                subtitle = stringResource(Res.string.reader_fullscreen_hint),
                                startIcon = Icons.Outlined.Fullscreen,
                                shape = ShapeDefaults.byIndex(1, 2),
                                containerColor = containerColor,
                                autoShadowElevation = 0.dp,
                                checked = uiState.readerFullscreen,
                                onCheckedChange = onReaderFullscreenChange,
                            )
                        }
                    }
                }
            }
        }
    }
}
