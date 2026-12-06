package com.liar.jmcomicplus.ui.manwa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSourceApi
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ManwaUiState(
    val selectedKey: String = allManwaTabs.first().key,
    val comics: List<JmComic> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val errorMsg: String = "",
    val page: Int = 1,
    val hasMore: Boolean = true,
    val keyword: String = "",
    val searchText: String = "",
    val searchOpen: Boolean = false,
)

class ManwaViewModel(
    private val api: ComicSourceApi = ManwaApi,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ManwaUiState())
    val uiState: StateFlow<ManwaUiState> = _uiState.asStateFlow()

    init {
        load(reset = true)
    }

    fun selectTab(index: Int) {
        val tab = allManwaTabs.getOrNull(index) ?: return
        if (_uiState.value.selectedKey == tab.key) return
        _uiState.update { it.copy(selectedKey = tab.key) }
        load(reset = true)
    }

    fun toggleSearch() {
        _uiState.update { it.copy(searchOpen = !it.searchOpen, searchText = "") }
    }

    fun openSearch() {
        _uiState.update { it.copy(searchOpen = true) }
    }

    fun onSearchTextChange(value: String) {
        _uiState.update { it.copy(searchText = value) }
    }

    fun submitSearch() {
        val text = _uiState.value.searchText.trim()
        _uiState.update { it.copy(keyword = text, page = 1) }
        load(reset = true)
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        load(reset = false)
    }

    fun retry() {
        load(reset = true)
    }

    private fun load(reset: Boolean) {
        val state = _uiState.value
        val nextPage = if (reset) 1 else state.page + 1
        _uiState.update {
            it.copy(
                isLoading = reset,
                isLoadingMore = !reset,
                errorMsg = "",
                page = nextPage,
            )
        }
        viewModelScope.launch {
            val current = _uiState.value
            val tab = allManwaTabs.firstOrNull { it.key == current.selectedKey }
            val result = if (current.keyword.isBlank()) {
                api.homeList(page = nextPage, tag = tab?.tag ?: "", sort = tab?.sort ?: "-1")
            } else {
                api.searchComics(keyword = current.keyword, page = nextPage)
            }
            when (result) {
                is ApiResult.Success -> {
                    val incoming = result.data.comics
                    _uiState.update { s ->
                        s.copy(
                            comics = if (reset) incoming else (s.comics + incoming).distinctBy { it.id },
                            isLoading = false,
                            isLoadingMore = false,
                            hasMore = incoming.isNotEmpty() && result.data.hasMore,
                            errorMsg = "",
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMsg = result.message,
                        )
                    }
                }
            }
        }
    }
}
