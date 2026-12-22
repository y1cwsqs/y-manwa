package com.liar.jmcomicplus.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.inCatalogOrder
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.detail_chapters
import com.liar.jmcomicplus.generated.resources.reader_transition_current
import com.liar.jmcomicplus.ui.components.ChapterOrderButton
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderChapterCatalog(
    chapters: List<ComicChapter>,
    currentChapterId: Long?,
    descending: Boolean,
    onOrderChange: (Boolean) -> Unit,
    onChapterClick: (ComicChapter) -> Unit,
    onDismiss: () -> Unit,
) {
    val entries = remember(chapters, descending) { chapters.inCatalogOrder(descending) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = entries.indexOfFirst { it.id == currentChapterId }.coerceAtLeast(0),
    )
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.72f)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(Res.string.detail_chapters), style = MaterialTheme.typography.titleLarge)
                if (entries.size > 1) ChapterOrderButton(descending) {
                    onOrderChange(!descending)
                    listState.requestScrollToItem(0)
                }
            }
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), state = listState) {
                itemsIndexed(entries, key = { index, chapter -> "${chapter.id}:$index" }) { _, chapter ->
                    val current = currentChapterId == chapter.id
                    ListItem(
                        headlineContent = { Text(chapter.title) },
                        modifier = Modifier.selectable(
                            selected = current,
                            role = Role.Button,
                            onClick = { onChapterClick(chapter) },
                        ),
                        trailingContent = if (current) {
                            {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    stringResource(Res.string.reader_transition_current),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else null,
                    )
                }
            }
        }
    }
}
