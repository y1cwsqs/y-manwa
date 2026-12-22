package com.liar.jmcomicplus.ui.manwa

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.data.network.nhentai.NhentaiApi
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.components.ErrorState
import com.liar.jmcomicplus.ui.components.LoadingState
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManwaScreen(
    onBack: () -> Unit,
    onComicClick: (JmComic) -> Unit,
    initialSearchOpen: Boolean = false,
    initialQuery: String? = null,
    onInitialQueryConsumed: () -> Unit = {},
    api: ComicSourceApi = ManwaApi,
    tabs: List<ManwaTab> = allManwaTabs,
    searchScope: String? = null,
    viewModel: ManwaViewModel = viewModel(key = "list-${api.title}") {
        ManwaViewModel(api, tabs)
    },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val isNhentai = api === NhentaiApi

    LaunchedEffect(initialSearchOpen, initialQuery) {
        if (initialSearchOpen || initialQuery != null) viewModel.openSearch()
        if (initialQuery != null) {
            viewModel.onSearchTextChange(initialQuery)
            viewModel.submitSearch()
        }
        if (initialSearchOpen || initialQuery != null) onInitialQueryConsumed()
    }

    Scaffold(
        containerColor = wallpaperPageColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (uiState.keyword.isBlank()) {
                            "${api.title}漫画"
                        } else {
                            val queryLabel = if (isNhentai) nhentaiQueryLabel(uiState.keyword) else uiState.keyword
                            "${api.title} · $queryLabel"
                        },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::toggleSearch) {
                        Icon(
                            imageVector = if (uiState.searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = if (uiState.searchOpen) "关闭搜索" else "搜索",
                        )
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
            if (uiState.searchOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = uiState.searchText,
                        onValueChange = viewModel::onSearchTextChange,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text(when {
                            isNhentai -> "输入书名、标签或 #编号"
                            searchScope != null -> "输入关键词"
                            else -> "输入漫画名或作者"
                        }) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
                    )
                    Button(onClick = viewModel::submitSearch) {
                        Text("搜索")
                    }
                }
                searchScope?.let {
                    Text(it, Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val selectedIndex = tabs.indexOfFirst { it.key == uiState.selectedKey }.coerceAtLeast(0)
                ManwaTabBar(
                    labels = tabs.map { it.label },
                    selectedIndex = selectedIndex,
                    onSelect = viewModel::selectTab,
                )
            }

            when {
                uiState.isLoading && uiState.comics.isEmpty() -> LoadingState()
                uiState.errorMsg.isNotBlank() && uiState.comics.isEmpty() -> ErrorState(
                    message = uiState.errorMsg,
                    onRetry = viewModel::retry,
                )
                uiState.comics.isEmpty() -> EmptyState(
                    icon = Icons.Filled.CollectionsBookmark,
                    title = "${api.title}暂无内容",
                    subtitle = "换个关键词，或检查线路/代理后重试",
                )
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(settings.manwaColumnCount),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                when {
                                     uiState.isLoadingMore -> LoadingState()
                                    uiState.errorMsg.isNotBlank() -> {
                                        Text(uiState.errorMsg, color = MaterialTheme.colorScheme.error)
                                        TextButton(onClick = viewModel::loadMore) { Text("重试加载更多") }
                                    }
                                    uiState.hasMore -> TextButton(onClick = viewModel::loadMore) {
                                        Text("加载更多")
                                    }
                                    else -> Text(text = "没有更多了")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
