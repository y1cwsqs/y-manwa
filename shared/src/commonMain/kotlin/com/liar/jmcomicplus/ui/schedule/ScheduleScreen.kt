package com.liar.jmcomicplus.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.WeekCategory
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.schedule_edition
import com.liar.jmcomicplus.generated.resources.schedule_empty_hint
import com.liar.jmcomicplus.generated.resources.schedule_empty_title
import com.liar.jmcomicplus.generated.resources.schedule_issue_empty
import com.liar.jmcomicplus.generated.resources.schedule_issue_empty_hint
import com.liar.jmcomicplus.generated.resources.schedule_monthly
import com.liar.jmcomicplus.generated.resources.schedule_select_edition
import com.liar.jmcomicplus.generated.resources.schedule_selected
import com.liar.jmcomicplus.generated.resources.schedule_weekly
import com.liar.jmcomicplus.generated.resources.common_load_more
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.components.ErrorState
import com.liar.jmcomicplus.ui.components.LoadingState
import com.liar.jmcomicplus.ui.components.ContainedLoading
import kotlin.math.abs

import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
import com.liar.jmcomicplus.ui.adaptive.comicGridCells
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    onComicClick: (JmComic, Rect?) -> Unit,
    viewModel: ScheduleViewModel = viewModel { ScheduleViewModel(AppContainer.repository) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    when {
        uiState.isLoading -> LoadingState()
        uiState.isError -> ErrorState(message = uiState.errorMsg, onRetry = viewModel::load)
        uiState.categories.isEmpty() -> EmptyState(
            icon = Icons.Filled.DateRange,
            title = stringResource(Res.string.schedule_empty_title),
            subtitle = stringResource(Res.string.schedule_empty_hint),
        )
        else -> ScheduleContent(
            uiState = uiState,
            onComicClick = onComicClick,
            onSwitchMode = viewModel::switchMode,
            onSelectType = viewModel::selectType,
            onSelectCategory = viewModel::selectCategory,
            onRefresh = { viewModel.loadComics(reset = true) },
            onLoadMore = { viewModel.loadComics(reset = false) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScheduleContent(
    uiState: ScheduleUiState,
    onComicClick: (JmComic, Rect?) -> Unit,
    onSwitchMode: (ScheduleMode) -> Unit,
    onSelectType: (String) -> Unit,
    onSelectCategory: (WeekCategory) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
) {
    var showCategorySheet by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val swipeThreshold = with(density) { 72.dp.toPx() }

    Column(modifier = Modifier.fillMaxSize()) {

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .pointerInput(uiState.mode) {
                    var dragDistance = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragDistance = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            dragDistance += dragAmount
                            change.consume()
                        },
                        onDragEnd = {
                            if (abs(dragDistance) >= swipeThreshold) {
                                val nextMode = when {
                                    dragDistance < 0f -> ScheduleMode.Monthly
                                    else -> ScheduleMode.Weekly
                                }
                                if (nextMode != uiState.mode) onSwitchMode(nextMode)
                            }
                        },
                    )
                },
        ) {
            ScheduleMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = uiState.mode == mode,
                    onClick = { onSwitchMode(mode) },
                    shape = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShape
                        else -> ButtonGroupDefaults.connectedTrailingButtonShape
                    },
                    label = { Text(mode.scheduleModeLabel()) },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            uiState.types.forEach { type ->
                FilterChip(
                    selected = uiState.selectedTypeId == type.id,
                    onClick = { onSelectType(type.id) },
                    label = { Text(type.title) },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.schedule_edition),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { showCategorySheet = true },
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = uiState.selectedCategoryTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = stringResource(Res.string.schedule_select_edition),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        HorizontalDivider()

        when {
            uiState.isComicsLoading && uiState.comics.isEmpty() ->
                LoadingState(modifier = Modifier.weight(1f))

            uiState.comicsError && uiState.comics.isEmpty() ->
                ErrorState(
                    message = uiState.comicsErrorMsg,
                    onRetry = onRefresh,
                    modifier = Modifier.weight(1f),
                )

            uiState.comics.isEmpty() ->
                EmptyState(
                    icon = Icons.Filled.DateRange,
                    title = stringResource(Res.string.schedule_issue_empty),
                    subtitle = stringResource(Res.string.schedule_issue_empty_hint),
                    modifier = Modifier.weight(1f),
                )

            else -> ComicGrid(
                comics = uiState.comics,
                hasMore = uiState.hasMore,
                loadingMore = uiState.loadingMore,
                isRefreshing = uiState.isRefreshing,
                onComicClick = onComicClick,
                onRefresh = onRefresh,
                onLoadMore = onLoadMore,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (showCategorySheet) {
        WeekCategorySheet(
            categories = uiState.categories,
            selectedCategoryId = uiState.selectedCategoryId,
            onSelect = { category ->
                onSelectCategory(category)
                showCategorySheet = false
            },
            onDismiss = { showCategorySheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComicGrid(
    comics: List<JmComic>,
    hasMore: Boolean,
    loadingMore: Boolean,
    isRefreshing: Boolean,
    onComicClick: (JmComic, Rect?) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible >= gridState.layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(shouldLoadMore, hasMore, loadingMore, comics.size) {
        if (shouldLoadMore && hasMore && !loadingMore && comics.isNotEmpty()) {
            onLoadMore()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val gridWidth = maxWidth
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            LazyVerticalGrid(
                state = gridState,
                columns = comicGridCells(gridWidth),
                modifier = Modifier
                    .fillMaxSize()
                    .mouseDragScroll(Orientation.Vertical, gridState),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(comics, key = { it.id }) { comic ->
                ComicCard(comic = comic, onClick = onComicClick)
            }
            item(key = "load-more") {
                if (loadingMore) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ContainedLoading()
                    }
                } else if (hasMore) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TextButton(onClick = onLoadMore) {
                            Text(stringResource(Res.string.common_load_more))
                        }
                    }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeekCategorySheet(
    categories: List<WeekCategory>,
    selectedCategoryId: String,
    onSelect: (WeekCategory) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.6f),
        ) {
            items(categories, key = { it.id }) { category ->
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onSelect(category) },
                    headlineContent = {
                        Text(
                            text = category.title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        if (category.id == selectedCategoryId) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = stringResource(Res.string.schedule_selected),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ScheduleMode.scheduleModeLabel(): String = when (this) {
    ScheduleMode.Weekly -> stringResource(Res.string.schedule_weekly)
    ScheduleMode.Monthly -> stringResource(Res.string.schedule_monthly)
}
