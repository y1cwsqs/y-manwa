package com.liar.jmcomicplus.ui.manwa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.ManwaPagerMode
import com.liar.jmcomicplus.data.model.ManwaViewMode
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.ui.components.ErrorState
import com.liar.jmcomicplus.ui.components.LoadingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ManwaHomeUiState(
    val selectedKey: String = manwaMainTabs.first().key,
    val loading: Boolean = true,
    val errorMsg: String = "",
    val comics: List<JmComic> = emptyList(),
    val page: Int = 1,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
)

class ManwaHomeViewModel(
    private val api: ComicSourceApi = ManwaApi,
    private val tabs: List<ManwaTab> = allManwaTabs,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ManwaHomeUiState())
    val uiState: StateFlow<ManwaHomeUiState> = _uiState.asStateFlow()

    init {
        _uiState.update { it.copy(selectedKey = tabs.firstOrNull()?.key ?: it.selectedKey) }
        load(reset = true)
    }

    fun selectTab(key: String) {
        if (_uiState.value.selectedKey == key) return
        _uiState.update { it.copy(selectedKey = key) }
        load(reset = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.loadingMore || !state.hasMore) return
        load(reset = false)
    }

    fun retry() = load(reset = true)

    private fun load(reset: Boolean) {
        val state = _uiState.value
        val tab = tabs.firstOrNull { it.key == state.selectedKey } ?: tabs.firstOrNull() ?: return
        val page = if (reset) 1 else state.page + 1
        _uiState.update {
            it.copy(loading = reset, loadingMore = !reset, errorMsg = "", page = page)
        }
        viewModelScope.launch {
            when (val result = api.homeList(page = page, tag = tab.tag, sort = tab.sort)) {
                is ApiResult.Success -> {
                    val incoming = result.data.comics
                    _uiState.update { current ->
                        current.copy(
                            comics = if (reset) incoming else (current.comics + incoming).distinctBy { it.id },
                            loading = false,
                            loadingMore = false,
                            hasMore = incoming.isNotEmpty(),
                        )
                    }
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(loading = false, loadingMore = false, errorMsg = result.message)
                }
            }
        }
    }
}

@Composable
fun ManwaHomeScreen(
    onComicClick: (JmComic) -> Unit,
    onOpenCategory: () -> Unit,
    modifier: Modifier = Modifier,
    api: ComicSourceApi = ManwaApi,
    tabs: List<ManwaTab> = manwaMainTabs,
    viewModel: ManwaHomeViewModel = viewModel(key = "home-${api.title}") {
        ManwaHomeViewModel(api, tabs)
    },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    var showLayoutSettings by remember { mutableStateOf(false) }
    val showCategory = api === ManwaApi || api.title == "漫蛙"

    if (showLayoutSettings) {
        ManwaLayoutSettingsSheet(
            settings = settings,
            onDismiss = { showLayoutSettings = false },
        )
    }

    val mainSelectedIndex = tabs.indexOfFirst { it.key == uiState.selectedKey }
    val columnCount = settings.manwaColumnCount
    val coverRatio = settings.manwaCoverRate.ratio
    val viewMode = settings.manwaViewMode

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ManwaTabBar(
                labels = tabs.map { it.label } +
                    if (showCategory) listOf("分类") else emptyList(),
                selectedIndex = mainSelectedIndex,
                onSelect = { index ->
                    if (index < tabs.size) {
                        viewModel.selectTab(tabs[index].key)
                    } else if (showCategory) {
                        onOpenCategory()
                    }
                },
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { showLayoutSettings = true }) {
                Icon(Icons.Outlined.ViewModule, contentDescription = "布局设置")
            }
        }

        when {
            uiState.loading && uiState.comics.isEmpty() -> LoadingState()
            uiState.errorMsg.isNotBlank() && uiState.comics.isEmpty() -> ErrorState(
                message = uiState.errorMsg,
                onRetry = viewModel::retry,
            )
            else -> {
                if (settings.manwaPagerMode == ManwaPagerMode.Pager) {
                    PagerGrid(
                        comics = uiState.comics,
                        columnCount = columnCount,
                        coverRatio = coverRatio,
                        viewMode = viewMode,
                        onComicClick = onComicClick,
                    )
                } else {
                    StreamGrid(
                        comics = uiState.comics,
                        loadingMore = uiState.loadingMore,
                        hasMore = uiState.hasMore,
                        onLoadMore = viewModel::loadMore,
                        columnCount = columnCount,
                        coverRatio = coverRatio,
                        viewMode = viewMode,
                        onComicClick = onComicClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamGrid(
    comics: List<JmComic>,
    loadingMore: Boolean,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    columnCount: Int,
    coverRatio: Float,
    viewMode: ManwaViewMode,
    onComicClick: (JmComic) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columnCount),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
    ) {
        items(comics, key = { it.id }) { comic ->
            ComicCard(
                comic = comic,
                onClick = { clicked, _ -> onComicClick(clicked) },
                coverRatio = coverRatio,
                viewMode = viewMode,
            )
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    loadingMore -> LoadingState()
                    hasMore -> TextButton(onClick = onLoadMore) { Text("加载更多") }
                    else -> Text("没有更多了")
                }
            }
        }
    }
}

@Composable
private fun PagerGrid(
    comics: List<JmComic>,
    columnCount: Int,
    coverRatio: Float,
    viewMode: ManwaViewMode,
    onComicClick: (JmComic) -> Unit,
) {
    val perPage = (columnCount * 3).coerceAtLeast(1)
    val pages = comics.chunked(perPage)
    if (pages.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("没有内容")
        }
        return
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(columnCount),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
        ) {
            items(pages[page], key = { it.id }) { comic ->
                ComicCard(
                    comic = comic,
                    onClick = { clicked, _ -> onComicClick(clicked) },
                    coverRatio = coverRatio,
                    viewMode = viewMode,
                )
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SourceSwitch(
    current: String,
    onSwitch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        listOf("jm" to "JM", "manwa" to "漫蛙").forEachIndexed { index, (key, label) ->
            SegmentedButton(
                selected = current == key,
                onClick = { onSwitch(key) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
            ) {
                Text(label)
            }
        }
    }
}
