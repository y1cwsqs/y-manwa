package com.liar.jmcomicplus.ui.platform

import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.liar.jmcomicplus.data.network.AndroidAppContext

actual fun setKeepScreenOn(enabled: Boolean) {
    val window = AndroidAppContext.activity?.window ?: return
    if (enabled) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

actual fun setReaderFullscreen(enabled: Boolean) {
    val activity = AndroidAppContext.activity ?: return
    val window = activity.window
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (enabled) {
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
    }
}
