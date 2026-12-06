package com.liar.jmcomicplus.data.update

import android.content.Intent
import androidx.core.content.FileProvider
import com.liar.jmcomicplus.data.network.AndroidAppContext
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.onDownload
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.copyTo
import java.io.File
import java.nio.channels.Channels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual fun supportsApkInstall(): Boolean = true

actual suspend fun performApkUpdate(
    downloadUrl: String,
    onProgress: (Float?) -> Unit,
): ApkUpdateResult {
    val apkDir = File(AndroidAppContext.context.filesDir, APK_DIR)
    if ((!apkDir.exists() && !apkDir.mkdirs())) {
        return ApkUpdateResult.Failed()
    }
    val apkFile = File(apkDir, UpdateConstants.APK_FILE_NAME)

    val downloadError = downloadApk(downloadUrl, apkFile, onProgress)
    if (downloadError != null) {
        apkFile.delete()
        return ApkUpdateResult.Failed(httpStatus = downloadError)
    }

    return withContext(Dispatchers.Main) { requestInstall(apkFile) }
}

private suspend fun downloadApk(
    url: String,
    target: File,
    onProgress: (Float?) -> Unit,
): Int? {
    var result: Int? = null
    try {
        HttpClient(OkHttp).use { client ->
            val response = client.prepareGet(url) {

                onDownload { bytesSentTotal, contentLength ->
                    if (contentLength != null && contentLength > 0) {
                        onProgress((bytesSentTotal.toFloat() / contentLength).coerceIn(0f, 1f))
                    } else {
                        onProgress(null)
                    }
                }
            }.execute()
            if (!response.status.isSuccess()) {
                result = response.status.value
                return@use
            }

            val channel = response.bodyAsChannel()

            Channels.newChannel(target.outputStream()).use { writable ->
                channel.copyTo(writable)
            }
            if (target.length() <= 0L) {
                result = -1
            }
        }
    } catch (error: Exception) {
        result = -1
    }
    return result
}

private fun requestInstall(apkFile: File): ApkUpdateResult {
    val context = AndroidAppContext.context
    val apkUri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        apkFile,
    )
    val installIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(apkUri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    val activity = AndroidAppContext.activity
    if (activity == null) {
        installIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        val target = activity ?: AndroidAppContext.context
        target.startActivity(installIntent)
        ApkUpdateResult.Installed
    } catch (error: Exception) {
        ApkUpdateResult.Failed()
    }
}

private const val APK_DIR = "apk"
