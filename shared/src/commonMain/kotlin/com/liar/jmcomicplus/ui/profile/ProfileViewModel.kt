package com.liar.jmcomicplus.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class ProfileUiState(
    val settings: AppSettings = AppSettings(),
    val imageHost: String = "",
)

class ProfileViewModel(
    private val repository: ComicRepository,
) : ViewModel() {
    val uiState: StateFlow<ProfileUiState> = repository.settings
        .map { settings -> ProfileUiState(settings = settings, imageHost = repository.effectiveImageHost()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ProfileUiState(repository.settings.value),
        )

    fun logout() {
        repository.logout()
    }
}
