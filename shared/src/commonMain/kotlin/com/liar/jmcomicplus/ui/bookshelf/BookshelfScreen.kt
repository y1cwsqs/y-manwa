package com.liar.jmcomicplus.ui.bookshelf

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.download.DownloadedSnapshot
import com.liar.jmcomicplus.data.model.BookshelfGroup
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.bookshelf_add_group
import com.liar.jmcomicplus.generated.resources.bookshelf_copy_title
import com.liar.jmcomicplus.generated.resources.bookshelf_empty_favorites
import com.liar.jmcomicplus.generated.resources.bookshelf_group_empty
import com.liar.jmcomicplus.generated.resources.bookshelf_group_manager
import com.liar.jmcomicplus.generated.resources.bookshelf_more
import com.liar.jmcomicplus.generated.resources.bookshelf_remove
import com.liar.jmcomicplus.generated.resources.bookshelf_remove_favorites
import com.liar.jmcomicplus.generated.resources.bookshelf_remove_selected_format
import com.liar.jmcomicplus.generated.resources.bookshelf_select_all
import com.liar.jmcomicplus.generated.resources.bookshelf_selected_count_format
import com.liar.jmcomicplus.generated.resources.bookshelf_title_copied
import com.liar.jmcomicplus.generated.resources.common_cancel
import com.liar.jmcomicplus.generated.resources.common_close
import com.liar.jmcomicplus.generated.resources.common_delete
import com.liar.jmcomicplus.generated.resources.common_retry
import com.liar.jmcomicplus.generated.resources.common_selected
import com.liar.jmcomicplus.generated.resources.download_pause_all
import com.liar.jmcomicplus.generated.resources.download_resume_all
import com.liar.jmcomicplus.generated.resources.group_editor_edit
import com.liar.jmcomicplus.generated.resources.nav_bookshelf
import com.liar.jmcomicplus.generated.resources.nav_download
import com.liar.jmcomicplus.generated.resources.nav_favorites
import com.liar.jmcomicplus.ui.adaptive.comicGridCells
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.download.DownloadRemovalFeedback
import com.liar.jmcomicplus.ui.download.DownloadViewModel
import com.liar.jmcomicplus.ui.navigation.contentSourceName
import com.liar.jmcomicplus.ui.navigation.isOfficialWebSource
import com.liar.jmcomicplus.ui.platform.rememberCopyPlainText
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor
import com.liar.jmcomicplus.ui.widget.enhanced.EnhancedTopAppBar
import com.liar.jmcomicplus.ui.widget.other.LocalToastHost
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal enum class BookshelfTab { Favorites, History, Downloads }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun BookshelfScreen(
    tab: BookshelfTab,
    onTabChange: (BookshelfTab) -> Unit,
    isVisible: Boolean,
    activeSource: String,
    onComicClick: (JmComic, Rect?) -> Unit,
    onReadDownloadedChapter: (Int, Long) -> Unit,
    onOpenGroupEditor: (Long?) -> Unit,
    viewModel: BookshelfViewModel = viewModel { BookshelfViewModel(AppContainer.repository) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val account = uiState.account
    val showFavorites = tab == BookshelfTab.Favorites
    val matchesSource = uiState.favoritesSource == activeSource
    val isJmFavorites = showFavorites && matchesSource && activeSource == ComicSources.JM
    val isWnacgFavorites = showFavorites && matchesSource && activeSource == ComicSources.WNACG
    var showWnacgShelf by remember(isVisible, isWnacgFavorites) { mutableStateOf(false) }
    val comics = when {
        !showFavorites -> uiState.history
        matchesSource -> uiState.favorites
        else -> emptyList()
    }
    val refresh = if (isJmFavorites) uiState.favoritesRefresh else FavoritesRefresh.Idle
    val activeGroup = uiState.groups.firstOrNull { matchesSource && it.id == uiState.selectedGroupId }
    val editSource = activeSource.takeIf { showFavorites }
    val sourceName = contentSourceName(activeSource)
    var editMode by remember(tab, isVisible, account, editSource, activeGroup?.id) { mutableStateOf(false) }
    var selectedIds by remember(tab, isVisible, account, editSource, activeGroup?.id) { mutableStateOf<Set<Int>>(emptySet()) }
    var pendingRemove by remember(tab, isVisible, account, editSource, activeGroup?.id) { mutableStateOf<Set<Int>?>(null) }
    var pendingClear by remember(tab, isVisible, account) { mutableStateOf(false) }
    var historyShelfView by rememberSaveable { mutableStateOf(true) }
    val haptics = LocalHapticFeedback.current
    val copyPlainText = rememberCopyPlainText()
    val copyTitleLabel = stringResource(Res.string.bookshelf_copy_title)
    val titleCopied = stringResource(Res.string.bookshelf_title_copied)
    val toastHost = LocalToastHost.current
    val scope = rememberCoroutineScope()

    fun copyTitle(title: String) {
        if (title.isNotBlank() && copyPlainText(title)) scope.launch { toastHost.showToast(titleCopied) }
    }

    LaunchedEffect(isVisible, isJmFavorites, account.isJmLoggedIn, account.jmAccountId) {
        if (isVisible && isJmFavorites && account.isJmLoggedIn) viewModel.refreshFavorites()
    }

    val downloadViewModel: DownloadViewModel = viewModel { DownloadViewModel() }
    val downloadTasks by downloadViewModel.tasks.collectAsStateWithLifecycle()
    val downloadUiState by downloadViewModel.uiState.collectAsStateWithLifecycle()
    var pendingDownloadRemoval by remember(isVisible, tab) { mutableStateOf<DownloadedSnapshot?>(null) }
    DownloadRemovalFeedback(downloadViewModel)
    LaunchedEffect(isVisible, tab) {
        if (isVisible && tab == BookshelfTab.Downloads) downloadViewModel.refreshDownloaded()
    }

    fun exitEditMode() {
        editMode = false
        selectedIds = emptySet()
    }

    fun toggleSelect(comicId: Int) {
        selectedIds = if (comicId in selectedIds) selectedIds - comicId else selectedIds + comicId
    }

    fun onCardClick(comic: JmComic, bounds: Rect?) {
        if (editMode) toggleSelect(comic.id) else onComicClick(comic, bounds)
    }

    fun onCardLongPress(comic: JmComic) {
        if (!editMode) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            editMode = true
        }
        toggleSelect(comic.id)
    }

    val visibleIds = remember(comics) { comics.mapTo(HashSet()) { it.id } }
    val visibleSelection = remember(selectedIds, visibleIds) { selectedIds.intersect(visibleIds) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = wallpaperPageColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                EnhancedTopAppBar(
                    title = {
                        Text(
                            text = if (editMode) {
                                stringResource(Res.string.bookshelf_selected_count_format, visibleSelection.size)
                            } else if (isWnacgFavorites) {
                                "$sourceName · 本地收藏"
                            } else if (showFavorites) {
                                "$sourceName · 收藏"
                            } else {
                                stringResource(Res.string.nav_bookshelf)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        when {
                            tab == BookshelfTab.Downloads -> {
                                IconButton(onClick = { AppContainer.downloadEngine.pauseAll() }) {
                                    Icon(Icons.Filled.Pause, contentDescription = stringResource(Res.string.download_pause_all))
                                }
                                IconButton(onClick = { AppContainer.downloadEngine.resumeAll() }) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(Res.string.download_resume_all))
                                }
                            }
                            editMode -> {
                                IconButton(
                                    onClick = { selectedIds = if (visibleSelection == visibleIds) emptySet() else visibleIds },
                                    enabled = visibleIds.isNotEmpty(),
                                ) {
                                    Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(Res.string.bookshelf_select_all))
                                }
                                IconButton(onClick = { pendingRemove = visibleSelection }, enabled = visibleSelection.isNotEmpty()) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = stringResource(if (showFavorites) Res.string.bookshelf_remove_favorites else Res.string.common_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                                IconButton(onClick = ::exitEditMode) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.common_close))
                                }
                            }
                            showFavorites -> {
                                if (isWnacgFavorites) {
                                    IconButton(onClick = { showWnacgShelf = true }) {
                                        Icon(Icons.Filled.Refresh, contentDescription = "打开绅士漫画官网收藏")
                                    }
                                }
                                if (isJmFavorites && account.isJmLoggedIn) {
                                    IconButton(
                                        onClick = viewModel::refreshFavorites,
                                        enabled = uiState.favoritesRefresh != FavoritesRefresh.Refreshing,
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = "同步禁漫收藏")
                                    }
                                }
                                FavoritesGroupMenu(
                                    groups = uiState.groups,
                                    activeGroup = activeGroup,
                                    onSelect = viewModel::selectGroup,
                                    onOpenEditor = onOpenGroupEditor,
                                )
                            }
                            else -> {
                                IconButton(onClick = { historyShelfView = !historyShelfView }) {
                                    Icon(
                                        imageVector = if (historyShelfView) Icons.Outlined.ViewModule else Icons.Outlined.ViewCarousel,
                                        contentDescription = if (historyShelfView) "切换网格视图" else "切换书架视图",
                                    )
                                }
                                HistoryMenu(onClearHistory = { pendingClear = true })
                            }
                        }
                    },
                )
                PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                    BookshelfTab.entries.forEach { candidate ->
                        Tab(
                            selected = tab == candidate,
                            onClick = { onTabChange(candidate) },
                            text = {
                                Text(
                                    text = when (candidate) {
                                        BookshelfTab.Favorites -> stringResource(Res.string.nav_favorites)
                                        BookshelfTab.History -> "历史"
                                        BookshelfTab.Downloads -> stringResource(Res.string.nav_download)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            if (showFavorites) {
                when (refresh) {
                    FavoritesRefresh.Refreshing -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    is FavoritesRefresh.Failed -> if (comics.isNotEmpty() || activeGroup != null) Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = refresh.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::refreshFavorites) {
                            Text(stringResource(Res.string.common_retry))
                        }
                    }
                    FavoritesRefresh.Idle -> Unit
                }
                if (activeGroup != null) {
                    Text(
                        text = activeGroup.name,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp, top = 10.dp),
                    )
                }
            }
            when {
                tab == BookshelfTab.Downloads -> DownloadTabContent(
                    tasks = downloadTasks,
                    downloaded = downloadUiState.downloaded,
                    modifier = Modifier.fillMaxSize(),
                    onComicClick = { comic, chapterId -> onReadDownloadedChapter(comic.id, chapterId) },
                    copyTitleLabel = copyTitleLabel,
                    onCopyTitle = ::copyTitle,
                    canRemoveDownloaded = !downloadUiState.removing,
                    onRemoveDownloaded = { comic ->
                        pendingDownloadRemoval = downloadUiState.removalRequest(setOf(comic.comicId))
                    },
                )
                comics.isEmpty() && activeGroup == null && refresh is FavoritesRefresh.Failed -> EmptyState(
                    icon = Icons.Filled.Favorite,
                    title = "暂时未能读取禁漫收藏",
                    subtitle = refresh.message,
                    action = { TextButton(onClick = viewModel::refreshFavorites) { Text(stringResource(Res.string.common_retry)) } },
                )
                comics.isEmpty() && activeGroup == null && refresh == FavoritesRefresh.Refreshing -> Box(
                    Modifier.fillMaxSize(), contentAlignment = Alignment.Center,
                ) { Text("正在读取禁漫官网收藏…") }
                comics.isEmpty() && showFavorites -> EmptyState(
                    icon = Icons.Filled.Favorite,
                    title = stringResource(if (activeGroup == null) Res.string.bookshelf_empty_favorites else Res.string.bookshelf_group_empty),
                    subtitle = when {
                        isOfficialWebSource(activeSource) -> "本来源未接入本地收藏，请在官网查看。"
                        activeGroup != null -> "可在漫画详情页将已收藏的作品加入分组"
                        isWnacgFavorites -> "这里是本地收藏。已经在绅士漫画官网收藏的作品，请查看「官网收藏」。"
                        else -> "这里只显示 $sourceName 的收藏。到首页切换内容源可查看其他收藏。"
                    },
                    modifier = Modifier.fillMaxSize(),
                    action = if (isWnacgFavorites && activeGroup == null) {
                        { TextButton(onClick = { showWnacgShelf = true }) { Text("查看官网收藏") } }
                    } else null,
                )
                comics.isEmpty() -> EmptyState(
                    icon = Icons.Outlined.AutoStories,
                    title = "暂无历史记录",
                    subtitle = "看过的漫画会按最近观看顺序出现在这里",
                    modifier = Modifier.fillMaxSize(),
                )
                tab == BookshelfTab.History && historyShelfView -> ArchiveShelf(
                    comics = comics,
                    editMode = editMode,
                    selectedIds = visibleSelection,
                    hasUpdateIds = emptySet(),
                    onComicClick = ::onCardClick,
                    onLongPress = ::onCardLongPress,
                    copyTitleLabel = copyTitleLabel,
                    onCopyTitle = ::copyTitle,
                    modifier = Modifier.fillMaxSize(),
                    stateKey = "history",
                )
                else -> key(tab, account, editSource, activeGroup?.id) {
                    BookshelfGrid(
                        comics = comics,
                        showSource = showFavorites,
                        editMode = editMode,
                        selectedIds = visibleSelection,
                        onComicClick = ::onCardClick,
                        onLongPress = ::onCardLongPress,
                        copyTitleLabel = copyTitleLabel,
                        onCopyTitle = ::copyTitle,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    BackHandler(enabled = isVisible && editMode, onBack = ::exitEditMode)

    if (isVisible && isWnacgFavorites && showWnacgShelf) {
        WnacgOfficialShelfDialog(
            onClose = { showWnacgShelf = false },
            onComicClick = { comic ->
                showWnacgShelf = false
                onComicClick(comic, null)
            },
        )
    }

    pendingDownloadRemoval?.let { request ->
        val comic = request.comics.single()
        AlertDialog(
            onDismissRequest = { pendingDownloadRemoval = null },
            title = { Text("删除已下载章节") },
            text = {
                Text("删除本机《${comic.name}》的 ${comic.chapters.size} 个已下载章节？不会移除收藏或中断下载任务，删除后可以重新下载。")
            },
            confirmButton = {
                TextButton(
                    enabled = !downloadUiState.removing,
                    onClick = {
                        pendingDownloadRemoval = null
                        downloadViewModel.removeDownloaded(request)
                    },
                ) {
                    Text(stringResource(Res.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDownloadRemoval = null }) { Text(stringResource(Res.string.common_cancel)) }
            },
        )
    }

    pendingRemove?.let { ids ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = {
                Text(if (showFavorites) stringResource(Res.string.bookshelf_remove_favorites) else "删除所选历史")
            },
            text = {
                Text(
                    if (showFavorites) stringResource(Res.string.bookshelf_remove_selected_format, ids.size)
                    else "从历史记录中删除选中的 ${ids.size} 条记录？",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (showFavorites) viewModel.removeFavorites(account, activeSource, ids) else viewModel.removeHistory(account, ids)
                        pendingRemove = null
                        exitEditMode()
                    },
                ) {
                    Text(
                        stringResource(if (showFavorites) Res.string.bookshelf_remove else Res.string.common_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) { Text(stringResource(Res.string.common_cancel)) }
            },
        )
    }

    if (pendingClear) {
        AlertDialog(
            onDismissRequest = { pendingClear = false },
            title = { Text("清空全部历史") },
            text = { Text("将删除全部 ${uiState.history.size} 条历史记录，确定清空？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearHistory(account)
                        pendingClear = false
                        exitEditMode()
                    },
                ) {
                    Text(stringResource(Res.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClear = false }) { Text(stringResource(Res.string.common_cancel)) }
            },
        )
    }
}

@Composable
private fun FavoritesGroupMenu(
    groups: List<BookshelfGroup>,
    activeGroup: BookshelfGroup?,
    onSelect: (Long?) -> Unit,
    onOpenEditor: (Long?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = stringResource(Res.string.bookshelf_group_manager))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("当前来源的全部收藏") },
                trailingIcon = if (activeGroup == null) {
                    { Icon(Icons.Filled.Check, contentDescription = stringResource(Res.string.common_selected)) }
                } else null,
                onClick = { expanded = false; onSelect(null) },
            )
            groups.forEach { group ->
                DropdownMenuItem(
                    text = { Text(group.name) },
                    trailingIcon = if (activeGroup?.id == group.id) {
                        { Icon(Icons.Filled.Check, contentDescription = stringResource(Res.string.common_selected)) }
                    } else null,
                    onClick = { expanded = false; onSelect(group.id) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.bookshelf_add_group)) },
                onClick = { expanded = false; onOpenEditor(null) },
            )
            if (activeGroup != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.group_editor_edit)) },
                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                    onClick = { expanded = false; onOpenEditor(activeGroup.id) },
                )
            }
        }
    }
}

@Composable
private fun HistoryMenu(onClearHistory: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.bookshelf_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("清空历史") },
                onClick = { expanded = false; onClearHistory() },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookshelfGrid(
    comics: List<JmComic>,
    showSource: Boolean,
    editMode: Boolean,
    selectedIds: Set<Int>,
    onComicClick: (JmComic, Rect?) -> Unit,
    onLongPress: ((JmComic) -> Unit)?,
    copyTitleLabel: String,
    onCopyTitle: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val gridState = rememberLazyGridState()
        LazyVerticalGrid(
            columns = comicGridCells(),
            state = gridState,
            modifier = Modifier.fillMaxSize().mouseDragScroll(Orientation.Vertical, gridState),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(comics, key = { it.id }) { comic ->
                val selected = comic.id in selectedIds
                ComicCard(
                    comic = comic,
                    onClick = onComicClick,
                    onLongClick = onLongPress?.let { press -> { press(comic) } },
                    onTitleLongClick = if (editMode) null else onCopyTitle?.let { copy -> { copy(comic.name) } },
                    titleLongClickLabel = copyTitleLabel,
                    selected = selected,
                    modifier = Modifier.animateItem(),
                    overlay = {
                        if (showSource) {
                            Text(
                                text = ComicSources.forComicId(comic.id).title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        if (editMode) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .background(
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = stringResource(Res.string.common_selected),
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}
