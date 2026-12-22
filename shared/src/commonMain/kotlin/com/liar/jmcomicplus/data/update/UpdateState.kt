package com.liar.jmcomicplus.data.update

sealed interface UpdateState {

    data object Idle : UpdateState

    data object Checking : UpdateState

    data class Available(val release: ReleaseInfo, val automatic: Boolean) : UpdateState

    data object UpToDate : UpdateState

    data object NoStableRelease : UpdateState

    data object NoCompatibleAsset : UpdateState

    data class Failed(val httpStatus: Int? = null, val rateLimited: Boolean = false) : UpdateState
}
