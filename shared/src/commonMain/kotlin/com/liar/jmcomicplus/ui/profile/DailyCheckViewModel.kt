package com.liar.jmcomicplus.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.DailyCheckInfo
import com.liar.jmcomicplus.data.model.currentLocalDate
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DailyCheckUiState(
    val isLoading: Boolean = true,
    val isError: Boolean = false,
    val errorMessage: String = "",
    val isLoggedIn: Boolean = false,
    val info: DailyCheckInfo? = null,
    val isCheckingIn: Boolean = false,
    val actionMessage: String = "",
)

class DailyCheckViewModel(private val repository: ComicRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(DailyCheckUiState(isLoggedIn = repository.settings.value.isLoggedIn))
    val uiState: StateFlow<DailyCheckUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            repository.settings.collectLatest { settings ->
                if (!settings.isLoggedIn) {
                    loadJob?.cancel()
                    _uiState.value = DailyCheckUiState(isLoggedIn = false, isLoading = false)
                } else {
                    _uiState.update { it.copy(isLoggedIn = true) }
                    load()
                }
            }
        }
    }

    fun load() {
        if (!repository.settings.value.isLoggedIn) {
            _uiState.update { it.copy(isLoggedIn = false, isLoading = false, info = null) }
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isError = false, errorMessage = "", actionMessage = "") }
            when (val result = repository.loadDailyCheckInfo()) {
                is ApiResult.Success -> _uiState.update { it.copy(isLoading = false, info = result.data) }
                is ApiResult.Error -> _uiState.update { it.copy(isLoading = false, isError = true, errorMessage = result.message) }
            }
        }
    }

    fun checkIn() {
        val info = _uiState.value.info ?: return
        if (_uiState.value.isCheckingIn) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingIn = true, actionMessage = "") }
            when (val result = repository.checkIn(info.dailyId)) {
                is ApiResult.Success -> {
                    repository.updateSettings { it.copy(lastCheckInDate = currentLocalDate()) }
                    _uiState.update { it.copy(isCheckingIn = false, actionMessage = result.data) }
                    load()
                }
                is ApiResult.Error -> _uiState.update { it.copy(isCheckingIn = false, actionMessage = result.message) }
            }
        }
    }
}
