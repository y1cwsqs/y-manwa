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
import androidx.compose.material3.MaterialTheme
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ManwaHomeUiState(
    val selectedKey: String = manwaMainTabs.first().key,
    val selectedLabel: String = "",
    val loading: Boolean = true,
    val errorMsg: String = "",
    val comics: List<JmComic> = emptyList(),
    val page: Int = 1,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val calendarDay: Long? = null,
)

class ManwaHomeViewModel(
    private val api: ComicSourceApi = ManwaApi,
    tabs: List<ManwaTab> = allManwaTabs,
    private val calendarDayForTab: (ManwaTab) -> Long? = { null },
) : ViewModel() {
    private var activeTab = tabs.firstOrNull()
    private val _uiState = MutableStateFlow(ManwaHomeUiState(
        selectedKey = activeTab?.key ?: manwaMainTabs.first().key,
        selectedLabel = activeTab?.label.orEmpty(),
    ))
    val uiState: StateFlow<ManwaHomeUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        load(reset = true)
    }

    fun selectTab(tab: ManwaTab) {
        if (activeTab == tab) return
        activeTab = tab
        _uiState.value = ManwaHomeUiState(selectedKey = tab.key, selectedLabel = tab.label)
        load(reset = true)
    }

    fun loadMore() {
        if (refreshIfCalendarDayChanged()) return
        val state = _uiState.value
        if (state.loading || state.loadingMore || !state.hasMore) return
        load(reset = false)
    }

    fun retry() = load(reset = true)

    fun isCalendarDayCurrent(day: Long?): Boolean = activeTab?.let(calendarDayForTab) == day

    /** Both the list and its day belong to this ViewModel, even when the source UI is recreated. */
    fun refreshIfCalendarDayChanged(): Boolean {
        if (activeTab == null || isCalendarDayCurrent(_uiState.value.calendarDay)) return false
        load(reset = true, clearItems = true)
        return true
    }

    private fun load(reset: Boolean, clearItems: Boolean = false) {
        val state = _uiState.value
        val tab = activeTab ?: return
        val page = if (reset) 1 else state.page + 1
        loadJob?.cancel()
        _uiState.update {
            val calendarDay = if (reset) calendarDayForTab(tab) else it.calendarDay
            val discard = clearItems || (reset && calendarDay != it.calendarDay)
            it.copy(
                loading = reset, loadingMore = !reset, errorMsg = "", calendarDay = calendarDay,
                comics = if (discard) emptyList() else it.comics,
                hasMore = if (discard) false else it.hasMore,
            )
        }
        loadJob = viewModelScope.launch {
            val result = api.homeList(page = page, tag = tab.tag, sort = tab.sort)
            ensureActive()
            when (result) {
                is ApiResult.Success -> {
                    val incoming = result.data.comics.distinctBy(JmComic::id)
                    _uiState.update { current ->
                        current.copy(
                            comics = if (reset) incoming else (current.comics + incoming).distinctBy { it.id },
                            loading = false,
                            loadingMore = false,
                            hasMore = incoming.isNotEmpty() && result.data.hasMore,
                            page = page,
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
    onTabSelect: ((ManwaTab, () -> Unit) -> Unit)? = null,
    catalogNavigation: (@Composable (String, (String) -> Unit) -> Unit)? = null,
    emptyMessageForTab: ((String) -> String?)? = null,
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

    fun selectTab(tab: ManwaTab) {
        val select = {
            if (onTabSelect != null && uiState.selectedKey == tab.key && uiState.errorMsg.isNotBlank()) {
                viewModel.retry()
            } else {
                viewModel.selectTab(tab)
            }
        }
        if (onTabSelect == null) select() else onTabSelect(tab, select)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (catalogNavigation != null) {
                Box(Modifier.weight(1f)) {
                    catalogNavigation(uiState.selectedKey) { key -> tabs.firstOrNull { it.key == key }?.let(::selectTab) }
                }
            } else {
                ManwaTabBar(
                    labels = tabs.map { it.label } + if (showCategory) listOf("分类") else emptyList(),
                    selectedIndex = mainSelectedIndex,
                    onSelect = { index ->
                        if (index < tabs.size) selectTab(tabs[index]) else if (showCategory) onOpenCategory()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            IconButton(onClick = { showLayoutSettings = true }) {
                Icon(Icons.Outlined.ViewModule, contentDescription = "布局设置")
            }
        }

        val emptyMessage = emptyMessageForTab?.invoke(uiState.selectedKey)
        when {
            !viewModel.isCalendarDayCurrent(uiState.calendarDay) -> LoadingState()
            uiState.loading && uiState.comics.isEmpty() -> LoadingState()
            uiState.errorMsg.isNotBlank() && uiState.comics.isEmpty() -> ErrorState(
                message = uiState.errorMsg,
                onRetry = viewModel::retry,
            )
            uiState.comics.isEmpty() && emptyMessage != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(emptyMessage)
                    TextButton(onClick = viewModel::retry) { Text("刷新") }
                }
            }
            else -> {
                if (settings.manwaPagerMode == ManwaPagerMode.Pager) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) {
                            PagerGrid(
                                comics = uiState.comics,
                                columnCount = columnCount,
                                coverRatio = coverRatio,
                                viewMode = viewMode,
                                onComicClick = onComicClick,
                            )
                        }
                        if (uiState.hasMore) {
                            Column(Modifier.align(Alignment.CenterHorizontally), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (uiState.errorMsg.isNotBlank()) Text(uiState.errorMsg, color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = viewModel::loadMore, enabled = !uiState.loadingMore) {
                                    Text(when {
                                        uiState.loadingMore -> "加载中…"
                                        uiState.errorMsg.isNotBlank() -> "重试加载更多"
                                        else -> "加载更多"
                                    })
                                }
                            }
                        }
                    }
                } else {
                    StreamGrid(
                        comics = uiState.comics,
                        loadingMore = uiState.loadingMore,
                        hasMore = uiState.hasMore,
                        loadMoreError = uiState.errorMsg,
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
    loadMoreError: String,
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
                    loadMoreError.isNotBlank() && hasMore -> {
                        Text(loadMoreError, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = onLoadMore) { Text("重试加载更多") }
                    }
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
