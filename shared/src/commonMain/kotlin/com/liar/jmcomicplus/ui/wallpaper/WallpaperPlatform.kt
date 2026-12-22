package com.liar.jmcomicplus.ui.wallpaper

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liar.jmcomicplus.data.model.AppWallpaper
import com.liar.jmcomicplus.data.model.WallpaperKind

internal expect val supportsAppWallpaper: Boolean

@Composable
internal expect fun rememberWallpaperPicker(
    onSelected: (AppWallpaper) -> Unit,
    onError: (String) -> Unit,
): (WallpaperKind) -> Unit

@Composable
internal expect fun PlatformWallpaper(wallpaper: AppWallpaper, animateVideo: Boolean, modifier: Modifier)

internal expect fun releaseWallpaperAccess(wallpaper: AppWallpaper)
