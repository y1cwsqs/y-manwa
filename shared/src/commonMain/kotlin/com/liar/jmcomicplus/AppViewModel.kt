package com.liar.jmcomicplus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.repository.ComicRepository
import com.liar.jmcomicplus.data.update.UpdateRepository
import com.liar.jmcomicplus.data.update.UpdateState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AppViewModel(
    repository: ComicRepository,
    updateRepository: UpdateRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.settings

    val updateState: StateFlow<UpdateState> = updateRepository.state

    // 「Y生漫画」为独立应用，不使用原项目（JMComicPlus）的更新源，故不做自动更新检查，
    // 避免误弹更新页并引导下载到其他应用。
}
