package com.liar.jmcomicplus.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.HomeCategory
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(

    val isLoading: Boolean = true,

    val isRefreshing: Boolean = false,
    val isError: Boolean = false,
    val errorMsg: String = "",
    val categories: List<HomeCategory> = emptyList(),
)

class HomeViewModel(
    private val repository: ComicRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {

        val cached = repository.loadHomeCache()
        if (cached != null) {
            _uiState.update {
                it.copy(isLoading = false, isRefreshing = false, categories = cached)
            }
        }
        load(userInitiated = false)
    }

    fun load(userInitiated: Boolean = true) {
        viewModelScope.launch {
            val hasContent = _uiState.value.categories.isNotEmpty()
            _uiState.update {
                it.copy(
                    isLoading = !hasContent,
                    isRefreshing = userInitiated && hasContent,
                    isError = false,
                    errorMsg = "",
                )
            }
            when (val result = repository.loadHome()) {
                is ApiResult.Success -> {
                    repository.saveHomeCache(result.data)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isError = false,
                            categories = result.data,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        if (it.categories.isEmpty()) {

                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                isError = true,
                                errorMsg = result.message,
                            )
                        } else {

                            it.copy(isLoading = false, isRefreshing = false)
                        }
                    }
                }
            }
        }
    }
}
