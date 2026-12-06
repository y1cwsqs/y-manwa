package com.liar.jmcomicplus.ui.bookshelf

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.liar.jmcomicplus.data.network.AndroidAppContext

actual fun performShelfTick() {
    val context = runCatching { AndroidAppContext.context }.getOrNull() ?: return
    val vibrator = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull() ?: return
    if (!vibrator.hasVibrator()) return
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // TOUCH usage is muted by the system "touch feedback" switch on many ROMs,
            // so use notification usage to make the shelf detent actually felt.
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            vibrator.vibrate(VibrationEffect.createOneShot(18L, 200), attributes)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(18L)
        }
    }
}
