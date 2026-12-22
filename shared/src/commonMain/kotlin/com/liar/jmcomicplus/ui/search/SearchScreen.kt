package com.liar.jmcomicplus.ui.search

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.SearchOrder
import com.liar.jmcomicplus.data.model.SearchType
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.common_back
import com.liar.jmcomicplus.generated.resources.common_load_more
import com.liar.jmcomicplus.generated.resources.nav_search
import com.liar.jmcomicplus.generated.resources.search_apply
import com.liar.jmcomicplus.generated.resources.search_clear_history
import com.liar.jmcomicplus.generated.resources.search_filter_title
import com.liar.jmcomicplus.generated.resources.search_hint
import com.liar.jmcomicplus.generated.resources.search_history
import com.liar.jmcomicplus.generated.resources.search_no_history
import com.liar.jmcomicplus.generated.resources.search_no_results
import com.liar.jmcomicplus.generated.resources.search_no_results_hint
import com.liar.jmcomicplus.generated.resources.search_order
import com.liar.jmcomicplus.generated.resources.search_order_newest
import com.liar.jmcomicplus.generated.resources.search_order_collected
import com.liar.jmcomicplus.generated.resources.search_order_liked
import com.liar.jmcomicplus.generated.resources.search_placeholder
import com.liar.jmcomicplus.generated.resources.search_type
import com.liar.jmcomicplus.generated.resources.search_type_photos
import com.liar.jmcomicplus.generated.resources.search_type_videos
import com.liar.jmcomicplus.generated.resources.search_type_movies
import com.liar.jmcomicplus.generated.resources.search_type_blogs
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.generated.resources.search_clear
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.ui.components.ContainedLoading
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.components.ErrorState
import com.liar.jmcomicplus.ui.components.LoadingState

import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
import com.liar.jmcomicplus.ui.adaptive.comicGridCells
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onComicClick: (JmComic, Rect?) -> Unit,
    initialQuery: String? = null,
    onInitialQueryConsumed: () -> Unit = {},
    viewModel: SearchViewModel = viewModel { SearchViewModel(AppContainer.repository) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(initialQuery) {
        val query = initialQuery?.trim().orEmpty()
        if (query.isNotBlank() && viewModel.uiState.value.query != query) {
            viewModel.onQueryChange(query)
            viewModel.search()
            viewModel.closeSearch()
            onInitialQueryConsumed()
        }
    }

    LaunchedEffect(uiState.redirectComic?.id) {
        val comic = uiState.redirectComic ?: return@LaunchedEffect
        onComicClick(comic, null)
        viewModel.consumeRedirect()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = wallpaperPageColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.nav_search)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                SearchBarSurface(
                    query = uiState.query,
                    onQueryChange = viewModel::onQueryChange,
                    onActiveChange = { active ->
                        if (active) viewModel.openSearch() else viewModel.closeSearch()
                    },
                    onSearch = {
                        focusManager.clearFocus()
                        viewModel.search()
                        viewModel.closeSearch()
                    },
                )

                when {
                    uiState.isSearchActive -> SearchHistoryPanel(
                        history = uiState.history,
                        onSelect = viewModel::onHistoryClick,
                        onClear = viewModel::clearHistory,
                        modifier = Modifier.weight(1f),
                    )

                    uiState.isLoading -> LoadingState(modifier = Modifier.weight(1f))

                    uiState.isError -> ErrorState(
                        message = uiState.errorMsg,
                        onRetry = viewModel::search,
                        modifier = Modifier.weight(1f),
                    )

                    uiState.results.isEmpty() -> EmptyState(
                        icon = Icons.Filled.Search,
                        title = if (uiState.query.isBlank()) {
                            stringResource(Res.string.search_hint)
                        } else {
                            stringResource(Res.string.search_no_results)
                        },
                        subtitle = if (uiState.query.isBlank()) {
                            ""
                        } else {
                            stringResource(Res.string.search_no_results_hint)
                        },
                        modifier = Modifier.weight(1f),
                    )

                    else -> SearchResults(
                        results = uiState.results,
                        hasMore = uiState.hasMore,
                        loadingMore = uiState.loadingMore,
                        onComicClick = onComicClick,
                        onLoadMore = viewModel::loadMore,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            ExtendedFloatingActionButton(
                onClick = { showFilters = true },
                icon = {
                    Icon(Icons.Filled.FilterList, contentDescription = null)
                },
                text = { Text(stringResource(Res.string.search_filter_title)) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
    }

    if (showFilters) {
        SearchFilterSheet(
            selectedType = uiState.type,
            selectedOrder = uiState.order,
            onApply = { type, order ->
                viewModel.applyFilters(type, order)
                showFilters = false
            },
            onDismiss = { showFilters = false },
        )
    }
}

@Composable
private fun SearchBarSurface(
    query: String,
    onQueryChange: (String) -> Unit,
    onActiveChange: (Boolean) -> Unit,
    onSearch: () -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .onFocusChanged { onActiveChange(it.isFocused) },
        placeholder = { Text(stringResource(Res.string.search_placeholder)) },
        leadingIcon = {
            Icon(Icons.Filled.Search, contentDescription = stringResource(Res.string.nav_search))
        },
        trailingIcon = {
            if (query.isNotBlank()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.search_clear))
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.extraLarge,
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
    )
}

@Composable
private fun SearchHistoryPanel(
    history: List<String>,
    onSelect: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(Res.string.search_history),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (history.isNotEmpty()) {
                TextButton(onClick = onClear) { Text(stringResource(Res.string.search_clear_history)) }
            }
        }
        if (history.isEmpty()) {
            Text(
                text = stringResource(Res.string.search_no_history),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                history.forEach { query ->
                    AssistChip(
                        onClick = { onSelect(query) },
                        label = { Text(query) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchFilterSheet(
    selectedType: SearchType,
    selectedOrder: SearchOrder,
    onApply: (SearchType, SearchOrder) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember(selectedType) { mutableStateOf(selectedType) }
    var order by remember(selectedOrder) { mutableStateOf(selectedOrder) }
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(Res.string.search_filter_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(Res.string.search_type), style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchType.entries.forEach { option ->
                    FilterChip(
                        selected = option == type,
                        onClick = { type = option },
                        label = { Text(option.searchTypeLabel()) },
                    )
                }
            }
            Text(stringResource(Res.string.search_order), style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchOrder.entries.forEach { option ->
                    FilterChip(
                        selected = option == order,
                        onClick = { order = option },
                        label = { Text(option.searchOrderLabel()) },
                    )
                }
            }
            TextButton(
                onClick = {
                    onApply(type, order)
                    scope.launch { sheetState.hide() }
                },
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(Res.string.search_apply))
            }
        }
    }
}

@Composable
private fun SearchResults(
    results: List<JmComic>,
    hasMore: Boolean,
    loadingMore: Boolean,
    onComicClick: (JmComic, Rect?) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val gridState = rememberLazyGridState()
        val shouldLoadMore by remember {
            derivedStateOf {
                val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                lastVisible >= gridState.layoutInfo.totalItemsCount - 4
            }
        }
        LaunchedEffect(shouldLoadMore, hasMore, loadingMore, results.size) {
            if (shouldLoadMore && hasMore && !loadingMore && results.isNotEmpty()) {
                onLoadMore()
            }
        }

        LazyVerticalGrid(
            state = gridState,
            columns = comicGridCells(),
            modifier = Modifier
                .fillMaxSize()
                .mouseDragScroll(Orientation.Vertical, gridState),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(results, key = { it.id }) { comic ->
            ComicCard(comic = comic, onClick = onComicClick)
        }
        item(key = "search-load-more") {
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
                TextButton(onClick = onLoadMore) { Text(stringResource(Res.string.common_load_more)) }
            }
            }
        }
    }
}

@Composable
private fun SearchType.searchTypeLabel(): String = when (this) {
    SearchType.Photos -> stringResource(Res.string.search_type_photos)
    SearchType.Videos -> stringResource(Res.string.search_type_videos)
    SearchType.Movies -> stringResource(Res.string.search_type_movies)
    SearchType.Blogs -> stringResource(Res.string.search_type_blogs)
}

@Composable
private fun SearchOrder.searchOrderLabel(): String = when (this) {
    SearchOrder.Newest -> stringResource(Res.string.search_order_newest)
    SearchOrder.MostCollected -> stringResource(Res.string.search_order_collected)
    SearchOrder.MostLiked -> stringResource(Res.string.search_order_liked)
}
