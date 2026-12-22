package com.liar.jmcomicplus.data.network.wnacg

import com.liar.jmcomicplus.data.network.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal sealed interface WnacgAccountStatus {
    data object Unknown : WnacgAccountStatus
    data object Checking : WnacgAccountStatus
    data object SignedOut : WnacgAccountStatus
    data object SignedIn : WnacgAccountStatus
    data class Unverified(val message: String) : WnacgAccountStatus
}

/** Account status is verified against the official account menu or member center, not inferred from cookies or categories. */
internal object WnacgAccount {
    private val _state = MutableStateFlow<WnacgAccountStatus>(WnacgAccountStatus.Unknown)
    val state: StateFlow<WnacgAccountStatus> = _state.asStateFlow()
    private val refreshMutex = Mutex()

    /** The category is loaded from the official gallery in this same session before publishing status. */
    suspend fun refresh(): WnacgAccountStatus = refreshMutex.withLock {
        val previous = _state.value
        _state.value = WnacgAccountStatus.Checking
        try {
            val result = when (val page = WnacgApi.fetchAccountPage()) {
                is ApiResult.Error -> WnacgAccountStatus.Unverified(page.message)
                is ApiResult.Success -> when (page.data.markers) {
                    WnacgAccountMarkers.SIGNED_IN -> {
                        WnacgApi.updateKoreanCategoryFromAccountPage(page.data.albumsHtml)
                        WnacgAccountStatus.SignedIn
                    }
                    WnacgAccountMarkers.SIGNED_OUT -> {
                        WnacgApi.updateKoreanCategoryFromAccountPage(null)
                        WnacgAccountStatus.SignedOut
                    }
                    WnacgAccountMarkers.UNRECOGNIZED -> WnacgAccountStatus.Unverified(
                        "暂时无法识别官网账号状态。如果网页已显示「我的空間」，无需重新登录，可稍后再点「验证登录」。",
                    )
                }
            }
            _state.value = result
            result
        } finally {
            // If a screen is disposed mid-request, do not leave the shared state stuck at Checking.
            if (_state.value == WnacgAccountStatus.Checking) _state.value = previous
        }
    }
}
