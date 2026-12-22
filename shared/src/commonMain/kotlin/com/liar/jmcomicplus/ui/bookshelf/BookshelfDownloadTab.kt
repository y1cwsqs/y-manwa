package com.liar.jmcomicplus.ui.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.data.download.ChapterDownloadState
import com.liar.jmcomicplus.data.download.DownloadTaskUi
import com.liar.jmcomicplus.data.download.DownloadedComic
import com.liar.jmcomicplus.data.model.JmComic

/**
 * 书架「下载」页内容：正在下载 + 已下载。
 * 数据由调用方（书架）注入，避免与历史数据耦合。
 */
@Composable
fun DownloadTabContent(
    tasks: List<DownloadTaskUi>,
    downloaded: List<DownloadedComic>,
    modifier: Modifier = Modifier,
    onComicClick: (JmComic, Long) -> Unit = { _, _ -> },
    copyTitleLabel: String,
    onCopyTitle: (String) -> Unit,
    canRemoveDownloaded: Boolean,
    onRemoveDownloaded: (DownloadedComic) -> Unit,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionTitle("正在下载", tasks.size) }
        if (tasks.isEmpty()) {
            item { EmptyHint("暂无下载任务") }
        } else {
            items(tasks, key = { "${it.comicId}-${it.chapterId}" }) { task ->
                DownloadTaskCard(task, copyTitleLabel, onCopyTitle)
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
        item { SectionTitle("已下载", downloaded.size) }
        if (downloaded.isEmpty()) {
            item { EmptyHint("暂无已下载漫画") }
        } else {
            items(downloaded, key = { it.comicId }) { comic ->
                DownloadedComicCard(
                    comic = comic,
                    copyTitleLabel = copyTitleLabel,
                    onCopyTitle = onCopyTitle,
                    canRemove = canRemoveDownloaded,
                    onRemove = { onRemoveDownloaded(comic) },
                    onClick = {
                        comic.chapters.firstOrNull()?.let { chapter ->
                            onComicClick(JmComic(id = comic.comicId, name = comic.name), chapter.chapterId)
                        }
                    },
                )
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SectionTitle(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 12.dp),
    )
}

@Composable
private fun DownloadTaskCard(task: DownloadTaskUi, copyTitleLabel: String, onCopyTitle: (String) -> Unit) {
    val state = task.state
    val progress = task.progressFraction
    val isDone = state is ChapterDownloadState.Completed
    val isFailed = state is ChapterDownloadState.Failed
    val isPaused = state is ChapterDownloadState.Paused

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when {
                        isDone -> Icons.Filled.CheckCircle
                        isFailed -> Icons.Filled.ErrorOutline
                        else -> Icons.Outlined.Download
                    },
                    contentDescription = null,
                    tint = when {
                        isDone -> Color(0xFF34C759)
                        isFailed -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.comicName,
                        modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { onCopyTitle(task.comicName) }, onLongClickLabel = copyTitleLabel),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = task.chapterTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = statusText(state, progress),
                    style = MaterialTheme.typography.labelMedium,
                    color = when {
                        isDone -> Color(0xFF34C759)
                        isFailed -> MaterialTheme.colorScheme.error
                        isPaused -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    },
                )
            }
            if (!isDone && !isFailed) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp),
                )
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "已完成 ${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (state is ChapterDownloadState.Downloading) {
                        Text(
                            text = "${state.downloadedImages}/${state.totalImages} · " +
                                formatSpeed(state.speedBytesPerSecond),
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
private fun DownloadedComicCard(
    comic: DownloadedComic,
    copyTitleLabel: String,
    onCopyTitle: (String) -> Unit,
    canRemove: Boolean,
    onRemove: () -> Unit,
    onClick: () -> Unit,
) {
    val totalBytes = comic.chapters.sumOf { it.sizeBytes }
    var showActions by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = { showActions = true },
                        onLongClickLabel = "打开下载操作菜单",
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            MaterialTheme.colorScheme.primaryContainer,
                            RoundedCornerShape(10.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = comic.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${comic.chapters.size} 个章节 · ${formatSize(totalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
                DropdownMenuItem(
                    text = { Text(copyTitleLabel) },
                    onClick = { showActions = false; onCopyTitle(comic.name) },
                )
                DropdownMenuItem(
                    enabled = canRemove,
                    text = { Text("删除已下载章节") },
                    leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                    onClick = { showActions = false; onRemove() },
                )
            }
        }
    }
}

private fun statusText(state: ChapterDownloadState, progress: Float): String = when (state) {
    is ChapterDownloadState.Completed -> "已完成"
    is ChapterDownloadState.Failed -> "失败"
    is ChapterDownloadState.Paused -> "已暂停"
    is ChapterDownloadState.Downloading -> "${(progress * 100).toInt()}%"
    ChapterDownloadState.Pending -> "排队中"
}

private fun formatSize(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
}

private fun formatSpeed(bytesPerSecond: Long): String = when {
    bytesPerSecond <= 0L -> "0 B/s"
    bytesPerSecond < 1024 -> "$bytesPerSecond B/s"
    bytesPerSecond < 1024 * 1024 -> "%.1f KB/s".format(bytesPerSecond / 1024.0)
    else -> "%.1f MB/s".format(bytesPerSecond / (1024.0 * 1024))
}
