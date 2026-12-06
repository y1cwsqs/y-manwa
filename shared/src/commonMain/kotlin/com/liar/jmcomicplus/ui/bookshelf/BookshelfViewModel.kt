package com.liar.jmcomicplus.ui.bookshelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BookshelfUiState(
    val isLoading: Boolean = false,
    val comics: List<JmComic> = emptyList(),
    val revision: Int = 0,
)

/**
 * 「历史」页数据源：本地阅读历史（LocalWatchHistoryStore）。
 * 阅读器/视频页写入历史后 historyVersion 自增，这里自动重载，
 * 3D 滑动书架直接按最近观看时间倒序展示。
 */
class BookshelfViewModel(
    private val repository: ComicRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BookshelfUiState())
    val uiState: StateFlow<BookshelfUiState> = _uiState.asStateFlow()

    init {
        reload()
        viewModelScope.launch {
            repository.historyVersion.collect { reload() }
        }
    }

    fun reload() {
        _uiState.update {
            it.copy(
                isLoading = false,
                comics = repository.loadLocalWatchHistory(),
                revision = it.revision + 1,
            )
        }
    }

    fun removeComics(comics: List<JmComic>) {
        if (comics.isEmpty()) return
        repository.removeLocalWatchHistory(comics.map { it.id }.toSet())
    }

    fun clearHistory() {
        repository.clearLocalWatchHistory()
    }
}
