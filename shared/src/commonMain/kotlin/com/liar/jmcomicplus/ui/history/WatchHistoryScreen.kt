package com.liar.jmcomicplus.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.common_go_login
import com.liar.jmcomicplus.generated.resources.common_load_more
import com.liar.jmcomicplus.generated.resources.common_retry
import com.liar.jmcomicplus.generated.resources.history_empty_hint
import com.liar.jmcomicplus.generated.resources.history_empty_title
import com.liar.jmcomicplus.generated.resources.history_need_login
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.ui.components.ComicCard
import com.liar.jmcomicplus.ui.components.ContainedLoading
import com.liar.jmcomicplus.ui.components.EmptyState

import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
import com.liar.jmcomicplus.ui.adaptive.comicGridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
@Composable
fun WatchHistoryScreen(
    onComicClick: (JmComic, Rect?) -> Unit,
    onNavigateToLogin: () -> Unit,
    viewModel: WatchHistoryViewModel = viewModel { WatchHistoryViewModel(AppContainer.repository) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    when {

        uiState.isLoading && uiState.comics.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ContainedLoading()
        }
        uiState.isError && uiState.comics.isEmpty() -> ErrorHistory(uiState.errorMessage) {
            viewModel.load(reset = true)
        }
        uiState.comics.isEmpty() -> EmptyState(
            icon = Icons.Filled.History,
            title = stringResource(Res.string.history_empty_title),
            subtitle = stringResource(Res.string.history_empty_hint),
            modifier = Modifier.fillMaxSize(),
        )
        else -> {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val gridState = rememberLazyGridState()
                LazyVerticalGrid(
                    columns = comicGridCells(maxWidth),
                    modifier = Modifier
                        .fillMaxSize()
                        .mouseDragScroll(Orientation.Vertical, gridState),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(uiState.comics, key = { it.id }) { comic ->
                        ComicCard(comic = comic, onClick = onComicClick)
                    }
                    if (uiState.hasMore || uiState.loadingMore) {
                        item(key = "history-more") {
                            Box(Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                                if (uiState.loadingMore) {
                                    ContainedLoading()
                                } else {
                                    Button(onClick = { viewModel.load(reset = false) }) { Text(stringResource(Res.string.common_load_more)) }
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
private fun LoginRequired(onNavigateToLogin: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.history_need_login))
            Button(onClick = onNavigateToLogin) { Text(stringResource(Res.string.common_go_login)) }
        }
    }
}

@Composable
private fun ErrorHistory(message: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(message)
            Button(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
        }
    }
}
