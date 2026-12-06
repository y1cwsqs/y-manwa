package com.liar.jmcomicplus.data.update

expect fun supportsApkInstall(): Boolean

sealed interface ApkUpdateResult {

    data object Installed : ApkUpdateResult

    data class Failed(val httpStatus: Int? = null) : ApkUpdateResult
}

expect suspend fun performApkUpdate(
    downloadUrl: String,
    onProgress: (Float?) -> Unit,
): ApkUpdateResult
