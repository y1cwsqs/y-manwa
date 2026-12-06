package com.liar.jmcomicplus.data.update

actual fun supportsApkInstall(): Boolean = false

actual suspend fun performApkUpdate(
    downloadUrl: String,
    onProgress: (Float?) -> Unit,
): ApkUpdateResult = ApkUpdateResult.Failed()
