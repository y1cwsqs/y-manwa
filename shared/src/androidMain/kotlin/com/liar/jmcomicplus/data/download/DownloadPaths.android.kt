package com.liar.jmcomicplus.data.download

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.liar.jmcomicplus.data.network.AndroidAppContext
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

actual fun platformDefaultDownloadDir(): String =
    AndroidAppContext.context.getExternalFilesDir(null)?.absolutePath
        ?: AndroidAppContext.context.filesDir.absolutePath

actual suspend fun pickDownloadDirectory(currentPath: String): String? {
    val activity = AndroidAppContext.activity as? ComponentActivity ?: return null
    return suspendCancellableCoroutine { continuation ->
        val launcher = activity.activityResultRegistry.register(
            "download-dir-picker-${System.nanoTime()}",
            ActivityResultContracts.OpenDocumentTree(),
        ) { uri: Uri? ->
            if (continuation.isActive) {
                continuation.resume(uri?.toRawPathOrNull())
            }
        }
        continuation.invokeOnCancellation {
            runCatching { launcher.unregister() }
        }
        launcher.launch(null)
    }
}

private fun Uri.toRawPathOrNull(): String? {
    return try {
        val documentId = DocumentsContract.getTreeDocumentId(this)
        if (!documentId.startsWith("primary:")) return null
        val relative = documentId.removePrefix("primary:")
        val base = android.os.Environment.getExternalStorageDirectory().absolutePath
        val raw = if (relative.isBlank()) base else "$base/$relative"
        File(raw).mkdirs()
        raw
    } catch (e: Exception) {
        null
    }
}
