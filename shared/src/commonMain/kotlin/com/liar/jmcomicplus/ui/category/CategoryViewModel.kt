package com.liar.jmcomicplus.ui.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.CategoryOrder
import com.liar.jmcomicplus.data.model.ComicCategory
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CategoryUiState(

    val isLoading: Boolean = true,
    val isError: Boolean = false,
    val errorMsg: String = "",
    val categories: List<ComicCategory> = emptyList(),
    val tagList: List<String> = emptyList(),
    val selectedCategoryId: String = "",
    val selectedSubCategoryId: String = "",
    val order: CategoryOrder = CategoryOrder.Newest,

    val comicsLoading: Boolean = false,
    val comicsError: Boolean = false,
    val comicsErrorMsg: String = "",
    val comics: List<JmComic> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
)

class CategoryViewModel(
    private val repository: ComicRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CategoryUiState())
    val uiState: StateFlow<CategoryUiState> = _uiState.asStateFlow()

    private var comicsRequestId = 0

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isError = false, errorMsg = "") }
            when (val result = repository.loadCategories()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isError = false,
                            categories = result.data.categories,
                            tagList = result.data.tagList,

                            selectedCategoryId = "",
                            selectedSubCategoryId = "",
                            comics = emptyList(),
                            page = 1,
                            hasMore = false,
                        )
                    }
                    loadComics(reset = true)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isLoading = false, isError = true, errorMsg = result.message)
                    }
                }
            }
        }
    }

    fun selectCategory(category: ComicCategory) {
        _uiState.update {
            it.copy(selectedCategoryId = category.slug, selectedSubCategoryId = "")
        }
        loadComics(reset = true)
    }

    fun selectSubCategory(category: ComicCategory) {
        _uiState.update { it.copy(selectedSubCategoryId = category.slug) }
        loadComics(reset = true)
    }

    fun selectOrder(order: CategoryOrder) {
        if (order == _uiState.value.order) return
        _uiState.update { it.copy(order = order) }
        loadComics(reset = true)
    }

    fun currentSubCategories(): List<ComicCategory> {
        val state = _uiState.value
        return state.categories
            .firstOrNull { it.slug == state.selectedCategoryId }
            ?.subCategories
            .orEmpty()
    }

    fun loadComics(reset: Boolean = false) {
        val state = _uiState.value

        if (!reset && (state.loadingMore || !state.hasMore)) return
        val requestId = ++comicsRequestId
        val page = if (reset) 1 else state.page + 1
        val hasContent = state.comics.isNotEmpty()
        val categoryParam = listOf(state.selectedCategoryId, state.selectedSubCategoryId)
            .filter { it.isNotBlank() }
            .joinToString("_")

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    comicsLoading = !hasContent && reset,
                    loadingMore = !reset && hasContent,
                    comicsError = false,
                    comicsErrorMsg = "",
                )
            }
            when (val result = repository.loadCategoryComics(
                categoryId = categoryParam,
                order = state.order.apiValue,
                page = page,
            )) {
                is ApiResult.Success -> {
                    if (requestId != comicsRequestId) return@launch
                    _uiState.update {
                        val merged = if (reset) {
                            result.data.comics
                        } else {
                            (it.comics + result.data.comics).distinctBy { comic -> comic.id }
                        }
                        it.copy(
                            comicsLoading = false,
                            loadingMore = false,
                            comics = merged,
                            page = page,
                            hasMore = result.data.comics.isNotEmpty() && merged.size < result.data.total,
                        )
                    }
                }
                is ApiResult.Error -> {
                    if (requestId != comicsRequestId) return@launch
                    _uiState.update {
                        if (it.comics.isEmpty()) {
                            it.copy(comicsLoading = false, comicsError = true, comicsErrorMsg = result.message)
                        } else {
                            it.copy(comicsLoading = false, loadingMore = false)
                        }
                    }
                }
            }
        }
    }
}
