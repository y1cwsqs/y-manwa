package com.liar.jmcomicplus.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.update.ApkUpdateResult
import com.liar.jmcomicplus.data.update.UpdateRepository
import com.liar.jmcomicplus.data.update.UpdateState
import com.liar.jmcomicplus.data.update.performApkUpdate
import com.liar.jmcomicplus.data.update.supportsApkInstall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface DownloadState {
    data object Idle : DownloadState

    data class Downloading(val progress: Float?) : DownloadState

    data class Failed(val httpStatus: Int? = null) : DownloadState
}

class UpdateViewModel(
    private val repository: UpdateRepository,
) : ViewModel() {

    val state: StateFlow<UpdateState> = repository.state

    val canDownloadAndInstall: Boolean = supportsApkInstall()

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download: StateFlow<DownloadState> = _download.asStateFlow()

    init {

        viewModelScope.launch { repository.checkForUpdate() }
    }

    fun retryCheck() {
        viewModelScope.launch { repository.checkForUpdate(force = true) }
    }

    fun startDownload() {
        val release = (repository.state.value as? UpdateState.Available)?.release ?: return
        if (_download.value !is DownloadState.Idle) return
        viewModelScope.launch {
            _download.value = DownloadState.Downloading(null)
            val result = performApkUpdate(release.apkUrl) { progress ->
                _download.value = DownloadState.Downloading(progress)
            }
            _download.value = when (result) {
                is ApkUpdateResult.Installed -> DownloadState.Idle
                is ApkUpdateResult.Failed -> DownloadState.Failed(result.httpStatus)
            }
        }
    }

    fun dismissDownload() {
        if (_download.value is DownloadState.Failed) {
            _download.value = DownloadState.Idle
        }
    }
}
