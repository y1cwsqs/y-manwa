package com.liar.jmcomicplus.ui.favorite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FavoriteUiState(
    val isLoading: Boolean = false,
    val isError: Boolean = false,
    val errorMessage: String = "",
    val isLoggedIn: Boolean = false,
    val comics: List<JmComic> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
)

/**
 * 收藏页：登录态拉取禁漫云端收藏（分页）；未登录态回退到本地收藏。
 */
class FavoriteViewModel(private val repository: ComicRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(
        FavoriteUiState(
            isLoggedIn = repository.settings.value.isLoggedIn,
            comics = if (repository.settings.value.isLoggedIn) emptyList() else repository.loadLocalFavorites(ComicSources.JM),
        ),
    )
    val uiState: StateFlow<FavoriteUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            repository.settings.collectLatest { settings ->
                if (!settings.isLoggedIn) {
                    loadJob?.cancel()
                    _uiState.value = FavoriteUiState(
                        isLoggedIn = false,
                        comics = repository.loadLocalFavorites(ComicSources.JM),
                    )
                } else {
                    _uiState.update { it.copy(isLoggedIn = true) }
                    load(reset = true)
                }
            }
        }
    }

    fun load(reset: Boolean = true) {
        if (!repository.settings.value.isLoggedIn) {
            _uiState.update {
                it.copy(isLoggedIn = false, isLoading = false, comics = repository.loadLocalFavorites(ComicSources.JM))
            }
            return
        }
        val previous = _uiState.value
        if (!reset && (previous.loadingMore || !previous.hasMore)) return
        val page = if (reset) 1 else previous.page + 1
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isLoggedIn = true, isLoading = reset, loadingMore = !reset, isError = false, errorMessage = "")
            }
            when (val result = repository.loadFavorites(page)) {
                is ApiResult.Success -> _uiState.update {
                    val merged = if (reset) result.data.comics else (it.comics + result.data.comics).distinctBy(JmComic::id)
                    it.copy(
                        isLoading = false,
                        loadingMore = false,
                        comics = merged,
                        page = page,
                        hasMore = merged.size < result.data.total && result.data.comics.isNotEmpty(),
                    )
                }
                is ApiResult.Error -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadingMore = false,
                        isError = reset && it.comics.isEmpty(),
                        errorMessage = result.message,
                    )
                }
            }
        }
    }
}
