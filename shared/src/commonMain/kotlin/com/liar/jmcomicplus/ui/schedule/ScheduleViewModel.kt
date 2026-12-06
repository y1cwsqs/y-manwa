package com.liar.jmcomicplus.ui.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.WeekCategory
import com.liar.jmcomicplus.data.model.WeekData
import com.liar.jmcomicplus.data.model.WeekType
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ScheduleMode { Weekly, Monthly }

data class ScheduleUiState(

    val isLoading: Boolean = true,
    val isError: Boolean = false,
    val errorMsg: String = "",
    val mode: ScheduleMode = ScheduleMode.Weekly,
    val types: List<WeekType> = emptyList(),
    val categories: List<WeekCategory> = emptyList(),
    val selectedTypeId: String = "",
    val selectedCategoryId: String = "",
    val selectedCategoryTitle: String = "",

    val isComicsLoading: Boolean = false,
    val comicsError: Boolean = false,
    val comicsErrorMsg: String = "",
    val comics: List<JmComic> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,

    val isRefreshing: Boolean = false,
)

class ScheduleViewModel(
    private val repository: ComicRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScheduleUiState())
    val uiState: StateFlow<ScheduleUiState> = _uiState.asStateFlow()

    private var comicsRequestId = 0

    private var scheduleRequestId = 0

    init {
        load()
    }

    fun switchMode(mode: ScheduleMode) {
        if (mode == _uiState.value.mode) return
        _uiState.update { it.copy(mode = mode) }
        load()
    }

    fun load() {
        val requestedMode = _uiState.value.mode
        val requestId = ++scheduleRequestId
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isError = false, errorMsg = "") }
            val result = if (requestedMode == ScheduleMode.Weekly) {
                repository.loadSchedule()
            } else {
                repository.loadMonthSchedule()
            }
            if (requestId != scheduleRequestId || requestedMode != _uiState.value.mode) return@launch
            when (result) {
                is ApiResult.Success -> {
                    val types = result.data.types
                    val categories = result.data.categories
                    val firstCategory = categories.firstOrNull()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isError = false,
                            types = types,
                            categories = categories,
                            selectedTypeId = types.firstOrNull()?.id ?: "",
                            selectedCategoryId = firstCategory?.id ?: "",
                            selectedCategoryTitle = firstCategory?.title ?: "",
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

    fun selectType(typeId: String) {
        if (typeId == _uiState.value.selectedTypeId) return
        _uiState.update { it.copy(selectedTypeId = typeId) }
        loadComics(reset = true)
    }

    fun selectCategory(category: WeekCategory) {
        _uiState.update {
            it.copy(selectedCategoryId = category.id, selectedCategoryTitle = category.title)
        }
        loadComics(reset = true)
    }

    fun loadComics(reset: Boolean = false) {
        val state = _uiState.value
        if (state.selectedCategoryId.isBlank() || state.selectedTypeId.isBlank()) return

        if (!reset && state.loadingMore) return
        if (!reset && !state.hasMore) return
        val requestId = ++comicsRequestId
        val page = if (reset) 1 else state.page + 1
        val hasContent = state.comics.isNotEmpty()
        val requestedMode = state.mode

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isComicsLoading = !hasContent && reset,
                    isRefreshing = hasContent && reset,
                    loadingMore = !reset && hasContent,
                    comicsError = false,
                    comicsErrorMsg = "",
                )
            }
            val result = if (requestedMode == ScheduleMode.Weekly) {
                repository.loadScheduleComics(
                    categoryId = state.selectedCategoryId,
                    typeId = state.selectedTypeId,
                    page = page,
                )
            } else {
                repository.loadMonthComics(
                    categoryId = state.selectedCategoryId,
                    typeId = state.selectedTypeId,
                    page = page,
                )
            }
            when (result) {
                is ApiResult.Success -> {
                    if (requestId != comicsRequestId || requestedMode != _uiState.value.mode) return@launch
                    _uiState.update {
                        val merged = if (reset) {
                            result.data.comics
                        } else {
                            (it.comics + result.data.comics).distinctBy { comic -> comic.id }
                        }
                        it.copy(
                            isComicsLoading = false,
                            isRefreshing = false,
                            loadingMore = false,
                            comics = merged,
                            page = page,
                            hasMore = result.data.comics.isNotEmpty() && merged.size < result.data.total,
                        )
                    }
                }
                is ApiResult.Error -> {
                    if (requestId != comicsRequestId || requestedMode != _uiState.value.mode) return@launch
                    _uiState.update {
                        if (it.comics.isEmpty()) {
                            it.copy(
                                isComicsLoading = false,
                                isRefreshing = false,
                                loadingMore = false,
                                comicsError = true,
                                comicsErrorMsg = result.message,
                            )
                        } else {
                            it.copy(isComicsLoading = false, isRefreshing = false, loadingMore = false)
                        }
                    }
                }
            }
        }
    }
}
