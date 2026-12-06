package com.liar.jmcomicplus.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.SearchCategory
import com.liar.jmcomicplus.data.model.SearchDiscovery
import com.liar.jmcomicplus.data.model.SearchOrder
import com.liar.jmcomicplus.data.model.SearchType
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val order: SearchOrder = SearchOrder.Newest,
    val category: SearchCategory = SearchCategory.General,
    val type: SearchType = SearchType.Photos,
    val isSearchActive: Boolean = false,
    val history: List<String> = emptyList(),

    val discovery: SearchDiscovery = SearchDiscovery(),
    val isLoading: Boolean = false,
    val isError: Boolean = false,
    val errorMsg: String = "",
    val results: List<JmComic> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val redirectComic: JmComic? = null,
)

class SearchViewModel(
    private val repository: ComicRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SearchUiState(history = repository.searchHistory.value))
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var requestId = 0L

    init {
        _uiState.update { it.copy(discovery = repository.searchDiscovery()) }
        viewModelScope.launch {
            repository.searchHistory.collect { history ->
                _uiState.update { it.copy(history = history) }
            }
        }
    }

    fun onQueryChange(value: String) {
        _uiState.update {
            it.copy(
                query = value,
                isSearchActive = true,
                isError = false,
                errorMsg = "",
            )
        }
    }

    fun openSearch() {
        _uiState.update { it.copy(isSearchActive = true) }
    }

    fun closeSearch() {
        _uiState.update { it.copy(isSearchActive = false) }
    }

    fun onHistoryClick(query: String) {
        onQueryChange(query)
        search()
        closeSearch()
    }

    fun applyFilters(type: SearchType, order: SearchOrder) {
        if (type == _uiState.value.type && order == _uiState.value.order) return
        _uiState.update { it.copy(type = type, order = order) }
        search()
    }

    fun setOrder(order: SearchOrder) {
        applyFilters(_uiState.value.type, order)
    }

    fun setCategory(category: SearchCategory) {
        if (category == _uiState.value.category) return
        _uiState.update { it.copy(category = category) }
        search()
    }

    fun setType(type: SearchType) {
        applyFilters(type, _uiState.value.order)
    }

    fun search() {
        val snapshot = _uiState.value

        val query = snapshot.query.trim()
        repository.addSearchHistory(query)
        val currentRequest = ++requestId
        searchJob?.cancel()
        loadMoreJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isError = false,
                    errorMsg = "",
                    results = emptyList(),
                    page = 1,
                    hasMore = false,
                    redirectComic = null,
                )
            }
            when (
                val result = repository.searchComics(
                    page = 1,
                    query = query,
                    order = snapshot.order.apiValue,
                    category = snapshot.category.apiValue,
                    type = snapshot.type.apiValue,
                )
            ) {
                is ApiResult.Success -> {
                    if (currentRequest != requestId) return@launch
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            results = result.data.comics,
                            page = 1,
                            hasMore = result.data.comics.size < result.data.total,
                            redirectComic = result.data.redirectComic,
                        )
                    }
                }
                is ApiResult.Error -> {
                    if (currentRequest != requestId) return@launch
                    _uiState.update {
                        it.copy(isLoading = false, isError = true, errorMsg = result.message)
                    }
                }
            }
        }
    }

    fun loadMore() {
        val snapshot = _uiState.value
        if (snapshot.isLoading || snapshot.loadingMore || !snapshot.hasMore) return
        val currentRequest = requestId
        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _uiState.update { it.copy(loadingMore = true) }
            when (
                val result = repository.searchComics(
                    page = snapshot.page + 1,
                    query = snapshot.query.trim(),
                    order = snapshot.order.apiValue,
                    category = snapshot.category.apiValue,
                    type = snapshot.type.apiValue,
                )
            ) {
                is ApiResult.Success -> {
                    if (currentRequest != requestId) return@launch
                    _uiState.update {
                        val merged = (it.results + result.data.comics).distinctBy { comic -> comic.id }
                        it.copy(
                            loadingMore = false,
                            results = merged,
                            page = snapshot.page + 1,
                            hasMore = merged.size < result.data.total && result.data.comics.isNotEmpty(),
                        )
                    }
                }
                is ApiResult.Error -> {
                    if (currentRequest != requestId) return@launch
                    _uiState.update { it.copy(loadingMore = false) }
                }
            }
        }
    }

    fun clearHistory() {
        repository.clearSearchHistory()
    }

    fun consumeRedirect() {
        _uiState.update { it.copy(redirectComic = null) }
    }
}
