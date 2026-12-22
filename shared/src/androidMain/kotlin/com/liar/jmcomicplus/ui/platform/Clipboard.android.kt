package com.liar.jmcomicplus.ui.platform

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberCopyPlainText(): (String) -> Boolean {
    val context = LocalContext.current
    return remember(context) {
        { text ->
            runCatching {
                val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return@runCatching false
                clipboard.setPrimaryClip(ClipData.newPlainText("", text))
                true
            }.getOrDefault(false)
        }
    }
}
