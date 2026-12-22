package com.liar.jmcomicplus.ui.category

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.CategoryOrder
import com.liar.jmcomicplus.data.model.ComicCategory
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.ui.components.ContainedLoading
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.components.ErrorState
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.category_all
import com.liar.jmcomicplus.generated.resources.category_empty
import com.liar.jmcomicplus.generated.resources.category_empty_hint
import com.liar.jmcomicplus.generated.resources.category_latest
import com.liar.jmcomicplus.generated.resources.category_order_day
import com.liar.jmcomicplus.generated.resources.category_order_liked
import com.liar.jmcomicplus.generated.resources.category_order_month
import com.liar.jmcomicplus.generated.resources.category_order_rank
import com.liar.jmcomicplus.generated.resources.category_order_week
import com.liar.jmcomicplus.generated.resources.common_back
import com.liar.jmcomicplus.generated.resources.common_load_more
import com.liar.jmcomicplus.generated.resources.nav_category
import com.liar.jmcomicplus.ui.components.LoadingState
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.ui.widget.enhanced.EnhancedTopAppBar
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor

import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
import com.liar.jmcomicplus.ui.adaptive.comicGridCells
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryScreen(
    onBack: () -> Unit,
    onComicClick: (JmComic, Rect?) -> Unit,
    onSearch: (String) -> Unit,
    viewModel: CategoryViewModel = viewModel { CategoryViewModel(AppContainer.repository) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val subCategories = remember(uiState.selectedCategoryId, uiState.categories) {
        viewModel.currentSubCategories()
    }

    val latestCategoryName = stringResource(Res.string.category_latest)
    val allCategoryName = stringResource(Res.string.category_all)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = wallpaperPageColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            EnhancedTopAppBar(
                title = { Text(stringResource(Res.string.nav_category)) },
                navigationIcon = {
                    androidx.compose.material3.IconButton(onClick = onBack) {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.common_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            uiState.isLoading -> LoadingState(modifier = Modifier.padding(innerPadding))
            uiState.isError -> ErrorState(
                message = uiState.errorMsg,
                onRetry = viewModel::load,
                modifier = Modifier.padding(innerPadding),
            )
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {

                FilterRow(
                    options = CategoryOrder.entries.map { it.localizedLabel() },
                    selectedIndex = CategoryOrder.entries.indexOf(uiState.order),
                    onSelect = { viewModel.selectOrder(CategoryOrder.entries[it]) },
                )

                FilterRow(
                    options = listOf(stringResource(Res.string.category_latest)) + uiState.categories.map { it.name },
                    selectedIndex = if (uiState.selectedCategoryId.isBlank()) {
                        0
                    } else {
                        uiState.categories.indexOfFirst { it.slug == uiState.selectedCategoryId }
                            .takeIf { it >= 0 }
                            ?.plus(1)
                            ?: 0
                    },
                    onSelect = { index ->
                        if (index == 0) {
                            viewModel.selectCategory(ComicCategory("", latestCategoryName, ""))
                        } else {
                            viewModel.selectCategory(uiState.categories[index - 1])
                        }
                    },
                )

                if (subCategories.isNotEmpty()) {
                    FilterRow(
                        options = listOf(stringResource(Res.string.category_all)) + subCategories.map { it.name },
                        selectedIndex = if (uiState.selectedSubCategoryId.isBlank()) 0
                        else subCategories.indexOfFirst { it.slug == uiState.selectedSubCategoryId } + 1,
                        onSelect = { index ->
                            if (index == 0) {
                                viewModel.selectSubCategory(ComicCategory("", allCategoryName, ""))
                            } else {
                                viewModel.selectSubCategory(subCategories[index - 1])
                            }
                        },
                    )
                }

                if (uiState.tagList.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        uiState.tagList.take(20).forEach { tag ->
                            FilterChip(
                                selected = false,
                                onClick = { onSearch(tag) },
                                label = { Text(tag) },
                            )
                        }
                    }
                }
                HorizontalDivider()

                when {
                    uiState.comicsLoading && uiState.comics.isEmpty() ->
                        LoadingState(modifier = Modifier.weight(1f))

                    uiState.comicsError && uiState.comics.isEmpty() ->
                        ErrorState(
                            message = uiState.comicsErrorMsg,
                            onRetry = { viewModel.loadComics(reset = true) },
                            modifier = Modifier.weight(1f),
                        )

                    uiState.comics.isEmpty() ->
                        EmptyState(
                            icon = Icons.Filled.Collections,
                            title = stringResource(Res.string.category_empty),
                            subtitle = stringResource(Res.string.category_empty_hint),
                            modifier = Modifier.weight(1f),
                        )

                    else -> CategoryGrid(
                        comics = uiState.comics,
                        hasMore = uiState.hasMore,
                        loadingMore = uiState.loadingMore,
                        onComicClick = onComicClick,
                        onLoadMore = { viewModel.loadComics(reset = false) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { index, label ->
            FilterChip(
                selected = selectedIndex == index,
                onClick = { onSelect(index) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
private fun CategoryGrid(
    comics: List<JmComic>,
    hasMore: Boolean,
    loadingMore: Boolean,
    onComicClick: (JmComic, Rect?) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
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

@Composable
private fun CategoryOrder.localizedLabel(): String = when (this) {
    CategoryOrder.Newest -> stringResource(Res.string.category_latest)
    CategoryOrder.MostLiked -> stringResource(Res.string.category_order_liked)
    CategoryOrder.Rank -> stringResource(Res.string.category_order_rank)
    CategoryOrder.MonthRank -> stringResource(Res.string.category_order_month)
    CategoryOrder.WeekRank -> stringResource(Res.string.category_order_week)
    CategoryOrder.DayRank -> stringResource(Res.string.category_order_day)
}
