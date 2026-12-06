package com.liar.jmcomicplus.data.update

sealed interface UpdateState {

    data object Idle : UpdateState

    data object Checking : UpdateState

    data class Available(val release: ReleaseInfo) : UpdateState

    data object UpToDate : UpdateState

    data object Failed : UpdateState
}
