package com.liar.jmcomicplus.ui.bookshelf

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.download.ChapterDownloadState
import com.liar.jmcomicplus.data.download.DownloadedComic
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.common_cancel
import com.liar.jmcomicplus.generated.resources.common_delete
import com.liar.jmcomicplus.generated.resources.common_selected
import com.liar.jmcomicplus.generated.resources.nav_history
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.widget.enhanced.EnhancedTopAppBar
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
import com.liar.jmcomicplus.ui.adaptive.comicGridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState

/**
 * 「历史」页：本地阅读历史，默认用 3D 滑动书架（ArchiveShelf）展示，
 * 可切网格视图；长按进入多选删除，菜单可一键清空全部历史。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun BookshelfScreen(
    onComicClick: (JmComic, Rect?) -> Unit,
    viewModel: BookshelfViewModel = viewModel { BookshelfViewModel(AppContainer.repository) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var editMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var shelfView by rememberSaveable { mutableStateOf(true) }

    var showMoreMenu by remember { mutableStateOf(false) }
    var pendingRemove by remember { mutableStateOf(false) }
    var pendingClear by remember { mutableStateOf(false) }

    // 书架 tab：0=历史，1=下载（下载管理已从「我的」整体迁移到书架）
    var tab by rememberSaveable { mutableStateOf(0) }
    val downloadTasks by AppContainer.downloadEngine.taskList.collectAsStateWithLifecycle()
    var downloadedComics by remember { mutableStateOf<List<DownloadedComic>>(emptyList()) }
    val finishedCount = downloadTasks.count { it.state is ChapterDownloadState.Completed }
    LaunchedEffect(tab, finishedCount) {
        if (tab == 1) downloadedComics = AppContainer.downloadedLibrary.scan()
    }

    val haptics = LocalHapticFeedback.current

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

    val selectedComics = uiState.comics.filter { it.id in selectedIds }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            EnhancedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "历史",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = if (tab == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (tab == 0) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.clickable { tab = 0 },
                        )
                        Spacer(Modifier.width(18.dp))
                        Text(
                            text = "下载",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = if (tab == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (tab == 1) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.clickable { tab = 1 },
                        )
                    }
                },
                actions = {
                    if (tab == 1) {
                        IconButton(onClick = { AppContainer.downloadEngine.pauseAll() }) {
                            Icon(Icons.Filled.Pause, contentDescription = "全部暂停")
                        }
                        IconButton(onClick = { AppContainer.downloadEngine.resumeAll() }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "全部继续")
                        }
                    } else if (editMode) {
                        IconButton(
                            onClick = {
                                if (uiState.comics.isNotEmpty()) {
                                    selectedIds =
                                        if (selectedIds.containsAll(uiState.comics.map { it.id })) {
                                            emptySet()
                                        } else {
                                            uiState.comics.mapTo(HashSet()) { it.id }
                                        }
                                }
                            },
                        ) {
                            Icon(Icons.Outlined.SelectAll, contentDescription = "全选")
                        }
                        IconButton(onClick = { pendingRemove = true }, enabled = selectedIds.size > 0) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "删除所选",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                        IconButton(onClick = ::exitEditMode) {
                            Icon(Icons.Filled.Close, contentDescription = "退出多选")
                        }
                    } else {
                        IconButton(onClick = { shelfView = !shelfView }) {
                            Icon(
                                imageVector = if (shelfView) {
                                    Icons.Outlined.ViewModule
                                } else {
                                    Icons.Outlined.ViewCarousel
                                },
                                contentDescription = if (shelfView) "切换网格视图" else "切换书架视图",
                            )
                        }
                        Box {
                            IconButton(onClick = { showMoreMenu = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "更多")
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("清空历史") },
                                    onClick = {
                                        showMoreMenu = false
                                        pendingClear = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (tab == 1) {
                DownloadTabContent(
                    tasks = downloadTasks,
                    downloaded = downloadedComics,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (uiState.comics.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.AutoStories,
                    title = "暂无历史记录",
                    subtitle = "看过的漫画会按最近观看顺序出现在这里",
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (shelfView) {
                ArchiveShelf(
                    comics = uiState.comics,
                    editMode = editMode,
                    selectedIds = selectedIds,
                    hasUpdateIds = emptySet(),
                    onComicClick = ::onCardClick,
                    onLongPress = ::onCardLongPress,
                    modifier = Modifier.fillMaxSize(),
                    stateKey = "history",
                )
            } else {
                FavoriteGrid(
                    comics = uiState.comics,
                    editMode = editMode,
                    selectedIds = selectedIds,
                    onComicClick = ::onCardClick,
                    onLongPress = ::onCardLongPress,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    BackHandler(enabled = editMode, onBack = ::exitEditMode)

    if (pendingRemove) {
        AlertDialog(
            onDismissRequest = { pendingRemove = false },
            title = { Text("删除所选历史") },
            text = { Text("从历史记录中删除选中的 ${selectedIds.size} 条记录？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeComics(selectedComics)
                        pendingRemove = false
                        exitEditMode()
                    },
                ) {
                    Text(stringResource(Res.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = false }) {
                    Text(stringResource(Res.string.common_cancel))
                }
            },
        )
    }

    if (pendingClear) {
        AlertDialog(
            onDismissRequest = { pendingClear = false },
            title = { Text("清空全部历史") },
            text = { Text("将删除全部 ${uiState.comics.size} 条历史记录，确定清空？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearHistory()
                        pendingClear = false
                        exitEditMode()
                    },
                ) {
                    Text(stringResource(Res.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClear = false }) {
                    Text(stringResource(Res.string.common_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteGrid(
    comics: List<JmComic>,
    editMode: Boolean,
    selectedIds: Set<Int>,
    onComicClick: (JmComic, Rect?) -> Unit,
    onLongPress: (JmComic) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val gridState = rememberLazyGridState()
        LazyVerticalGrid(
            columns = comicGridCells(maxWidth),
            modifier = Modifier
                .fillMaxSize()
                .mouseDragScroll(Orientation.Vertical, gridState),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(comics, key = { it.id }) { comic ->
                val selected = comic.id in selectedIds
                ComicCard(
                    comic = comic,
                    onClick = onComicClick,
                    onLongClick = { onLongPress(comic) },
                    selected = selected,
                    modifier = Modifier.animateItem(),
                    overlay = if (editMode) {
                        {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .background(
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                        },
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
                    } else null,
                )
            }
        }
    }
}
