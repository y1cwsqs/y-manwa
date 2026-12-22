package com.liar.jmcomicplus.data.update

expect fun supportsApkInstall(): Boolean

sealed interface ApkUpdateResult {

    data object InstallRequested : ApkUpdateResult

    data class Failed(val reason: ApkUpdateFailure, val httpStatus: Int? = null) : ApkUpdateResult
}

enum class ApkUpdateFailure {
    DOWNLOAD, UNTRUSTED_SOURCE, INVALID_APK, WRONG_PACKAGE, NOT_NEWER, WRONG_SIGNATURE,
    INSTALL_PERMISSION, NO_INSTALLER,
}

expect suspend fun performApkUpdate(
    release: ReleaseInfo,
    onProgress: (Float?) -> Unit,
): ApkUpdateResult
