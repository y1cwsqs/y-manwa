package com.liar.jmcomicplus.ui.detail
import com.liar.jmcomicplus.generated.resources.detail_start_reading

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.SubcomposeAsyncImage
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
import com.liar.jmcomicplus.data.model.Comment
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.RelatedComic
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.comic_unknown_author
import com.liar.jmcomicplus.generated.resources.common_back
import com.liar.jmcomicplus.generated.resources.common_close
import com.liar.jmcomicplus.generated.resources.common_go_login
import com.liar.jmcomicplus.generated.resources.common_retry
import com.liar.jmcomicplus.generated.resources.detail_author
import com.liar.jmcomicplus.generated.resources.detail_avatar_format
import com.liar.jmcomicplus.generated.resources.detail_cancel_reply
import com.liar.jmcomicplus.generated.resources.detail_chapters
import com.liar.jmcomicplus.generated.resources.detail_collapse
import com.liar.jmcomicplus.generated.resources.detail_collect_to_group
import com.liar.jmcomicplus.generated.resources.detail_comment_placeholder
import com.liar.jmcomicplus.generated.resources.detail_comments
import com.liar.jmcomicplus.generated.resources.detail_content_deleted
import com.liar.jmcomicplus.generated.resources.detail_created_format
import com.liar.jmcomicplus.generated.resources.detail_expand
import com.liar.jmcomicplus.generated.resources.detail_favorite
import com.liar.jmcomicplus.generated.resources.detail_favorited
import com.liar.jmcomicplus.generated.resources.detail_like
import com.liar.jmcomicplus.generated.resources.detail_liked
import com.liar.jmcomicplus.generated.resources.detail_load_failed
import com.liar.jmcomicplus.generated.resources.detail_load_more_reviews
import com.liar.jmcomicplus.generated.resources.detail_login_comment_hint
import com.liar.jmcomicplus.generated.resources.detail_no_chapters
import com.liar.jmcomicplus.generated.resources.detail_no_more_reviews
import com.liar.jmcomicplus.generated.resources.detail_no_overview
import com.liar.jmcomicplus.generated.resources.detail_no_related_comics
import com.liar.jmcomicplus.generated.resources.detail_no_reviews
import com.liar.jmcomicplus.generated.resources.detail_no_staff
import com.liar.jmcomicplus.generated.resources.detail_no_tags
import com.liar.jmcomicplus.generated.resources.detail_not_favorited
import com.liar.jmcomicplus.generated.resources.detail_overview
import com.liar.jmcomicplus.generated.resources.detail_overview_title
import com.liar.jmcomicplus.generated.resources.detail_post_comment
import com.liar.jmcomicplus.generated.resources.detail_rating
import com.liar.jmcomicplus.generated.resources.detail_related
import com.liar.jmcomicplus.generated.resources.detail_replies_count_format
import com.liar.jmcomicplus.generated.resources.detail_reply
import com.liar.jmcomicplus.generated.resources.detail_reply_comment
import com.liar.jmcomicplus.generated.resources.detail_reply_to_format
import com.liar.jmcomicplus.generated.resources.detail_send
import com.liar.jmcomicplus.generated.resources.detail_spoiler
import com.liar.jmcomicplus.generated.resources.detail_staff
import com.liar.jmcomicplus.generated.resources.detail_tags
import com.liar.jmcomicplus.generated.resources.detail_unknown
import com.liar.jmcomicplus.generated.resources.detail_updated_format
import com.liar.jmcomicplus.generated.resources.detail_view_format
import com.liar.jmcomicplus.generated.resources.detail_view_replies
import com.liar.jmcomicplus.generated.resources.detail_download
import com.liar.jmcomicplus.generated.resources.detail_download_chapters
import com.liar.jmcomicplus.generated.resources.detail_download_select_all
import com.liar.jmcomicplus.generated.resources.detail_download_selected_count_format
import com.liar.jmcomicplus.generated.resources.download_task_submitted
import com.liar.jmcomicplus.generated.resources.detail_works
import com.liar.jmcomicplus.generated.resources.detail_characters
import com.liar.jmcomicplus.generated.resources.detail_uploader
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.widget.other.LocalToastHost
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.ui.components.ChecklistItem
import com.liar.jmcomicplus.ui.components.ChecklistSheet
import com.liar.jmcomicplus.ui.components.ChapterOrderButton
import com.liar.jmcomicplus.data.model.inCatalogOrder
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.network.nhentai.nhentaiGalleryId
import com.liar.jmcomicplus.data.network.wnacg.wnacgAlbumId
import com.liar.jmcomicplus.ui.manwa.nhentaiTagLabel
import com.liar.jmcomicplus.ui.manwa.nhentaiTagQuery
import com.liar.jmcomicplus.ui.components.ComicCover
import com.liar.jmcomicplus.ui.components.comicCoverModel
import com.liar.jmcomicplus.ui.components.ContainedLoading
import com.liar.jmcomicplus.ui.widget.modifier.drawHorizontalStroke
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val DetailCoverWidth: Dp = DetailLayout.CoverWidthDp.dp

private const val TAB_INFO = 0
private const val TAB_STAFF = 1
private const val TAB_CATALOG = 2
private const val TAB_REVIEWS = 3
private const val TAB_RELATED = 4

object DetailLayout {
    const val CoverWidthDp = 100f
    const val TitleRowHeightDp = 64f
    const val CoverRowTopPaddingDp = 16f
    const val HorizontalPaddingDp = 16f

    const val CoverHeightDp = CoverWidthDp * 4f / 3f
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalComposeUiApi::class,
)
@Composable
fun DetailScreen(
    comicId: Int,
    initialComic: JmComic?,
    sourceBounds: Rect?,
    onBack: () -> Unit,
    onStartReading: (comicId: Long, chapterId: Long) -> Unit,
    onRequireLogin: () -> Unit,
    onOpenRelated: (Int) -> Unit,
    onSearchTag: (String) -> Unit,
    onOpenOfficialReader: (() -> Unit)? = null,

    onStartExitFlight: (JmComic, Rect, Rect) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DetailViewModel = viewModel(key = "detail-$comicId") {
        DetailViewModel(comicId, AppContainer.repository, initialUpdateAt = initialComic?.updateAt ?: 0)
    },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val frozenInitialComic = remember { initialComic }
    val current = uiState.comic ?: frozenInitialComic
    if (current == null) {
        BackHandler(onBack = onBack)
        if (uiState.isLoading) {
            DetailLoadingWhole(onBack = onBack)
        } else {
            DetailFailureWhole(
                message = uiState.errorMsg.ifBlank { stringResource(Res.string.detail_load_failed) },
                onRetry = viewModel::load,
                onBack = onBack,
            )
        }
        return
    }
    val displayComic = current
    val isNhentai = nhentaiGalleryId(comicId.toLong()) != null
    val sourceKey = ComicSources.keyForComicId(comicId)
    val nativeReadingAvailable = sourceKey != ComicSources.HIPMH
    val showSiteReactions = sourceKey == ComicSources.JM
    // Some list cards only carry a preview title with a sentinel chapter ID (0).
    val chapters = remember(displayComic.chapters) { displayComic.chapters.filter { it.id != 0L }.distinctBy(ComicChapter::id) }
    var showCommentSheet by rememberSaveable(comicId) { mutableStateOf(false) }
    var showFavoriteSheet by rememberSaveable(comicId) { mutableStateOf(false) }
    var showDownloadSheet by rememberSaveable(comicId) { mutableStateOf(false) }
    var checkedChapterIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    var readChapterIds by remember(comicId) { mutableStateOf(viewModel.readChapterIds()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, comicId) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { readChapterIds = viewModel.readChapterIds() }
    }

    var checkedFavorite by remember { mutableStateOf(false) }
    var checkedGroupIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val bookshelfGroups by viewModel.bookshelfGroups.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.commentPostedVersion) {
        if (uiState.commentPostedVersion > 0) showCommentSheet = false
    }

    var selectedTab by rememberSaveable(comicId) { mutableIntStateOf(0) }
    val visibleTabIds = remember(showSiteReactions) {
        if (!showSiteReactions) listOf(TAB_INFO, TAB_STAFF, TAB_CATALOG, TAB_RELATED)
        else listOf(TAB_INFO, TAB_STAFF, TAB_CATALOG, TAB_REVIEWS, TAB_RELATED)
    }
    val density = LocalDensity.current
    val tabSwipeThreshold = with(density) { 72.dp.toPx() }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val listState = rememberLazyListState()
    val chapterCatalogDescending by viewModel.chapterCatalogDescending.collectAsStateWithLifecycle()
    val catalogChapters = remember(chapters, chapterCatalogDescending) {
        chapters.inCatalogOrder(chapterCatalogDescending)
    }

    LaunchedEffect(selectedTab, visibleTabIds, comicId) {
        if (selectedTab !in visibleTabIds) {
            selectedTab = TAB_INFO
        } else if (selectedTab == TAB_REVIEWS) {
            viewModel.ensureCommentsLoaded()
        }
    }

    LaunchedEffect(showFavoriteSheet) {
        if (showFavoriteSheet) {
            checkedFavorite = true // Confirming an unopened favorite adds it; uncheck to remove it.
            checkedGroupIds = viewModel.bookshelfGroupIdsOfComic(displayComic.id)
        }
    }

    val transitionSource = remember { sourceBounds }
    var hasPlayedEnter by remember { mutableStateOf(false) }
    val transitionProgress = remember { Animatable(0f) }
    var coverTarget by remember { mutableStateOf<Rect?>(null) }
    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    val progress by remember { derivedStateOf { transitionProgress.value } }
    var isExiting by remember { mutableStateOf(false) }

    val showCover = transitionSource == null || (hasPlayedEnter && progress >= 0.999f && !isExiting)

    val startExit: () -> Unit = {
        if (!isExiting) {
            if (transitionSource == null) {
                onBack()
            } else {
                isExiting = true
                val start = coverTarget ?: coverTargetRect(density, statusBarTopPx)
                onStartExitFlight(displayComic, start, transitionSource)
                onBack()
            }
        }
    }

    LaunchedEffect(transitionSource, comicId) {
        if (transitionSource == null) {
            transitionProgress.snapTo(1f)
            hasPlayedEnter = true
        } else if (!hasPlayedEnter) {
            transitionProgress.snapTo(0f)
            transitionProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(ENTER_DURATION_MILLIS, easing = DetailTransitionEasing),
            )
            hasPlayedEnter = true
        }
    }

    BackHandler(
        enabled = !(showCommentSheet && showSiteReactions) && !showFavoriteSheet && !isExiting,
        onBack = startExit,
    )

    val isFirstItemVisible by remember {
        derivedStateOf { listState.firstVisibleItemIndex == 0 }
    }
    val isFirstItemScrolled by remember {
        derivedStateOf { listState.firstVisibleItemScrollOffset > 0 }
    }
    val titleAlpha by animateFloatAsState(
        targetValue = if (!isFirstItemVisible) 1f else 0f,
        label = "toolbarTitle",
    )
    val backgroundAlpha by animateFloatAsState(
        targetValue = if (!isFirstItemVisible || isFirstItemScrolled) 1f else 0f,
        label = "toolbarBackground",
    )

    val readFirstChapter: () -> Unit = {

        val resumeTarget = if (viewModel.autoResumeReading) {
            viewModel.latestReadingProgress()?.chapterId
        } else {
            null
        }
        val target = chapters.firstOrNull { it.id == resumeTarget } ?: chapters.firstOrNull()
        target?.let { onStartReading(comicId.toLong(), it.id) }
    }

    val coverRequestSize = density.run {
        val targetWidth = DetailLayout.CoverWidthDp.dp.toPx().roundToInt()
        IntSize(targetWidth * 2, (targetWidth * 8 / 3))
    }

    val detailAlpha by animateFloatAsState(
        targetValue = if (isExiting) 0f else 1f,
        animationSpec = tween(40),
        label = "detailExitAlpha",
    )
    Surface(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = detailAlpha },
        color = wallpaperPageColor(MaterialTheme.colorScheme.background),
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { rootBounds = it.boundsInWindow() },
            contentAlignment = Alignment.TopCenter,
        ) {
            val pageWidthPx = constraints.maxWidth.toFloat()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 940.dp)
                    .fillMaxHeight()
                    .mouseDragScroll(Orientation.Vertical, listState)
                    .pointerInput(selectedTab, visibleTabIds) {
                        var dragDistance = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragDistance = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                dragDistance += dragAmount
                                change.consume()
                            },
                            onDragEnd = {
                                if (abs(dragDistance) >= tabSwipeThreshold) {
                                    val index = visibleTabIds.indexOf(selectedTab).coerceAtLeast(0)
                                    val offset = if (dragDistance < 0f) 1 else -1
                                    selectedTab = visibleTabIds[(index + offset).coerceIn(visibleTabIds.indices)]
                                }
                            },
                        )
                    },
                state = listState,
                contentPadding = PaddingValues(
                    bottom = if (selectedTab == TAB_REVIEWS) 88.dp else 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                    item(key = "info") {
                        MangaInfoBox(
                            comic = displayComic,
                            showCover = showCover,
                            coverRequestSize = coverRequestSize,
                            topPadding = with(density) { statusBarTopPx.toDp() } + 64.dp + 16.dp,
                            onCoverBoundsChanged = { coverTarget = it },
                        )
                    }
                    item(key = "actions") {
                        MangaActionRow(
                            isFavorite = displayComic.isFavorite,
                            isLiked = displayComic.isLiked,
                            onFavoriteClick = { showFavoriteSheet = true },
                            onDownloadClick = if (!nativeReadingAvailable || chapters.isEmpty()) null else {
                                { checkedChapterIds = emptySet(); showDownloadSheet = true }
                            },
                            onToggleLike = if (showSiteReactions) viewModel::toggleLike else null,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    item(key = "tabs") {
                        PrimaryScrollableTabRow(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            selectedTabIndex = visibleTabIds.indexOf(selectedTab).coerceAtLeast(0),
                            edgePadding = 0.dp,
                        ) {
                            Tab(
                                selected = selectedTab == TAB_INFO,
                                onClick = { selectedTab = TAB_INFO },
                                text = { Text(stringResource(Res.string.detail_overview)) },
                            )
                            Tab(
                                selected = selectedTab == TAB_STAFF,
                                onClick = { selectedTab = TAB_STAFF },
                                text = { Text(stringResource(Res.string.detail_staff)) },
                            )
                            Tab(
                                selected = selectedTab == TAB_CATALOG,
                                onClick = { selectedTab = TAB_CATALOG },
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(stringResource(Res.string.detail_chapters))
                                        if (chapters.isNotEmpty()) {
                                            CountPill(count = chapters.size)
                                        }
                                    }
                                },
                            )
                            if (showSiteReactions) Tab(
                                selected = selectedTab == TAB_REVIEWS,
                                onClick = { selectedTab = TAB_REVIEWS },
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(stringResource(Res.string.detail_rating))
                                        if (displayComic.commentCount > 0) {
                                            CountPill(count = displayComic.commentCount)
                                        }
                                    }
                                },
                            )
                            Tab(
                                selected = selectedTab == TAB_RELATED,
                                onClick = { selectedTab = TAB_RELATED },
                                text = { Text(stringResource(Res.string.detail_related)) },
                            )
                        }
                    }

                    when {
                        uiState.isLoading -> item(key = "loading") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                DetailLoadingRow()
                            }
                        }
                        uiState.isError -> item(key = "error") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                DetailErrorRow(message = uiState.errorMsg, onRetry = viewModel::load)
                            }
                        }
                        selectedTab == TAB_INFO -> {
                            item(key = "description") {
                                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    ExpandableDescription(description = displayComic.description)
                                }
                            }
                            item(key = "tags") {
                                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    DetailSection(title = stringResource(Res.string.detail_tags)) {
                                        DetailTags(
                                            tags = displayComic.tagList,
                                            onTagClick = { raw -> onSearchTag(if (isNhentai) nhentaiTagQuery(raw) else raw) },
                                            tagLabel = { raw -> if (isNhentai) nhentaiTagLabel(raw) else raw },
                                        )
                                    }
                                }
                            }
                        }
                        selectedTab == TAB_STAFF -> {
                            item(key = "staff") {
                                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    StaffSection(comic = displayComic)
                                }
                            }
                        }
                        selectedTab == TAB_CATALOG -> {
                            if (!nativeReadingAvailable) {
                                item(key = "native-reading-unavailable") {
                                    EmptyHint("此来源已接入原生作品与章节目录，暂不支持原生章节阅读。")
                                }
                            }
                            if (catalogChapters.isEmpty()) {
                                item(key = "chapters-empty") {
                                    EmptyHint(if (onOpenOfficialReader != null) "此来源暂不支持原生阅读，阅读请使用官网。"
                                        else stringResource(Res.string.detail_no_chapters))
                                }
                            } else {
                                if (catalogChapters.size > 1) {
                                    item(key = "chapter-sort") {
                                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                                            ChapterOrderButton(chapterCatalogDescending) {
                                                viewModel.setChapterCatalogDescending(!chapterCatalogDescending)
                                            }
                                        }
                                    }
                                }
                                itemsIndexed(
                                    catalogChapters,
                                    key = { index, chapter -> "chapter-${chapter.id}:$index" },
                                ) { _, chapter ->
                                    ChapterRow(
                                        chapter = chapter,
                                        isUnread = chapter.id !in readChapterIds,
                                        enabled = nativeReadingAvailable,
                                        onClick = {
                                            onStartReading(comicId.toLong(), chapter.id)
                                        },
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                        selectedTab == TAB_RELATED -> item(key = "related") {
                            RelatedSection(
                                relatedComics = displayComic.relatedComics,
                                onComicClick = { related -> onOpenRelated(related.id) },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        selectedTab == TAB_REVIEWS && showSiteReactions -> {
                            commentsContent(
                                comments = uiState.comments,
                                isLoading = uiState.commentsLoading,
                                isError = uiState.commentsError,
                                errorMsg = uiState.commentsErrorMsg,
                                hasMore = uiState.commentsHasMore,
                                isLoggedIn = uiState.isLoggedIn,
                                onRequireLogin = onRequireLogin,
                                onRetry = { viewModel.loadComments(true) },
                                onLoadMore = { viewModel.loadComments(reset = false) },
                                onReply = { comment ->
                                    if (uiState.isLoggedIn) {
                                        viewModel.setReplyTarget(comment)
                                        showCommentSheet = true
                                    } else {
                                        onRequireLogin()
                                    }
                                },
                            )
                        }
                    }
            }

            MangaToolbar(
                title = displayComic.name,
                titleAlpha = titleAlpha,
                backgroundAlpha = backgroundAlpha,
                onBack = startExit,
                modifier = Modifier.align(Alignment.TopCenter),
            )

            AnimatedVisibility(
                visible = selectedTab == TAB_REVIEWS && showSiteReactions,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(120)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 16.dp,
                        bottom = if (chapters.isNotEmpty()) 88.dp else 16.dp,
                    ),
            ) {
                ExtendedFloatingActionButton(
                    onClick = {
                        if (uiState.isLoggedIn) {
                            showCommentSheet = true
                        } else {
                            onRequireLogin()
                        }
                    },
                    icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    text = { Text(stringResource(Res.string.detail_comments)) },
                )
            }

            AnimatedVisibility(
                visible = nativeReadingAvailable && (chapters.isNotEmpty() || (onOpenOfficialReader != null && !uiState.isLoading && !uiState.isError)),
                enter = fadeIn(tween(150)) + slideInVertically(initialOffsetY = { it / 2 }),
                exit = fadeOut(tween(120)) + slideOutVertically(targetOffsetY = { it / 2 }),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 16.dp,
                        bottom = 16.dp,
                    ),
            ) {
                ExtendedFloatingActionButton(
                    onClick = if (chapters.isNotEmpty()) readFirstChapter else onOpenOfficialReader ?: {},
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                        )
                    },
                    text = { Text(if (chapters.isEmpty()) "打开官网阅读" else stringResource(Res.string.detail_start_reading)) },
                )
            }

            if (transitionSource != null) {
                val target = coverTarget ?: coverTargetRect(
                    density = density,
                    statusBarTopPx = statusBarTopPx,
                )
                val currentBounds = curvedCoverBounds(
                    start = transitionSource,
                    end = target,
                    progress = progress,
                    maxBend = pageWidthPx * 0.26f,
                )

                val originX = rootBounds?.left ?: 0f
                val originY = rootBounds?.top ?: 0f
                val targetWidth = target.width.coerceAtLeast(1f)
                val targetHeight = target.height.coerceAtLeast(1f)
                ComicCover(
                    comic = displayComic,
                    requestSize = coverRequestSize,
                    modifier = Modifier
                        .zIndex(3f)
                        .offset {
                            IntOffset(
                                x = (target.left - originX).roundToInt(),
                                y = (target.top - originY).roundToInt(),
                            )
                        }
                        .size(
                            width = with(density) { targetWidth.toDp() },
                            height = with(density) { targetHeight.toDp() },
                        )
                        .graphicsLayer {
                            translationX = currentBounds.left - target.left
                            translationY = currentBounds.top - target.top
                            scaleX = currentBounds.width / targetWidth
                            scaleY = currentBounds.height / targetHeight

                            alpha = if (showCover || isExiting) 0f else 1f
                        },
                )
            }
        }
    }

    ChecklistSheet(
            visible = showFavoriteSheet,
            onDismiss = { showFavoriteSheet = it },
            title = stringResource(Res.string.detail_collect_to_group),
            items = buildList {
                add(
                    ChecklistItem(
                        key = "default",
                        title = stringResource(Res.string.detail_favorited),
                        subtitle = if (checkedFavorite) stringResource(Res.string.detail_favorited) else stringResource(Res.string.detail_not_favorited),
                        checked = checkedFavorite,
                        onClick = { checkedFavorite = !checkedFavorite },
                    ),
                )
                bookshelfGroups.forEach { group ->
                    add(
                        ChecklistItem(
                            key = group.id,
                            title = group.name,
                            checked = group.id in checkedGroupIds,
                            onClick = {
                                checkedGroupIds =
                                    if (group.id in checkedGroupIds) checkedGroupIds - group.id
                                    else checkedGroupIds + group.id
                            },
                        ),
                    )
                }
            },
            onConfirm = {
                viewModel.applyGroupSelection(displayComic, checkedFavorite, checkedGroupIds)
                showFavoriteSheet = false
            },
        )

    val downloadSubmittedMessage = stringResource(Res.string.download_task_submitted)
    val toastHost = LocalToastHost.current
    val allChecked = chapters.isNotEmpty() && chapters.all { it.id in checkedChapterIds }
    val canShowDownloads = showDownloadSheet && nativeReadingAvailable && chapters.isNotEmpty()
    ChecklistSheet(
            visible = canShowDownloads,
            onDismiss = { showDownloadSheet = it },
            title = stringResource(Res.string.detail_download_chapters),
            items = if (!canShowDownloads) emptyList() else buildList {

                add(
                    ChecklistItem(
                        key = "download-select-all",
                        title = stringResource(Res.string.detail_download_select_all),
                        subtitle = stringResource(
                            Res.string.detail_download_selected_count_format,
                            checkedChapterIds.size,
                            chapters.size,
                        ),
                        checked = allChecked,
                        onClick = {
                            checkedChapterIds = if (allChecked) {
                                emptySet()
                            } else {
                                chapters.mapTo(HashSet()) { it.id }
                            }
                        },
                    ),
                )
                chapters.forEach { chapter ->
                    add(
                        ChecklistItem(
                            key = chapter.id,
                            title = chapter.title,
                            subtitle = if (chapter.id > 0) "JM${chapter.id}" else null,
                            checked = chapter.id in checkedChapterIds,
                            onClick = {
                                checkedChapterIds =
                                    if (chapter.id in checkedChapterIds) {
                                        checkedChapterIds - chapter.id
                                    } else {
                                        checkedChapterIds + chapter.id
                                    }
                            },
                        ),
                    )
                }
            },
            onConfirm = {
                val selected = chapters.filter { it.id in checkedChapterIds }
                if (selected.isNotEmpty()) {
                    viewModel.submitDownload(displayComic, selected)
                    scope.launch {
                        toastHost.showToast(
                            message = downloadSubmittedMessage,
                            icon = Icons.Outlined.Download,
                        )
                    }
                }
                showDownloadSheet = false
            },
        )

    if (showCommentSheet && showSiteReactions) {
        CommentComposerSheet(
            isLoggedIn = uiState.isLoggedIn,
            input = uiState.commentInput,
            replyTarget = uiState.replyTarget,
            posting = uiState.postingComment,
            error = uiState.commentError,
            onInputChange = viewModel::onCommentInputChange,
            onSend = viewModel::postComment,
            onDismissReply = { viewModel.setReplyTarget(null) },
            onRequireLogin = onRequireLogin,
            onDismiss = {
                if (!uiState.postingComment) {
                    showCommentSheet = false
                    viewModel.setReplyTarget(null)
                }
            },
        )
    }
}

@Composable
private fun DetailLoadingWhole(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(wallpaperPageColor(MaterialTheme.colorScheme.background)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ContainedLoading()
            TextButton(onClick = onBack) { Text(stringResource(Res.string.common_back)) }
        }
    }
}

@Composable
private fun DetailFailureWhole(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(wallpaperPageColor(MaterialTheme.colorScheme.background))
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = message,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onBack) { Text(stringResource(Res.string.common_back)) }
                TextButton(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
            }
        }
    }
}

@Composable
private fun MangaToolbar(
    title: String,
    titleAlpha: Float,
    backgroundAlpha: Float,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = backgroundAlpha),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
                .drawHorizontalStroke(enabled = backgroundAlpha > 0.5f)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(Res.string.common_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .alpha(titleAlpha),
            )
        }
    }
}

@Composable
private fun MangaInfoBox(
    comic: JmComic,
    showCover: Boolean,
    coverRequestSize: IntSize,
    topPadding: Dp,
    onCoverBoundsChanged: (Rect) -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth()) {

        if (showCover && comic.coverUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = comicCoverModel(comic),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .blur(4.dp)
                    .alpha(0.2f),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, MaterialTheme.colorScheme.background),
                    ),
                ),
        )

        Row(
            modifier = Modifier.padding(
                start = 16.dp,
                top = topPadding + 16.dp,
                end = 16.dp,
                bottom = 8.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(DetailCoverWidth)
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(8.dp))

                    .then(
                        if (showCover) {
                            Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        } else {
                            Modifier
                        },
                    )
                    .onGloballyPositioned { coordinates ->

                        onCoverBoundsChanged(coordinates.boundsInWindow())
                    },
            ) {
                if (showCover) {
                    ComicCover(
                        comic = comic,
                        requestSize = coverRequestSize,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = comic.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                InfoRow(
                    icon = Icons.Filled.PersonOutline,
                    text = comic.authorList.joinToString("、").ifBlank { stringResource(Res.string.comic_unknown_author) },
                )
                InfoRow(
                    icon = Icons.Outlined.Schedule,
                    text = stringResource(Res.string.detail_updated_format, formatEpochDate(comic.updateAt)),
                )
                InfoRow(
                    icon = Icons.Outlined.Info,
                    text = if (comic.id < 0) {
                        val sourceName = ComicSources.forComicId(comic.id).title
                        val galleryId = nhentaiGalleryId(comic.id.toLong())
                        if (galleryId != null) "$sourceName · #$galleryId"
                        else "$sourceName · ${wnacgAlbumId(comic.id.toLong()) ?: -comic.id}"
                    } else {
                        stringResource(Res.string.detail_created_format, comic.id, formatEpochDate(comic.createdAt))
                    },
                )
            }
        }
    }
}

@Composable
private fun InfoRow(
    icon: ImageVector,
    text: String,
) {
    Row(
        modifier = Modifier.alpha(0.7f),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MangaActionRow(
    isFavorite: Boolean,
    isLiked: Boolean,
    onFavoriteClick: () -> Unit,
    onDownloadClick: (() -> Unit)?,
    onToggleLike: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth()) {
        MangaActionButton(
            title = if (isFavorite) stringResource(Res.string.detail_favorited) else stringResource(Res.string.detail_favorite),
            icon = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            color = if (isFavorite) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            },
            onClick = onFavoriteClick,
        )
        if (onDownloadClick != null) MangaActionButton(
            title = stringResource(Res.string.detail_download),
            icon = Icons.Outlined.Download,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            onClick = onDownloadClick,
        )
        if (onToggleLike != null) MangaActionButton(
            title = if (isLiked) stringResource(Res.string.detail_liked) else stringResource(Res.string.detail_like),
            icon = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
            color = if (isLiked) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            },
            onClick = onToggleLike,
        )
    }
}

@Composable
private fun RowScope.MangaActionButton(
    title: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.weight(1f),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                color = color,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CountPill(count: Int) {
    Box(
        modifier = Modifier
            .background(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun ExpandableDescription(description: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val text = description.ifBlank { stringResource(Res.string.detail_no_overview) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(Res.string.detail_overview_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.animateContentSize(),
        )
        if (text.length > 60) {
            TextButton(
                onClick = { expanded = !expanded },
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(if (expanded) stringResource(Res.string.detail_collapse) else stringResource(Res.string.detail_expand))
                Icon(
                    imageVector = Icons.Outlined.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(if (expanded) 180f else 0f),
                )
            }
        }
    }
}

@Composable
private fun DetailSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        content()
    }
}

@Composable
private fun StaffSection(comic: JmComic) {
    val hasAny = comic.uploader.isNotBlank() ||
        comic.workList.isNotEmpty() ||
        comic.roleList.isNotEmpty() ||
        comic.authorList.isNotEmpty()
    if (!hasAny) {
        EmptyHint(stringResource(Res.string.detail_no_staff))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (comic.uploader.isNotBlank()) {
            StaffItem(title = stringResource(Res.string.detail_uploader), tags = listOf(comic.uploader))
        }
        if (comic.workList.isNotEmpty()) {
            StaffItem(title = stringResource(Res.string.detail_works), tags = comic.workList)
        }
        if (comic.roleList.isNotEmpty()) {
            StaffItem(title = stringResource(Res.string.detail_characters), tags = comic.roleList)
        }
        if (comic.authorList.isNotEmpty()) {
            StaffItem(title = stringResource(Res.string.detail_author), tags = comic.authorList)
        }
    }
}

@Composable
private fun StaffItem(title: String, tags: List<String>) {
    DetailSection(title = title) {
        DetailTags(tags = tags)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailTags(
    tags: List<String>,
    onTagClick: (String) -> Unit = {},
    tagLabel: (String) -> String = { it },
) {
    if (tags.isEmpty()) {
        Text(
            text = stringResource(Res.string.detail_no_tags),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            AssistChip(
                onClick = { onTagClick(tag) },
                label = { Text(tagLabel(tag)) },
            )
        }
    }
}

@Composable
private fun RelatedSection(
    relatedComics: List<RelatedComic>,
    onComicClick: (RelatedComic) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (relatedComics.isEmpty()) {
            EmptyHint(stringResource(Res.string.detail_no_related_comics))
        } else {
            relatedComics.forEach { related ->
                RelatedComicCard(
                    related = related,
                    onClick = { onComicClick(related) },
                )
            }
        }
    }
}

@Composable
private fun RelatedComicCard(
    related: RelatedComic,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            if (related.coverUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = comicCoverModel(JmComic(id = related.id, name = related.name, coverUrl = related.coverUrl)),
                    contentDescription = related.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = related.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (related.author.isNotBlank()) {
                Text(
                    text = related.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = ComicSources.displayReference(related.id),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = stringResource(Res.string.detail_view_format, related.name),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@Composable
private fun ChapterRow(
    chapter: ComicChapter,
    isUnread: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {

        Box(
            modifier = Modifier.size(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isUnread) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = chapter.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (chapter.id > 0) {
                Text(
                    text = "JM${chapter.id}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun LazyListScope.commentsContent(
    comments: List<Comment>,
    isLoading: Boolean,
    isError: Boolean,
    errorMsg: String,
    hasMore: Boolean,
    isLoggedIn: Boolean,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onRequireLogin: () -> Unit,
    onReply: (Comment) -> Unit,
) {
    when {
        isLoading && comments.isEmpty() -> item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(140.dp),
                contentAlignment = Alignment.Center,
            ) {
                ContainedLoading()
            }
        }
        isError && comments.isEmpty() -> item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = errorMsg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = onRetry) {
                    Text(stringResource(Res.string.common_retry))
                }
            }
        }
        comments.isEmpty() -> item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.detail_no_reviews),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        else -> {
            itemsIndexed(comments, key = { _, comment -> "comment-${comment.id}" }) { _, comment ->
                CommentItem(
                    comment = comment,
                    isLoggedIn = isLoggedIn,
                    onRequireLogin = onRequireLogin,
                    onReply = onReply,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item(key = "load-more") {
                if (hasMore) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isLoading) {
                            ContainedLoading()
                        } else {
                            TextButton(onClick = onLoadMore) {
                                Text(stringResource(Res.string.detail_load_more_reviews))
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.detail_no_more_reviews),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentItem(
    comment: Comment,
    isLoggedIn: Boolean,
    onRequireLogin: () -> Unit,
    onReply: (Comment) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showReplies by remember(comment.id) { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        CommentRow(
            comment = comment,
            isReply = false,
            isLoggedIn = isLoggedIn,
            onRequireLogin = onRequireLogin,
            onReply = onReply,

            onViewReplies = if (comment.replys.isNotEmpty()) {
                { showReplies = true }
            } else null,
        )
    }
    if (showReplies) {
        CommentRepliesSheet(
            comment = comment,
            isLoggedIn = isLoggedIn,
            onRequireLogin = onRequireLogin,
            onReply = onReply,
            onDismiss = { showReplies = false },
        )
    }
}

@Composable
private fun CommentRow(
    comment: Comment,
    isReply: Boolean,
    isLoggedIn: Boolean,
    onRequireLogin: () -> Unit,
    onReply: (Comment) -> Unit,
    onViewReplies: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CommentAvatar(
                avatar = comment.avatar,
                nickname = comment.nickname,
                size = if (isReply) 34.dp else 40.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = comment.nickname,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (comment.spoiler) {
                        AssistChip(
                            onClick = {},
                            label = { Text(stringResource(Res.string.detail_spoiler)) },
                        )
                    }
                }
                Text(
                    text = comment.time,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Text(
            text = comment.content.ifBlank { stringResource(Res.string.detail_content_deleted) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(end = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ThumbUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "${comment.likeCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onViewReplies != null) {
                TextButton(
                    onClick = onViewReplies,
                    contentPadding = PaddingValues(horizontal = 6.dp),
                ) {
                    Text(stringResource(Res.string.detail_view_replies), style = MaterialTheme.typography.labelSmall)
                }
            }
            TextButton(
                onClick = {
                    if (isLoggedIn) onReply(comment) else onRequireLogin()
                },
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) {
                Text(stringResource(Res.string.detail_reply), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentRepliesSheet(
    comment: Comment,
    isLoggedIn: Boolean,
    onRequireLogin: () -> Unit,
    onReply: (Comment) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Text(
                text = stringResource(Res.string.detail_replies_count_format, comment.replys.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(comment.replys, key = { it.id }) { reply ->
                    CommentRow(
                        comment = reply,
                        isReply = true,
                        isLoggedIn = isLoggedIn,
                        onRequireLogin = onRequireLogin,
                        onReply = onReply,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentAvatar(
    avatar: String,
    nickname: String,
    size: Dp,
) {
    if (avatar.isNotBlank()) {
        SubcomposeAsyncImage(
            model = avatar,
            contentDescription = stringResource(Res.string.detail_avatar_format, nickname),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
            loading = {
                Box(
                    modifier = Modifier.size(size),
                    contentAlignment = Alignment.Center,
                ) {
                    ContainedLoading()
                }
            },
            error = {
                AvatarFallback(nickname = nickname, size = size)
            },
        )
    } else {
        AvatarFallback(nickname = nickname, size = size)
    }
}

@Composable
private fun AvatarFallback(nickname: String, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = nickname.take(1).ifBlank { "?" },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentComposerSheet(
    isLoggedIn: Boolean,
    input: String,
    replyTarget: Comment?,
    posting: Boolean,
    error: String?,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onDismissReply: () -> Unit,
    onRequireLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (replyTarget == null) stringResource(Res.string.detail_post_comment) else stringResource(Res.string.detail_reply_comment),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, enabled = !posting) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.common_close))
                }
            }
            replyTarget?.let { target ->
                Text(
                    text = stringResource(Res.string.detail_reply_to_format, target.nickname),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                placeholder = { Text(if (isLoggedIn) stringResource(Res.string.detail_comment_placeholder) else stringResource(Res.string.detail_login_comment_hint)) },
                enabled = isLoggedIn && !posting,
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isLoggedIn) {
                    TextButton(onClick = onRequireLogin) { Text(stringResource(Res.string.common_go_login)) }
                }
                if (replyTarget != null) {
                    TextButton(onClick = onDismissReply, enabled = !posting) { Text(stringResource(Res.string.detail_cancel_reply)) }
                }
                FilledIconButton(
                    onClick = onSend,
                    enabled = isLoggedIn && input.isNotBlank() && !posting,
                ) {
                    if (posting) {
                        ContainedLoading()
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(Res.string.detail_send))
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailLoadingRow() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp),
        contentAlignment = Alignment.Center,
    ) {
        ContainedLoading()
    }
}

@Composable
private fun DetailErrorRow(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(Res.string.common_retry))
        }
    }
}

private fun coverTargetRect(
    density: Density,
    statusBarTopPx: Int,
): Rect {
    val left = with(density) { DetailLayout.HorizontalPaddingDp.dp.toPx() }

    val top = with(density) {
        (DetailLayout.TitleRowHeightDp + DetailLayout.CoverRowTopPaddingDp + 16f).dp.toPx()
    } + statusBarTopPx
    val width = with(density) { DetailLayout.CoverWidthDp.dp.toPx() }
    val height = with(density) { DetailLayout.CoverHeightDp.dp.toPx() }
    return Rect(left, top, left + width, top + height)
}

@Composable
private fun formatEpochDate(epochSeconds: Long): String {
    if (epochSeconds <= 0) return stringResource(Res.string.detail_unknown)
    var z = epochSeconds / 86_400 + 719_468
    val era = (if (z >= 0) z else z - 146_096) / 146_097
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    val year = if (m <= 2) y + 1 else y
    return "${year.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}
