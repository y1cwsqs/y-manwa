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
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.components.ErrorState
import com.liar.jmcomicplus.ui.components.LoadingState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManwaScreen(
    onBack: () -> Unit,
    onComicClick: (JmComic) -> Unit,
    initialSearchOpen: Boolean = false,
    api: ComicSourceApi = ManwaApi,
    viewModel: ManwaViewModel = viewModel(key = "list-${api.title}") {
        ManwaViewModel(api)
    },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (initialSearchOpen) viewModel.openSearch()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (uiState.keyword.isBlank()) {
                            "${api.title}漫画"
                        } else {
                            "${api.title} · ${uiState.keyword}"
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
                            contentDescription = "搜索",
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
                        placeholder = { Text("输入漫画名或作者") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
                    )
                    Button(onClick = viewModel::submitSearch) {
                        Text("搜索")
                    }
                }
            } else {
                val selectedIndex = allManwaTabs.indexOfFirst { it.key == uiState.selectedKey }.coerceAtLeast(0)
                ManwaTabBar(
                    labels = allManwaTabs.map { it.label },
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
