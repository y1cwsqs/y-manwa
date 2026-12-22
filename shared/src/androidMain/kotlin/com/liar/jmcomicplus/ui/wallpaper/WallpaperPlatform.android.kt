package com.liar.jmcomicplus.ui.wallpaper

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.LruCache
import android.view.Surface
import android.view.TextureView
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liar.jmcomicplus.data.model.AppWallpaper
import com.liar.jmcomicplus.data.model.WallpaperKind
import com.liar.jmcomicplus.data.network.AndroidAppContext
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_IMAGE_BYTES = 32L * 1024 * 1024
private const val MAX_VIDEO_BYTES = 256L * 1024 * 1024
private const val MAX_VIDEO_MS = 10L * 60 * 1000
private const val IMAGE_EDGE = 2048
private const val POSTER_EDGE = 640
private const val OWNED_GRANTS = "wallpaper_read_grants"
private const val READ = Intent.FLAG_GRANT_READ_URI_PERMISSION

private val posters = object : LruCache<Uri, Bitmap>(4 * 1024 * 1024) {
    override fun sizeOf(key: Uri, value: Bitmap): Int = value.allocationByteCount
}

internal actual val supportsAppWallpaper: Boolean = true

@Composable
internal actual fun rememberWallpaperPicker(
    onSelected: (AppWallpaper) -> Unit,
    onError: (String) -> Unit,
): (WallpaperKind) -> Unit {
    val context = LocalContext.current.applicationContext
    val activity = AndroidAppContext.activity as? ComponentActivity
    val selected by rememberUpdatedState(onSelected)
    val error by rememberUpdatedState(onError)
    val scope = rememberCoroutineScope()
    val registryKey = rememberSaveable { "wallpaper-${UUID.randomUUID()}" }
    var pendingKind by rememberSaveable { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var launcher by remember { mutableStateOf<ActivityResultLauncher<Intent>?>(null) }

    // The shared Android target already uses ActivityResultRegistry and doesn't need activity-compose.
    DisposableEffect(activity, registryKey) {
        val registered = activity?.activityResultRegistry?.register(
            registryKey,
            ActivityResultContracts.StartActivityForResult(),
        ) result@{ result ->
            val kind = WallpaperKind.entries.firstOrNull { it.name == pendingKind }
            pendingKind = null
            if (result.resultCode != Activity.RESULT_OK || kind == null) return@result
            val uri = result.data?.data?.takeIf { it.isWallpaperContentUri() }
            if (uri == null) {
                error("请选择设备上可读取的本地文件。")
                return@result
            }

            importing = true
            scope.launch {
                try {
                    val imported = withContext(Dispatchers.IO) {
                        readMediaOrNull { verifyWallpaper(context, uri, kind) }
                    }
                    if (imported == null) {
                        error(
                            if (kind == WallpaperKind.Image) "无法读取图片：文件可能已损坏、过大或格式不受支持。"
                            else "无法读取视频：文件可能已损坏、过大、超过 10 分钟或设备不支持该格式。",
                        )
                        return@launch
                    }
                    // Validate before persisting a grant; never replace the setting on failed/cancelled imports.
                    if (!persistWallpaperReadAccess(context, uri)) {
                        error("无法保留壁纸的读取权限，请尝试从其他本地目录选择。")
                        return@launch
                    }
                    imported.poster?.let { posters.put(uri, it) }
                    selected(imported.wallpaper)
                } finally {
                    importing = false
                }
            }
        }
        launcher = registered
        onDispose {
            registered?.unregister()
            launcher = null
        }
    }

    return open@{ kind ->
        if (pendingKind != null || importing) return@open
        val picker = launcher
        if (picker == null) {
            error("本地文件选择器不可用。")
            return@open
        }
        pendingKind = kind.name
        try {
            picker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = if (kind == WallpaperKind.Image) "image/*" else "video/*"
                putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                addFlags(READ or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            })
        } catch (_: Exception) {
            pendingKind = null
            error("无法打开本地文件选择器。")
        }
    }
}

private fun Uri.isWallpaperContentUri(): Boolean =
    scheme == ContentResolver.SCHEME_CONTENT && !authority.isNullOrBlank()

private fun persistWallpaperReadAccess(context: Context, uri: Uri): Boolean = try {
    val resolver = context.contentResolver
    if (resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }) {
        true // A pre-existing grant could belong to another part of the app. Do not claim it.
    } else {
        val owned = context.getSharedPreferences(OWNED_GRANTS, Context.MODE_PRIVATE)
        resolver.takePersistableUriPermission(uri, READ)
        var recorded = false
        try {
            recorded = owned.edit().putBoolean(uri.toString(), true).commit()
            recorded
        } finally {
            if (!recorded) {
                runCatching { resolver.releasePersistableUriPermission(uri, READ) }
                owned.edit().remove(uri.toString()).apply()
            }
        }
    }
} catch (_: Exception) {
    false
}

internal actual fun releaseWallpaperAccess(wallpaper: AppWallpaper) {
    // The caller must not release the old selection if its URI is still the active URI.
    val uri = Uri.parse(wallpaper.uri).takeIf { it.isWallpaperContentUri() } ?: return
    val context = AndroidAppContext.context
    val owned = context.getSharedPreferences(OWNED_GRANTS, Context.MODE_PRIVATE)
    posters.remove(uri)
    if (!owned.getBoolean(uri.toString(), false)) return
    try {
        context.contentResolver.releasePersistableUriPermission(uri, READ)
    } catch (_: SecurityException) {
        // The provider/user may have already revoked the grant.
    } catch (_: IllegalArgumentException) {
        // The document/provider may no longer exist.
    }
    owned.edit().remove(uri.toString()).apply()
}

private class VerifiedWallpaper(val wallpaper: AppWallpaper, val poster: Bitmap?)

private fun verifyWallpaper(context: Context, uri: Uri, kind: WallpaperKind): VerifiedWallpaper {
    val resolver = context.contentResolver
    val mimePrefix = if (kind == WallpaperKind.Image) "image/" else "video/"
    val mime = resolver.getType(uri)
    require(mime.isNullOrBlank() || mime == "application/octet-stream" || mime.startsWith(mimePrefix))
    val poster = when (kind) {
        WallpaperKind.Image -> {
            decodeImage(context, uri, POSTER_EDGE).recycle()
            null
        }
        WallpaperKind.Video -> decodePoster(context, uri)
    }
    val fallback = if (kind == WallpaperKind.Image) "本地图片" else "本地视频"
    val label = readMediaOrNull {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.trim()?.take(120) else null
        }
    }?.takeIf { it.isNotBlank() } ?: fallback
    return VerifiedWallpaper(AppWallpaper(uri.toString(), kind, label), poster)
}

private fun ContentResolver.openWallpaperAsset(uri: Uri, maxBytes: Long): AssetFileDescriptor {
    require(uri.isWallpaperContentUri())
    val asset = openAssetFileDescriptor(uri, "r") ?: throw IOException("Media not readable")
    try {
        // Require a bounded local document. An unbounded provider stream isn't a wallpaper source.
        require(asset.length in 1L..maxBytes)
        return asset
    } catch (exception: Exception) {
        asset.close()
        throw exception
    }
}

private fun decodeImage(context: Context, uri: Uri, edge: Int): Bitmap {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= 28) {
        resolver.openWallpaperAsset(uri, MAX_IMAGE_BYTES).use { /* Check encoded file size. */ }
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val (width, height) = info.size.width to info.size.height
            checkImageDimensions(width, height)
            val (targetWidth, targetHeight) = boundedDimensions(width, height, edge)
            decoder.setTargetSize(targetWidth, targetHeight)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setOnPartialImageListener { false }
        }
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openWallpaperAsset(uri, MAX_IMAGE_BYTES).use { asset ->
        asset.createInputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
    }
    checkImageDimensions(bounds.outWidth, bounds.outHeight)
    val options = BitmapFactory.Options().apply {
        inSampleSize = 1
        while ((max(bounds.outWidth, bounds.outHeight) + inSampleSize - 1) / inSampleSize > edge) {
            inSampleSize *= 2
        }
    }
    return resolver.openWallpaperAsset(uri, MAX_IMAGE_BYTES).use { asset ->
        asset.createInputStream().use { BitmapFactory.decodeStream(it, null, options) }
    } ?: throw IOException("Image decode failed")
}

private fun checkImageDimensions(width: Int, height: Int) {
    require(width in 1..32_768 && height in 1..32_768 && width.toLong() * height <= 100_000_000L)
}

private fun boundedDimensions(width: Int, height: Int, edge: Int): Pair<Int, Int> {
    val factor = (edge.toFloat() / max(width, height)).coerceAtMost(1f)
    return (width * factor).roundToInt().coerceAtLeast(1) to
        (height * factor).roundToInt().coerceAtLeast(1)
}

private fun decodePoster(context: Context, uri: Uri): Bitmap =
    context.contentResolver.openWallpaperAsset(uri, MAX_VIDEO_BYTES).use { asset ->
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(asset.fileDescriptor, asset.startOffset, asset.length)
            fun metadata(key: Int): Int = retriever.extractMetadata(key)?.toIntOrNull() ?: 0
            val width = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val height = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            val duration = metadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            require(width in 1..4096 && height in 1..4096 && duration.toLong() in 1L..MAX_VIDEO_MS)
            val maxPixels = if (Build.VERSION.SDK_INT >= 27) 4096L * 2160 else 1920L * 1080
            require(width.toLong() * height <= maxPixels)
            val frame = if (Build.VERSION.SDK_INT >= 27) {
                val rotation = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                val (w, h) = if (rotation == 90 || rotation == 270) height to width else width to height
                val (targetWidth, targetHeight) = boundedDimensions(w, h, POSTER_EDGE)
                retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetWidth, targetHeight)
            } else {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { bitmap ->
                    val (w, h) = boundedDimensions(bitmap.width, bitmap.height, POSTER_EDGE)
                    Bitmap.createScaledBitmap(bitmap, w, h, true).also { if (it !== bitmap) bitmap.recycle() }
                }
            }
            frame ?: throw IOException("Video frame decode failed")
        } finally {
            runCatching { retriever.release() }
        }
    }

private inline fun <T> readMediaOrNull(block: () -> T): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
} catch (_: OutOfMemoryError) {
    null
}

@Composable
internal actual fun PlatformWallpaper(wallpaper: AppWallpaper, animateVideo: Boolean, modifier: Modifier) {
    val context = LocalContext.current.applicationContext
    val uri = remember(wallpaper.uri) { Uri.parse(wallpaper.uri) }
    if (!uri.isWallpaperContentUri()) return
    key(uri, wallpaper.kind) {
        val isVideo = wallpaper.kind == WallpaperKind.Video
        var videoReady by remember(animateVideo) { mutableStateOf(false) }
        val still by produceState(initialValue = if (isVideo) posters.get(uri) else null) {
            if (value == null) {
                value = withContext(Dispatchers.IO) {
                    readMediaOrNull {
                        if (isVideo) decodePoster(context, uri).also { posters.put(uri, it) }
                        else decodeImage(context, uri, IMAGE_EDGE)
                    }
                }
            }
        }
        Box(modifier.clipToBounds()) {
            if (isVideo && animateVideo) {
                VideoWallpaper(context, uri, Modifier.matchParentSize()) { videoReady = it }
            }
            if (!videoReady) {
                still?.let { bitmap ->
                    Image(
                        bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoWallpaper(context: Context, uri: Uri, modifier: Modifier, onReady: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val onReadyState by rememberUpdatedState(onReady)
    val playback = remember(context, uri, scope) {
        WallpaperPlayback(context.contentResolver, uri, scope) { onReadyState(it) }
    }
    DisposableEffect(playback, lifecycle) {
        val observer = LifecycleEventObserver { _, event -> playback.updateLifecycle(event.targetState) }
        lifecycle.addObserver(observer)
        playback.updateLifecycle(lifecycle.currentState)
        onDispose {
            lifecycle.removeObserver(observer)
            playback.updateLifecycle(Lifecycle.State.DESTROYED)
        }
    }
    AndroidView(
        factory = { viewContext -> TextureView(viewContext).also(playback::attach) },
        modifier = modifier,
        onRelease = playback::detach,
        update = {},
    )
}

// TextureView composes as an ordinary view; unlike SurfaceView it never floats above the UI.
private class WallpaperPlayback(
    private val resolver: ContentResolver,
    private val uri: Uri,
    private val scope: CoroutineScope,
    private val onReady: (Boolean) -> Unit,
) : TextureView.SurfaceTextureListener {
    private var view: TextureView? = null
    private var surface: Surface? = null
    private var player: MediaPlayer? = null
    private var opening: Job? = null
    private var resumed = false
    private var prepared = false
    private var playing = false
    private var failed = false
    private var videoWidth = 0
    private var videoHeight = 0

    fun attach(textureView: TextureView) {
        view?.let(::detach)
        view = textureView
        textureView.isOpaque = false
        textureView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        textureView.surfaceTextureListener = this
        if (textureView.isAvailable) {
            textureView.surfaceTexture?.let { onSurfaceTextureAvailable(it, textureView.width, textureView.height) }
        }
    }

    fun detach(textureView: TextureView) {
        if (textureView !== view) return
        textureView.surfaceTextureListener = null
        releaseSurface()
        view = null
    }

    fun updateLifecycle(state: Lifecycle.State) {
        val wasResumed = resumed
        resumed = state.isAtLeast(Lifecycle.State.RESUMED)
        if (resumed && !wasResumed) failed = false
        // Cancel opening when a pause happens before a player exists, so resume can retry immediately.
        if (!state.isAtLeast(Lifecycle.State.STARTED) || (!resumed && player == null)) releasePlayer()
        else updatePlayback()
    }

    private fun updatePlayback() {
        val output = surface ?: return
        val currentPlayer = player
        if (currentPlayer == null) {
            if (!resumed || failed || opening?.isActive == true) return
            opening = scope.launch {
                try {
                    // Keep the descriptor scoped on IO even if Compose cancels during the open.
                    withContext(Dispatchers.IO) {
                        resolver.openWallpaperAsset(uri, MAX_VIDEO_BYTES).use { asset ->
                            withContext(Dispatchers.Main) {
                                if (resumed && surface === output) startPlayer(output, asset)
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (surface === output) failPlayback()
                }
            }
        } else if (prepared && playing != resumed) {
            try {
                if (resumed) currentPlayer.start() else currentPlayer.pause()
                playing = resumed
            } catch (_: Exception) {
                failPlayback()
            }
        }
    }

    private fun startPlayer(output: Surface, asset: AssetFileDescriptor) {
        val media = MediaPlayer().also { player = it }
        media.setOnPreparedListener {
            if (it !== player) return@setOnPreparedListener
            try {
                it.isLooping = true
                it.setVolume(0f, 0f)
                prepared = true
                updatePlayback()
            } catch (_: Exception) {
                failPlayback()
            }
        }
        media.setOnVideoSizeChangedListener { instance, width, height ->
            if (instance === player) {
                videoWidth = width
                videoHeight = height
                updateCrop()
            }
        }
        media.setOnInfoListener { instance, info, _ ->
            if (instance === player && info == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) onReady(true)
            false
        }
        media.setOnErrorListener { instance, _, _ ->
            if (instance === player) failPlayback()
            true
        }
        media.setDataSource(asset.fileDescriptor, asset.startOffset, asset.length)
        media.setSurface(output)
        media.prepareAsync()
    }

    private fun updateCrop() {
        val target = view ?: return
        val width = target.width.toFloat()
        val height = target.height.toFloat()
        if (width <= 0 || height <= 0 || videoWidth <= 0 || videoHeight <= 0) return
        val scale = max(width / videoWidth, height / videoHeight)
        target.setTransform(Matrix().apply {
            setScale(videoWidth * scale / width, videoHeight * scale / height, width / 2, height / 2)
        })
    }

    private fun failPlayback() {
        failed = true
        releasePlayer()
    }

    private fun releasePlayer() {
        opening?.cancel()
        opening = null
        val old = player
        player = null
        prepared = false
        playing = false
        videoWidth = 0
        videoHeight = 0
        onReady(false)
        runCatching { old?.release() }
    }

    private fun releaseSurface() {
        releasePlayer()
        surface?.release()
        surface = null
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        releaseSurface()
        failed = false
        surface = readMediaOrNull { Surface(texture) }
        updatePlayback()
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = updateCrop()
    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        releaseSurface()
        return true
    }
}
