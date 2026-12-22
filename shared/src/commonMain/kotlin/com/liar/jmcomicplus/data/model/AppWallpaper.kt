package com.liar.jmcomicplus.data.model

import kotlinx.serialization.Serializable

@Serializable
internal enum class WallpaperKind { Image, Video }

@Serializable
@ConsistentCopyVisibility
data class AppWallpaper internal constructor(val uri: String, internal val kind: WallpaperKind, val label: String) {
    internal fun isLocalDocument(): Boolean = uri.startsWith("content://") && uri.length > "content://".length
}

internal const val MIN_WALLPAPER_SCRIM = 0
internal const val MAX_WALLPAPER_SCRIM = 100
internal const val DEFAULT_WALLPAPER_SCRIM = 74
internal fun wallpaperScrimPercent(value: Int): Int = value.coerceIn(MIN_WALLPAPER_SCRIM, MAX_WALLPAPER_SCRIM)
