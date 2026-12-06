package com.liar.jmcomicplus.ui.bookshelf

import com.liar.jmcomicplus.data.network.AndroidAppContext
import java.io.File

actual fun shelfCoverCacheDir(): String? {
    val context = runCatching { AndroidAppContext.context }.getOrNull() ?: return null
    return File(context.cacheDir, "shelf_covers").absolutePath
}
