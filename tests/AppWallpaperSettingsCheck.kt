package com.liar.jmcomicplus.data.model

import kotlinx.serialization.json.Json

fun main() {
    val previousSettings = Json.decodeFromString<AppSettings>("""{"activeSource":"wnacg"}""")
    check(previousSettings.activeSource == "wnacg")
    check(previousSettings.appWallpaper == null)
    check(previousSettings.wallpaperScrim == DEFAULT_WALLPAPER_SCRIM)

    for (kind in WallpaperKind.entries) {
        val wallpaper = AppWallpaper("content://test.local/document/wallpaper", kind, "样例")
        val configured = previousSettings.copy(appWallpaper = wallpaper, wallpaperScrim = 81)
        val restored = Json.decodeFromString<AppSettings>(Json.encodeToString(configured))
        check(restored == configured && restored.appWallpaper?.isLocalDocument() == true)
        val cleared = Json.decodeFromString<AppSettings>(Json.encodeToString(restored.copy(appWallpaper = null)))
        check(cleared.appWallpaper == null && cleared.activeSource == restored.activeSource)
        for (uri in listOf("https://example.test/wallpaper", "file:///test.png", "content://", "")) {
            check(!wallpaper.copy(uri = uri).isLocalDocument())
        }
    }

    check(wallpaperScrimPercent(-100) == MIN_WALLPAPER_SCRIM)
    check(wallpaperScrimPercent(101) == MAX_WALLPAPER_SCRIM)
    for (percent in listOf(0, 1, 25, 61, 62, 92, 100)) {
        check(wallpaperScrimPercent(percent) == percent)
        val persisted = Json.decodeFromString<AppSettings>(Json.encodeToString(previousSettings.copy(wallpaperScrim = percent)))
        check(persisted.wallpaperScrim == percent)
    }
    check(wallpaperScrimPercent(DEFAULT_WALLPAPER_SCRIM) == DEFAULT_WALLPAPER_SCRIM)
    println("Wallpaper defaults, legacy settings, persisted image/video, clearing, local URIs, and scrim limits passed")
}
