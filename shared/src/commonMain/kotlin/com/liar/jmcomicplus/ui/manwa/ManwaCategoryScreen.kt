package com.liar.jmcomicplus.ui.manwa

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.components.ErrorState
import com.liar.jmcomicplus.ui.components.LoadingState
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ManwaCategoryUiState(
    val dim: String = "gender",
    val gender: String = "-1",
    val area: String = "",
    val end: String = "",
    val sort: String = "-1",
    val tag: String = "",
    val page: Int = 1,
    val comics: List<JmComic> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val errorMsg: String = "",
)

class ManwaCategoryViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(ManwaCategoryUiState())
    val uiState: StateFlow<ManwaCategoryUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        load(reset = true)
    }

    fun setDim(dim: String) {
        if (_uiState.value.dim == dim) return
        _uiState.update { it.copy(dim = dim) }
    }

    fun onFilterSelect(value: String) {
        when (_uiState.value.dim) {
            "gender" -> updateFilter { it.copy(gender = value) }
            "tag" -> updateFilter { it.copy(tag = value) }
            "area" -> updateFilter { it.copy(area = value) }
            "end" -> updateFilter { it.copy(end = value) }
            "sort" -> updateFilter { it.copy(sort = value) }
        }
    }

    private fun updateFilter(transform: (ManwaCategoryUiState) -> ManwaCategoryUiState) {
        _uiState.update(transform)
        load(reset = true)
    }

    fun retry() = load(reset = true)

    fun loadMore() {
        val state = _uiState.value
        if (state.loading || state.loadingMore || !state.hasMore) return
        load(reset = false)
    }

    private fun load(reset: Boolean) {
        val state = _uiState.value
        if (state.loading && !reset) return
        val page = if (reset) 1 else state.page + 1
        loadJob?.cancel()
        _uiState.update {
            it.copy(
                loading = reset, loadingMore = !reset, errorMsg = "",
                comics = if (reset) emptyList() else it.comics,
            )
        }
        loadJob = viewModelScope.launch {
            val result = ManwaApi.list(
                page = page,
                tag = state.tag,
                gender = state.gender,
                area = state.area,
                sort = state.sort,
                end = state.end,
            )
            ensureActive()
            when (result) {
                is ApiResult.Success -> {
                    val incoming = result.data.comics.distinctBy(JmComic::id)
                    _uiState.update { s ->
                        s.copy(
                            comics = if (reset) incoming else (s.comics + incoming).distinctBy { it.id },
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

/** 筛选维度（key to 显示名）。 */
private val filterDims = listOf(
    "gender" to "向性",
    "tag" to "标签",
    "area" to "地区",
    "end" to "状态",
    "sort" to "排序",
)

private val genderOptions = listOf("-1" to "全部", "2" to "一般向", "0" to "BL向", "1" to "禁漫", "3" to "TL向", "4" to "GL向")
private val areaOptions = listOf("" to "全部", "2" to "韩国", "3" to "日漫", "4" to "国漫", "5" to "台漫", "6" to "其他")
private val endOptions = listOf("" to "全部", "2" to "连载中", "1" to "完结")
private val sortOptions = listOf("-1" to "最新", "0" to "最旧", "1" to "收藏", "2" to "新漫")
private val tagOptions = listOf("" to "全部") + manwaTagOptions

private fun dimOptions(dim: String): List<Pair<String, String>> = when (dim) {
    "gender" -> genderOptions
    "tag" -> tagOptions
    "area" -> areaOptions
    "end" -> endOptions
    "sort" -> sortOptions
    else -> emptyList()
}

private fun dimSelected(state: ManwaCategoryUiState): String = when (state.dim) {
    "gender" -> state.gender
    "tag" -> state.tag
    "area" -> state.area
    "end" -> state.end
    "sort" -> state.sort
    else -> ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManwaCategoryScreen(
    onBack: () -> Unit,
    onComicClick: (JmComic) -> Unit,
    viewModel: ManwaCategoryViewModel = viewModel { ManwaCategoryViewModel() },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = wallpaperPageColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            TopAppBar(
                title = { Text("漫画分类 · 漫蛙") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            val dimIndex = filterDims.indexOfFirst { it.first == uiState.dim }.coerceAtLeast(0)
            ManwaTabBar(
                labels = filterDims.map { it.second },
                selectedIndex = dimIndex,
                onSelect = { index -> viewModel.setDim(filterDims[index].first) },
            )
            FilterChipsRow(
                options = dimOptions(uiState.dim),
                selected = dimSelected(uiState),
                onSelect = viewModel::onFilterSelect,
            )

            when {
                uiState.loading && uiState.comics.isEmpty() -> LoadingState()
                uiState.errorMsg.isNotBlank() && uiState.comics.isEmpty() -> ErrorState(
                    message = uiState.errorMsg,
                    onRetry = viewModel::retry,
                )
                uiState.comics.isEmpty() -> EmptyState(
                    icon = Icons.Filled.CollectionsBookmark,
                    title = "这个筛选下没有内容",
                    subtitle = "换个标签或地区试试",
                )
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(settings.manwaColumnCount),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                    ) {
                        items(uiState.comics, key = { it.id }) { comic ->
                            ComicCard(
                                comic = comic,
                                onClick = { clicked, _ -> onComicClick(clicked) },
                                coverRatio = settings.manwaCoverRate.ratio,
                                viewMode = settings.manwaViewMode,
                            )
                        }
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                when {
                                    uiState.loadingMore -> LoadingState()
                                    uiState.errorMsg.isNotBlank() && uiState.hasMore -> {
                                        Text(uiState.errorMsg, color = MaterialTheme.colorScheme.error)
                                        TextButton(onClick = viewModel::loadMore) { Text("重试加载更多") }
                                    }
                                    uiState.hasMore -> TextButton(onClick = viewModel::loadMore) { Text("加载更多") }
                                    else -> Text("没有更多了")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipsRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(label) },
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    }
}
