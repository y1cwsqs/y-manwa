package com.liar.jmcomicplus.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.HomeCategory
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.home_back_to_top
import com.liar.jmcomicplus.generated.resources.home_empty_hint
import com.liar.jmcomicplus.generated.resources.home_empty_title
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.components.ErrorState
import com.liar.jmcomicplus.ui.components.LoadingState
import kotlinx.coroutines.launch

import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragPager
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
import com.liar.jmcomicplus.ui.adaptive.comicGridCells
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onComicClick: (JmComic, Rect?) -> Unit,
    viewModel: HomeViewModel = viewModel { HomeViewModel(AppContainer.repository) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    when {
        uiState.isLoading -> LoadingState()
        uiState.isError -> ErrorState(message = uiState.errorMsg, onRetry = viewModel::load)
        uiState.categories.isEmpty() -> EmptyState(
            icon = Icons.Filled.Collections,
            title = stringResource(Res.string.home_empty_title),
            subtitle = stringResource(Res.string.home_empty_hint),
        )
        else -> HomeContent(
            categories = uiState.categories,
            isRefreshing = uiState.isRefreshing,
            onRefresh = viewModel::load,
            onComicClick = onComicClick,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    categories: List<HomeCategory>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onComicClick: (JmComic, Rect?) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { categories.size })
    val scope = rememberCoroutineScope()
    val selectedIndex = pagerState.currentPage.coerceIn(categories.indices)

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(
            selectedTabIndex = selectedIndex,
            edgePadding = 0.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            categories.forEachIndexed { index, category ->
                Tab(
                    selected = selectedIndex == index,
                    onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                    text = { Text(category.title) },
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .mouseDragPager(pagerState, Orientation.Horizontal),
            beyondViewportPageCount = 1,
        ) { page ->
            val category = categories[page]
            key(category.id) {
                HomeCategoryPage(
                    category = category,
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    onComicClick = onComicClick,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeCategoryPage(
    category: HomeCategory,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onComicClick: (JmComic, Rect?) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val showScrollToTop by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 }
    }

    val pullToRefreshState = rememberPullToRefreshState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gridWidth = maxWidth
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            state = pullToRefreshState,
            modifier = Modifier.fillMaxSize(),
            indicator = {

                PullToRefreshDefaults.LoadingIndicator(
                    state = pullToRefreshState,
                    isRefreshing = isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
        ) {
            LazyVerticalGrid(
                columns = comicGridCells(gridWidth),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .mouseDragScroll(Orientation.Vertical, gridState),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(category.comics, key = { it.id }) { comic ->
                    ComicCard(comic = comic, onClick = onComicClick)
                }
            }
        }

        ScrollToTopFab(
            visible = showScrollToTop,
            onClick = { scope.launch { gridState.animateScrollToItem(0) } },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        )
    }
}

@Composable
private fun ScrollToTopFab(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn() + fadeIn(),
        exit = scaleOut() + fadeOut(),
        modifier = modifier,
    ) {
        FloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(Res.string.home_back_to_top))
        }
    }
}
