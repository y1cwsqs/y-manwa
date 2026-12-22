package com.liar.jmcomicplus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.repository.ComicRepository
import com.liar.jmcomicplus.data.update.UpdateRepository
import com.liar.jmcomicplus.data.update.UpdateState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AppViewModel(
    repository: ComicRepository,
    updateRepository: UpdateRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.settings

    val updateState: StateFlow<UpdateState> = updateRepository.state

    init {
        viewModelScope.launch {
            settings.map { it.autoCheckUpdate }.distinctUntilChanged().collectLatest { enabled ->
                if (enabled) updateRepository.checkForUpdate()
            }
        }
    }
}
