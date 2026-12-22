package com.liar.jmcomicplus.ui.wallpaper

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liar.jmcomicplus.data.model.AppWallpaper
import com.liar.jmcomicplus.data.model.WallpaperKind

internal actual val supportsAppWallpaper = false

@Composable
internal actual fun rememberWallpaperPicker(onSelected: (AppWallpaper) -> Unit, onError: (String) -> Unit): (WallpaperKind) -> Unit =
    { onError("当前平台不支持自定义应用壁纸") }

@Composable
internal actual fun PlatformWallpaper(wallpaper: AppWallpaper, animateVideo: Boolean, modifier: Modifier) = Unit

internal actual fun releaseWallpaperAccess(wallpaper: AppWallpaper) = Unit
