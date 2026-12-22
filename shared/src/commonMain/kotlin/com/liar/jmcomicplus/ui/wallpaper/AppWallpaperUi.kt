package com.liar.jmcomicplus.ui.wallpaper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.data.model.AppWallpaper
import com.liar.jmcomicplus.data.model.DEFAULT_WALLPAPER_SCRIM
import com.liar.jmcomicplus.data.model.MAX_WALLPAPER_SCRIM
import com.liar.jmcomicplus.data.model.MIN_WALLPAPER_SCRIM
import com.liar.jmcomicplus.data.model.WallpaperKind
import com.liar.jmcomicplus.data.model.wallpaperScrimPercent
import com.liar.jmcomicplus.di.AppContainer
import kotlin.math.roundToInt

internal val LocalAppWallpaper = staticCompositionLocalOf<AppWallpaper?> { null }
internal val LocalWallpaperScrim = staticCompositionLocalOf { DEFAULT_WALLPAPER_SCRIM }

@Composable
internal fun wallpaperPageColor(default: Color = MaterialTheme.colorScheme.surface): Color =
    if (LocalAppWallpaper.current == null) default else Color.Transparent

@Composable
internal fun wallpaperChromeColor(base: Color): Color =
    if (LocalAppWallpaper.current == null) base else base.copy(alpha = 0.84f)

/** One wallpaper layer behind the current app surface, not one clip/player per page. */
@Composable
internal fun AppWallpaperLayer(modifier: Modifier = Modifier, previewScrim: Int? = null) {
    val wallpaper = LocalAppWallpaper.current ?: return
    val scrim = wallpaperScrimPercent(previewScrim ?: LocalWallpaperScrim.current)
    Box(modifier) {
        key(wallpaper.uri, wallpaper.kind) {
            PlatformWallpaper(wallpaper, animateVideo = true, modifier = Modifier.matchParentSize())
        }
        Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surface.copy(alpha = scrim / 100f)))
    }
}

@Composable
internal fun WallpaperSettingsScreen(onPreviewScrimChanged: (Int?) -> Unit) {
    val repository = AppContainer.repository
    val settings by repository.settings.collectAsStateWithLifecycle()
    val wallpaper = settings.appWallpaper
    var error by remember { mutableStateOf<String?>(null) }
    var scrimDraft by remember(wallpaper?.uri, settings.wallpaperScrim) { mutableStateOf(wallpaperScrimPercent(settings.wallpaperScrim).toFloat()) }
    DisposableEffect(Unit) { onDispose { onPreviewScrimChanged(null) } }

    fun setWallpaper(next: AppWallpaper?) {
        val previous = repository.settings.value.appWallpaper
        runCatching { repository.updateSettings { it.copy(appWallpaper = next) } }
            .onSuccess {
                error = null
                onPreviewScrimChanged(null)
                if (previous != null && previous.uri != next?.uri) releaseWallpaperAccess(previous)
            }
            .onFailure {
                if (next != null && next.uri != previous?.uri) releaseWallpaperAccess(next)
                error = "无法保存壁纸设置，原设置未更换。"
            }
    }

    val pick = rememberWallpaperPicker(onSelected = { setWallpaper(it) }, onError = { error = it })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 180.dp), contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.84f)) {
                Text(if (wallpaper == null) "当前使用默认背景" else "当前页面就是预览", Modifier.padding(horizontal = 16.dp, vertical = 9.dp))
            }
        }
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("应用壁纸", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (wallpaper == null) "选择设备上的图片或视频，不会修改系统壁纸。"
                    else "${if (wallpaper.kind == WallpaperKind.Video) "视频" else "图片"} · ${wallpaper.label.ifBlank { "本地文件" }}",
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { error = null; pick(WallpaperKind.Image) }, modifier = Modifier.weight(1f)) { Text("选图片") }
                    OutlinedButton(onClick = { error = null; pick(WallpaperKind.Video) }, modifier = Modifier.weight(1f)) { Text("选视频") }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (wallpaper != null) {
                    Text("可读性遮罩 ${scrimDraft.roundToInt()}%", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = scrimDraft,
                        onValueChange = {
                            scrimDraft = it
                            onPreviewScrimChanged(it.roundToInt())
                        },
                        onValueChangeFinished = {
                            runCatching { repository.updateSettings { it.copy(wallpaperScrim = scrimDraft.roundToInt()) } }
                                .onFailure {
                                    scrimDraft = wallpaperScrimPercent(repository.settings.value.wallpaperScrim).toFloat()
                                    error = "无法保存遮罩设置。"
                                }
                                .onSuccess { error = null }
                            onPreviewScrimChanged(null)
                        },
                        valueRange = MIN_WALLPAPER_SCRIM.toFloat()..MAX_WALLPAPER_SCRIM.toFloat(),
                    )
                    Text("0% 不加遮罩；如果背景影响文字阅读，可以调高。", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { setWallpaper(null) }) { Text("恢复默认背景") }
                }
                Text("视频静音循环，离开前台会暂停。阅读正文、登录和官网网页不覆盖壁纸。", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
