package com.liar.jmcomicplus.ui.download

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.download.ChapterDownloadState
import com.liar.jmcomicplus.data.download.DownloadTaskUi
import com.liar.jmcomicplus.data.download.DownloadedComic
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.common_selected
import com.liar.jmcomicplus.generated.resources.download_chapter_count_format
import com.liar.jmcomicplus.generated.resources.download_downloaded_empty
import com.liar.jmcomicplus.generated.resources.download_downloaded_tab
import com.liar.jmcomicplus.generated.resources.download_downloading_empty
import com.liar.jmcomicplus.generated.resources.download_downloading_tab
import com.liar.jmcomicplus.generated.resources.download_total_progress
import com.liar.jmcomicplus.generated.resources.download_ungrouped
import com.liar.jmcomicplus.generated.resources.download_pause_all
import com.liar.jmcomicplus.generated.resources.download_resume_all
import com.liar.jmcomicplus.generated.resources.download_state_completed
import com.liar.jmcomicplus.generated.resources.download_state_failed
import com.liar.jmcomicplus.generated.resources.download_state_pending
import com.liar.jmcomicplus.generated.resources.download_state_paused
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.widget.other.LocalToastHost
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
import com.liar.jmcomicplus.ui.adaptive.comicGridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
private const val TAB_DOWNLOADING = 0
private const val TAB_DOWNLOADED = 1

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DownloadScreen(
    onComicClick: (JmComic, androidx.compose.ui.geometry.Rect?) -> Unit,
    viewModel: DownloadViewModel = viewModel { DownloadViewModel() },
) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val overview by viewModel.overview.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(TAB_DOWNLOADING) }
    DownloadRemovalFeedback(viewModel)
    LaunchedEffect(tab) {
        if (tab == TAB_DOWNLOADED) viewModel.refreshDownloaded()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == TAB_DOWNLOADING,
                onClick = { tab = TAB_DOWNLOADING },
                text = { Text(stringResource(Res.string.download_downloading_tab)) },
            )
            Tab(
                selected = tab == TAB_DOWNLOADED,
                onClick = { tab = TAB_DOWNLOADED },
                text = { Text(stringResource(Res.string.download_downloaded_tab)) },
            )
        }

        when (tab) {
            TAB_DOWNLOADING -> DownloadingTab(
                tasks = tasks,
                overview = overview,
                onPauseAll = viewModel::pauseAll,
                onResumeAll = viewModel::resumeAll,
            )
            else -> DownloadedTab(
                uiState = uiState,
                onComicClick = onComicClick,
                onLongPress = viewModel::enterEditMode,
                onToggleSelect = viewModel::toggleSelect,
                onToggleExpanded = viewModel::toggleExpanded,
            )
        }
    }
}

@Composable
internal fun DownloadRemovalFeedback(viewModel: DownloadViewModel) {
    val toastHost = LocalToastHost.current
    LaunchedEffect(viewModel, toastHost) {
        viewModel.removalMessages.collect { toastHost.showToast(it) }
    }
}

@Composable
private fun DownloadingTab(
    tasks: List<DownloadTaskUi>,
    overview: com.liar.jmcomicplus.data.download.DownloadOverview,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (tasks.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.CloudDownload,
                title = stringResource(Res.string.download_downloading_tab),
                subtitle = stringResource(Res.string.download_downloading_empty),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.download_total_progress, overview.totalProgressPercent),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${formatBytes(overview.totalSpeedBytesPerSecond)}/s · ${formatBytes(overview.totalDownloadedBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    items(tasks, key = { "${it.comicId}-${it.chapterId}" }) { task ->
                        DownloadingTaskRow(task)
                    }
                }
            }
        }

        if (tasks.isNotEmpty()) {

            ExtendedFloatingActionButton(
                onClick = if (overview.isRunning) onPauseAll else onResumeAll,
                icon = {
                    Icon(
                        imageVector = if (overview.isRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = null,
                    )
                },
                text = {
                    Text(
                        if (overview.isRunning) {
                            stringResource(Res.string.download_pause_all)
                        } else {
                            stringResource(Res.string.download_resume_all)
                        },
                    )
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
    }
}

@Composable
private fun DownloadingTaskRow(task: DownloadTaskUi) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = task.comicName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = task.chapterTitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        when (val state = task.state) {
            is ChapterDownloadState.Downloading -> {
                LinearProgressIndicator(
                    progress = { task.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "${state.downloadedImages}/${state.totalImages} · " +
                        "${formatBytes(state.speedBytesPerSecond)}/s · " +
                        formatBytes(state.downloadedBytes),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is ChapterDownloadState.Completed -> {
                LinearProgressIndicator(
                    progress = { 1f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(Res.string.download_state_completed),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            is ChapterDownloadState.Failed -> {
                Text(
                    text = stringResource(Res.string.download_state_failed, state.reason),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            is ChapterDownloadState.Pending -> Text(
                text = stringResource(Res.string.download_state_pending),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            is ChapterDownloadState.Paused -> Text(
                text = stringResource(Res.string.download_state_paused),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadedTab(
    uiState: DownloadUiState,
    onComicClick: (JmComic, androidx.compose.ui.geometry.Rect?) -> Unit,
    onLongPress: (Int) -> Unit,
    onToggleSelect: (Int) -> Unit,
    onToggleExpanded: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpanded)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudDownload,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = stringResource(Res.string.download_ungrouped),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "${uiState.downloaded.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
            Spacer(Modifier.weight(1f))
            Icon(
                imageVector = if (uiState.expanded) {
                    Icons.Filled.KeyboardArrowUp
                } else {
                    Icons.Filled.KeyboardArrowDown
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (uiState.downloaded.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.CloudDownload,
                title = stringResource(Res.string.download_downloaded_tab),
                subtitle = stringResource(Res.string.download_downloaded_empty),
                modifier = Modifier.fillMaxSize(),
            )
        } else if (uiState.expanded) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val gridState = rememberLazyGridState()
                LazyVerticalGrid(
                    columns = comicGridCells(),
                    modifier = Modifier
                        .fillMaxSize()
                        .mouseDragScroll(Orientation.Vertical, gridState),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(uiState.downloaded, key = { it.comicId }) { comic ->
                    val selected = comic.comicId in uiState.selectedComicIds
                    DownloadedCard(
                        comic = comic,
                        selected = selected,
                        editMode = uiState.editMode,
                        enabled = !uiState.removing,
                        onClick = {
                            if (uiState.editMode) {
                                onToggleSelect(comic.comicId)
                            } else {
                                onComicClick(
                                    JmComic(id = comic.comicId, name = comic.name),
                                    null,
                                )
                            }
                        },
                        onLongPress = { onLongPress(comic.comicId) },
                    )
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadedCard(
    comic: DownloadedComic,
    selected: Boolean,
    editMode: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val cardShape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .clip(cardShape)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongPress)
            .then(
                if (selected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, cardShape)
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = ComicSources.displayReference(comic.comicId),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (editMode) {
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
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = comic.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(Res.string.download_chapter_count_format, comic.chapters.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= GB -> formatOneDecimal(bytes / GB.toDouble()) + " GB"
    bytes >= MB -> formatOneDecimal(bytes / MB.toDouble()) + " MB"
    bytes >= KB -> formatOneDecimal(bytes / KB.toDouble()) + " KB"
    bytes > 0 -> "$bytes B"
    else -> "0 B"
}

private const val KB = 1L shl 10
private const val MB = 1L shl 20
private const val GB = 1L shl 30

private fun formatOneDecimal(value: Double): String {
    val rounded = kotlin.math.round(value * 10.0) / 10.0
    return if (rounded == kotlin.math.floor(rounded)) {
        rounded.toLong().toString()
    } else {
        rounded.toString()
    }
}
