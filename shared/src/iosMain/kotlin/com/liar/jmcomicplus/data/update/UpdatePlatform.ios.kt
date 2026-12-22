package com.liar.jmcomicplus.data.update

actual fun supportsApkInstall(): Boolean = false

actual suspend fun performApkUpdate(
    release: ReleaseInfo,
    onProgress: (Float?) -> Unit,
): ApkUpdateResult = ApkUpdateResult.Failed(ApkUpdateFailure.NO_INSTALLER)
