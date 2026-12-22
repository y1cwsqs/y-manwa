package com.liar.jmcomicplus.ui.bookshelf

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.network.baozi.BaoziApi
import com.liar.jmcomicplus.data.network.hipmh.HipmhApi
import com.liar.jmcomicplus.data.network.httpClient
import com.liar.jmcomicplus.data.network.manga18fx.Manga18fxApi
import com.liar.jmcomicplus.data.network.mangaball.MangaBallApi
import com.liar.jmcomicplus.data.network.nhentai.NhentaiApi
import com.liar.jmcomicplus.data.network.nicecat.NiceCatApi
import com.liar.jmcomicplus.data.network.noymanga.NoyMangaApi
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.bookshelf_has_update
import com.liar.jmcomicplus.generated.resources.comic_unknown_author
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import okio.use
import org.jetbrains.compose.resources.stringResource

private const val DEPTH_X = 0.66f
private const val DEPTH_Y = -0.30f
private const val RADIUS = 1.48f
private const val ROW_STEP = 2.5f
private const val WAVE_QUAD = 0.45f
private const val MAX_VIEWPORT_DP = 520f

/** Remembers the shelf lane per group (process + saveable). */
object BookshelfMemory {
    val positions = mutableMapOf<String, Int>()
    var lastPage: Int = 0
}

private val EnterCurve = CubicBezierEasing(0.20f, 1.06f, 0.35f, 1f)

/** 1:1 port of Wenku8 ArchiveShelfGeometry; all units end up as pixels. */
private class ShelfMetrics(val density: Float, val widthPx: Float) {
    private val logicalWidth = min(widthPx / density, MAX_VIEWPORT_DP)
    val spine = (logicalWidth * 0.043f).coerceIn(14f, 18f) * density
    val pitch = spine + 11f * density
    val cover = (logicalWidth * 0.32f).coerceIn(100f, 128f) * density
    val bodyHeight = ((cover / density - 20f) * 166f / 118f + 54f) * density
    val baseY = cover * 0.30f + bodyHeight * 0.60f + 12f * density
    val footprint = spine + cover * DEPTH_X
    val pull = cover * 0.84f
    val rowHeight = baseY + bodyHeight + 60f * density
    val start = widthPx / 2f - footprint / 2f + pull * DEPTH_X

    fun railY(lane: Float): Float {
        val d = lane.coerceIn(-7f, 7f)
        return d * ROW_STEP * density + d * d * WAVE_QUAD * density
    }

    fun weight(relative: Float): Float {
        val distance = abs(relative)
        if (distance >= RADIUS) return 0f
        val value = cos(distance / RADIUS * Math.PI.toFloat() / 2f)
        return value * value
    }

    fun origin(weight: Float): Offset {
        val pullNow = pull * weight * (1.24f - 0.24f * weight)
        val lift = weight * weight * (3f - 2f * weight)
        return Offset(
            -pullNow * DEPTH_X,
            baseY - pullNow * DEPTH_Y - bodyHeight * 0.60f * lift,
        )
    }
}

private class ShelfColors(
    val dark: Boolean,
    val paper: Color,
    val card: Color,
    val capTop: Color,
    val capBottom: Color,
    val capStroke: Color,
    val floorInk: Color,
    val border: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
) {
    companion object {
        fun of(dark: Boolean, scheme: androidx.compose.material3.ColorScheme) = ShelfColors(
            dark = dark,
            paper = if (dark) Color(0xFF2D2D2D) else Color(0xFFF2F0E9),
            card = if (dark) Color(0xFF242424) else Color(0xFFFEFDF8),
            capTop = if (dark) Color(0xFF3A3A3A) else Color(0xFFE3DFD3),
            capBottom = if (dark) Color(0xFF2D2D2D) else Color(0xFFFEFDF8),
            capStroke = (if (dark) Color(0xFFF6F6F6) else Color(0xFF9A927F)).copy(alpha = 0.24f),
            floorInk = (if (dark) Color(0xFFFEFDF8) else Color(0xFF8A806B)).copy(alpha = 0.10f),
            border = scheme.outlineVariant.copy(alpha = 0.55f),
            ink = scheme.onSurface,
            muted = scheme.onSurfaceVariant,
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
        )
    }
}

/**
 * Archive-file shelf: spines are pitched side by side, scroll position drives the
 * wave and pull-out amount; fling/snap physics match ArchiveScrollSimulation. */
@Composable
fun ArchiveShelf(
    comics: List<JmComic>,
    editMode: Boolean,
    selectedIds: Set<Int>,
    hasUpdateIds: Set<Int>,
    onComicClick: (JmComic, androidx.compose.ui.geometry.Rect?) -> Unit,
    onLongPress: (JmComic) -> Unit,
    copyTitleLabel: String,
    onCopyTitle: (String) -> Unit,
    modifier: Modifier = Modifier,
    stateKey: String = "default",
) {
    if (comics.isEmpty()) return

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer(cacheSize = 512)

    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val colors = remember(dark, scheme) { ShelfColors.of(dark, scheme) }

    val count = comics.size
    // 有限书架：不环绕，只渲染真实存在的书，一本一本放。
    fun laneIndex(lane: Int): Int = lane.coerceIn(0, count - 1)
    fun clampFocus(value: Float): Float = value.coerceIn(0f, (count - 1).toFloat())

    var focus by rememberSaveable(stateKey, comics) {
        val savedId = BookshelfMemory.positions[stateKey] ?: 0
        val savedIndex = comics.indexOfFirst { it.id == savedId }.takeIf { it >= 0 } ?: 0
        mutableFloatStateOf(savedIndex.toFloat())
    }
    var hapticGesture by remember { mutableStateOf(false) }
    var lastDetent by remember { mutableStateOf<Int?>(null) }
    var animationJob by remember { mutableStateOf<Job?>(null) }

    val covers = ShelfCoverCache.images

    val activeState = remember(comics) {
        derivedStateOf { laneIndex(focus.roundToInt()) }
    }
    val active by activeState
    LaunchedEffect(active, stateKey) {
        BookshelfMemory.positions[stateKey] = comics[active].id
    }
    val updateLabel = stringResource(Res.string.bookshelf_has_update)

    LaunchedEffect(active, comics) {
        val lanes = ((active - 4)..(active + 4)).filter { it in 0 until count }
        coroutineScope {
            lanes.forEach { offset ->
                launch(Dispatchers.IO) {
                    val comic = comics[offset]
                    if (comic.coverUrl.isBlank()) return@launch
                    if (covers.containsKey(comic.id) || comic.id in ShelfCoverCache.failed) return@launch
                    val bitmap = runCatching {
                        ShelfCoverCache.load(comic.id, comic.coverUrl)
                    }.getOrNull()
                    if (bitmap == null) {
                        ShelfCoverCache.failed.add(comic.id)
                    } else {
                        withContext(Dispatchers.Main) {
                            ShelfCoverCache.remember(comic.id, bitmap)
                        }
                    }
                }
            }
        }
    }

    // Cache every cover of the list to disk in the background (prefetch).
    LaunchedEffect(comics) {
        comics.chunked(3).forEach { chunk ->
            coroutineScope {
                chunk.forEach { comic ->
                    launch(Dispatchers.IO) {
                        if (comic.coverUrl.isBlank()) return@launch
                        if (covers.containsKey(comic.id) || comic.id in ShelfCoverCache.failed) return@launch
                        val bitmap = runCatching {
                            ShelfCoverCache.load(comic.id, comic.coverUrl)
                        }.getOrNull()
                        if (bitmap == null) {
                            ShelfCoverCache.failed.add(comic.id)
                        } else {
                            withContext(Dispatchers.Main) {
                                ShelfCoverCache.remember(comic.id, bitmap)
                            }
                        }
                    }
                }
            }
        }
    }

    fun detentTick() {
        if (!hapticGesture || comics.size < 2) return
        val lane = focus.roundToInt()
        val previous = lastDetent ?: lane
        val crossed = when {
            focus > previous -> floor(focus + 0.12f).toInt()
            focus < previous -> ceil(focus - 0.12f).toInt()
            else -> previous
        }
        if (crossed != previous) {
            lastDetent = crossed
            performShelfTick()
        }
    }

    fun animateToLane(targetLane: Float) {
        animationJob?.cancel()
        if (count < 2) return
        hapticGesture = true
        animationJob = scope.launch {
            val from = focus
            val target = clampFocus(targetLane)
            val delta = target - from
            if (abs(delta) < 0.0005f) {
                hapticGesture = false
                return@launch
            }
            val start = withFrameNanos { it }
            while (isActive) {
                val done = withFrameNanos { now ->
                    val t = ((now - start) / 1_000_000f / 420f).coerceIn(0f, 1f)
                    focus = from + delta * EnterCurve.transform(t)
                    detentTick()
                    t >= 1f
                }
                if (done) break
            }
            focus = target
            hapticGesture = false
        }
    }

    fun startBallistic(velocityPx: Float, metrics: ShelfMetrics) {
        animationJob?.cancel()
        if (count < 2) return
        val pitch = metrics.pitch
        val p0 = focus * pitch
        val speed = abs(velocityPx)
        val directional = speed >= 50f
        val release = if (directional) velocityPx else 0f
        val boundPx = (count - 1) * pitch
        var target = ((p0 + release / 4.4f) / pitch).roundToInt() * pitch
        target = target.coerceIn(0f, boundPx)
        if (directional && (target - p0) * sign(release) < speed / 12f) {
            val runway = p0 + release / 12f
            target = (if (release > 0f) ceil(runway / pitch) else floor(runway / pitch)) * pitch
        }
        val handoffSpeed = pitch * 4f
        val coast = if (speed > handoffSpeed && directional) ln(speed / handoffSpeed) / 4.4f else 0f
        val handoffPosition = p0 + release / 4.4f * (1f - exp(-4.4f * coast))
        val handoffVelocity = release * exp(-4.4f * coast)
        val landing = if (directional && handoffVelocity != 0f) {
            3f * (target - handoffPosition) / handoffVelocity
        } else {
            0f
        }

        hapticGesture = true
        animationJob = scope.launch {
            val start = withFrameNanos { it }
            while (isActive) {
                val done = withFrameNanos { now ->
                    val t = (now - start) / 1_000_000f
                    val x: Float
                    if (!directional || landing <= 0f) {
                        val a = p0 - target
                        val b = 12f * a
                        x = target + (a + b * t) * exp(-12f * t)
                    } else if (t < coast) {
                        x = p0 + release / 4.4f * (1f - exp(-4.4f * t))
                    } else {
                        val remaining = (1f - (t - coast) / landing).coerceIn(0f, 1f)
                        x = target - (target - handoffPosition) * remaining * remaining * remaining
                    }
                    focus = x / pitch
                    detentTick()
                    if (!directional || landing <= 0f) {
                        val a = p0 - target
                        val b = 12f * a
                        val v = (b - 12f * (a + b * t)) * exp(-12f * t)
                        abs(x - target) < 0.01f && abs(v) < 0.1f
                    } else {
                        t >= coast + landing
                    }
                }
                if (done) break
            }
            focus = clampFocus(target / pitch)
            hapticGesture = false
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { minOf(maxWidth, MAX_VIEWPORT_DP.dp).toPx() }
        val metrics = remember(widthPx, density) { ShelfMetrics(density.density, widthPx) }
        val shelfWidth: Dp = with(density) { widthPx.toDp() }
        val rowHeight: Dp = with(density) { metrics.rowHeight.toDp() }

        fun hitTest(position: Offset): Int? {
            val center = focus.roundToInt()
            // Prefer the lane nearest to center so the enlarged current book wins hit testing.
            val lanes = ((center - 9)..(center + 9))
                .filter { it in 0 until count }
                .sortedBy { abs(it - focus) }
            for (lane in lanes) {
                val relative = lane - focus
                if (abs(relative) > 9f) continue
                val weight = metrics.weight(relative)
                val origin = metrics.origin(weight)
                val x = metrics.start + relative * metrics.pitch
                val y = metrics.railY(relative)
                val scale = 1f + 0.12f * weight
                val pivotX = x + metrics.footprint / 2f
                val pivotY = y + metrics.baseY + metrics.bodyHeight
                val localX = pivotX + (position.x - pivotX) / scale
                val localY = pivotY + (position.y - pivotY) / scale

                // spine face inverse
                val lx = localX - (x + origin.x)
                val lySpine = localY - (y + origin.y) - 0.10f * lx
                if (lx in 0f..metrics.spine && lySpine in 0f..metrics.bodyHeight) return lane

                // cover face inverse
                val coverX = localX - (x + origin.x + metrics.spine)
                val coverY = localY - (y + origin.y + metrics.spine * 0.10f)
                val coverLocalX = coverX / DEPTH_X
                val coverLocalY = coverY + 0.30f * coverLocalX
                if (coverLocalX in 0f..metrics.cover && coverLocalY in 0f..metrics.bodyHeight) {
                    return lane
                }
            }
            return null
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .width(shelfWidth)
                        .height(rowHeight)
                        .pointerInput(comics, metrics) {
                            detectTapGestures(
                                onTap = { position ->
                                    val lane = hitTest(position) ?: return@detectTapGestures
                                    onComicClick(comics[laneIndex(lane)], null)
                                },
                                onLongPress = { position ->
                                    hitTest(position)?.let { onLongPress(comics[laneIndex(it)]) }
                                },
                            )
                        }
                        .pointerInput(comics, metrics) {
                            val tracker = VelocityTracker()
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    animationJob?.cancel()
                                    tracker.resetTracking()
                                    lastDetent = focus.roundToInt()
                                    hapticGesture = true
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    focus = clampFocus(focus - dragAmount / metrics.pitch)
                                    detentTick()
                                },
                                onDragEnd = {
                                    val velocity = tracker.calculateVelocity().x
                                    startBallistic(-velocity, metrics)
                                },
                                onDragCancel = {
                                    startBallistic(0f, metrics)
                                },
                            )
                        },
                ) {
                    drawShelf(
                        comics = comics,
                        focus = focus,
                        metrics = metrics,
                        colors = colors,
                        textMeasurer = textMeasurer,
                        covers = covers,
                        selectedIds = selectedIds,
                        hasUpdateIds = hasUpdateIds,
                        editMode = editMode,
                        updateLabel = updateLabel,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            ShelfCaption(
                comic = comics[active],
                index = active,
                total = comics.size,
                onOpen = { onComicClick(comics[active], null) },
                copyTitleLabel = copyTitleLabel,
                onCopyTitle = if (editMode) null else { { onCopyTitle(comics[active].name) } },
                onPrevious = { animateToLane(focus.roundToInt() - 1f) },
                onNext = { animateToLane(focus.roundToInt() + 1f) },
            )
        }
    }
}

internal object ShelfCoverCache {
    val images = mutableStateMapOf<Int, ImageBitmap>()
    val failed = mutableSetOf<Int>()
    private val order = ArrayDeque<Int>()
    private val client: HttpClient by lazy { httpClient { } }
    private val fileSystem = FileSystem.SYSTEM
    private val dirPath: okio.Path? by lazy { shelfCoverCacheDir()?.toPath() }

    fun has(id: Int): Boolean = images.containsKey(id) || failed.contains(id)

    suspend fun load(id: Int, url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        val sourceKey = ComicSources.keyForComicId(id)
        val dir = dirPath
        val file = dir?.let {
            when (sourceKey) {
                ComicSources.HIPMH, ComicSources.MANGABALL -> it / "cover_${sourceKey}_$id.img"
                else -> it / "cover_$id.img"
            }
        }
        if (dir != null && file != null && fileSystem.exists(file)) {
            val cached = runCatching {
                fileSystem.source(file).buffer().use { it.readByteArray() }
            }.getOrNull()
            val bitmap = cached?.let {
                withContext(Dispatchers.Default) { it.decodeToImageBitmapSafe() }
            }
            if (bitmap != null) return@withContext bitmap
            runCatching { fileSystem.delete(file) }
        }

        val bytes: ByteArray = when (sourceKey) {
            ComicSources.NHENTAI -> (NhentaiApi.loadImageBytes(url) as? ApiResult.Success)?.data ?: return@withContext null
            ComicSources.MANGA18FX -> Manga18fxApi.imageBytes(url)
            ComicSources.NICECAT -> NiceCatApi.imageBytes(url)
            ComicSources.NOYMANGA -> NoyMangaApi.imageBytes(url)
            ComicSources.BAOZI -> BaoziApi.imageBytes(url)
            ComicSources.HIPMH -> HipmhApi.imageBytes(url)
            ComicSources.MANGABALL -> MangaBallApi.imageBytes(url)
            else -> client.get(url).body()
        }
        if (dir != null && file != null) {
            runCatching {
                fileSystem.createDirectories(dir)
                fileSystem.sink(file).buffer().use { it.write(bytes) }
            }
        }
        withContext(Dispatchers.Default) { bytes.decodeToImageBitmapSafe() }
    }

    fun remember(id: Int, bitmap: ImageBitmap) {
        images[id] = bitmap
        order.remove(id)
        order.addLast(id)
        while (order.size > 30) {
            val evicted = order.removeFirst()
            if (evicted != id) images.remove(evicted)
        }
    }
}

/**
 * 写入历史时后台预热封面缓存：用户还在看内容时就把封面下载到磁盘，
 * 之后进历史页/3D 书架直接读缓存，不卡。
 */
internal object ShelfCoverPrefetch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun kick(id: Int, url: String) {
        if (url.isBlank() || ShelfCoverCache.has(id)) return
        scope.launch {
            val bitmap = runCatching { ShelfCoverCache.load(id, url) }.getOrNull()
            if (bitmap == null) {
                ShelfCoverCache.failed.add(id)
            } else {
                withContext(Dispatchers.Main) { ShelfCoverCache.remember(id, bitmap) }
            }
        }
    }
}

private fun ByteArray.decodeToImageBitmapSafe(): ImageBitmap? =
    runCatching { this.decodeToImageBitmap() }.getOrNull()

@Composable
private fun ShelfCaption(
    comic: JmComic,
    index: Int,
    total: Int,
    onOpen: () -> Unit,
    copyTitleLabel: String,
    onCopyTitle: (() -> Unit)?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        ) {
            Text(
                text = comic.name,
                modifier = Modifier.combinedClickable(onClick = onOpen, onLongClick = onCopyTitle, onLongClickLabel = copyTitleLabel),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = comic.authorList.joinToString(" / ").ifBlank {
                    stringResource(Res.string.comic_unknown_author)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(onClick = onPrevious, enabled = index > 0) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = if (index > 0) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    },
                )
            }
            Text(
                text = "${(index + 1).toString().padStart(2, '0')} / " +
                    total.toString().padStart(2, '0'),
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.05.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { onOpen() })
                    },
            )
            IconButton(onClick = onNext, enabled = index < total - 1) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (index < total - 1) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    },
                )
            }
        }
    }
}

private fun DrawScope.drawShelf(
    comics: List<JmComic>,
    focus: Float,
    metrics: ShelfMetrics,
    colors: ShelfColors,
    textMeasurer: TextMeasurer,
    covers: Map<Int, ImageBitmap>,
    selectedIds: Set<Int>,
    hasUpdateIds: Set<Int>,
    editMode: Boolean,
    updateLabel: String,
) {
    clipRect(0f, 0f, size.width, size.height) {
        val count = comics.size
        val focusInt = focus.toInt()
        val first = (focusInt - 8).coerceAtLeast(0)
        val last = (focusInt + 8).coerceAtMost(count - 1)
        if (first > last) return@clipRect
        for (lane in first..last) {
            val relative = lane - focus
            val x = metrics.start + relative * metrics.pitch
            if (x < -400f || x > size.width + 400f) continue
            drawFloor(x, metrics, colors)
        }
        for (lane in first..last) {
            val relative = lane - focus
            val x = metrics.start + relative * metrics.pitch
            if (x < -400f || x > size.width + 400f) continue
            val index = lane
            val comic = comics[index]
            val weight = metrics.weight(relative)
            val origin = metrics.origin(weight)
            val y = metrics.railY(relative)
            drawVolume(
                comic = comic,
                number = index + 1,
                x = x,
                y = y,
                origin = origin,
                weight = weight,
                selected = comic.id in selectedIds,
                hasUpdate = comic.id in hasUpdateIds,
                editMode = editMode,
                metrics = metrics,
                colors = colors,
                textMeasurer = textMeasurer,
                cover = covers[comic.id],
                placeholder = weight > 0.35f,
                updateLabel = updateLabel,
            )
        }
    }
}

private fun DrawScope.drawFloor(
    x: Float,
    metrics: ShelfMetrics,
    colors: ShelfColors,
) {
    val depth = Offset(metrics.cover * DEPTH_X, metrics.cover * DEPTH_Y)
    val front = Offset(metrics.spine, 1.4f * metrics.density)
    val tail = Offset(-10f * metrics.density, 10f * metrics.density)
    val baseY = metrics.baseY + metrics.bodyHeight
    val path = Path().apply {
        moveTo(0f, 0f)
        lineTo(front.x, front.y)
        lineTo(front.x + depth.x, front.y + depth.y)
        lineTo(depth.x, depth.y)
        lineTo(depth.x + tail.x, depth.y + tail.y)
        lineTo(tail.x, tail.y)
        close()
    }
    val bounds = path.getBounds()
    translate(left = x, top = baseY) {
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(colors.floorInk, Color.Transparent),
                start = Offset(bounds.right, bounds.top),
                end = Offset(bounds.left, bounds.bottom),
            ),
        )
    }
}

private fun DrawScope.drawVolume(
    comic: JmComic,
    number: Int,
    x: Float,
    y: Float,
    origin: Offset,
    weight: Float,
    selected: Boolean,
    hasUpdate: Boolean,
    editMode: Boolean,
    metrics: ShelfMetrics,
    colors: ShelfColors,
    textMeasurer: TextMeasurer,
    cover: ImageBitmap?,
    placeholder: Boolean,
    updateLabel: String,
) {
    val ox = x + origin.x
    val oy = y + origin.y
    val spine = metrics.spine
    val coverWidth = metrics.cover
    val height = metrics.bodyHeight

    // cover face: x' = depthX*x + ox + spine ; y' = depthY*x + y + oy + spine*.1
    val canvas = drawContext.canvas
    val bookScale = 1f + 0.12f * weight
    val scaled = bookScale > 1.001f
    if (scaled) {
        val pivotX = x + metrics.footprint / 2f
        val pivotY = y + metrics.baseY + metrics.bodyHeight
        canvas.save()
        canvas.translate(pivotX, pivotY)
        canvas.scale(bookScale, bookScale)
        canvas.translate(-pivotX, -pivotY)
    }
    canvas.save()
    canvas.translate(ox + spine, oy + spine * 0.10f)
    canvas.scale(DEPTH_X, 1f)
    canvas.skew(0f, DEPTH_Y)
    drawCoverCard(
        comic = comic,
        number = number,
        width = coverWidth,
        height = height,
        label = comic.name,
        selected = selected,
        hasUpdate = hasUpdate,
        editMode = editMode,
        cover = cover,
        colors = colors,
        textMeasurer = textMeasurer,
        density = metrics.density,
        placeholder = weight > 0.55f,
        updateLabel = updateLabel,
    )
    canvas.restore()

    // top cap (pages)
    val front = Offset(spine, spine * 0.10f)
    val depth = Offset(coverWidth * DEPTH_X, coverWidth * DEPTH_Y)
    val cap = Path().apply {
        moveTo(ox, oy)
        lineTo(ox + front.x, oy + front.y)
        lineTo(ox + front.x + depth.x, oy + front.y + depth.y)
        lineTo(ox + depth.x, oy + depth.y)
        close()
    }
    val capBounds = cap.getBounds()
    drawPath(
        path = cap,
        brush = Brush.linearGradient(
            colors = listOf(colors.capTop, colors.capBottom),
            start = Offset(capBounds.left, capBounds.top),
            end = Offset(capBounds.right, capBounds.bottom),
        ),
    )
    drawPath(path = cap, color = colors.capStroke, style = Stroke(width = 0.4f * metrics.density))

    // spine face: x' = x + ox ; y' = 0.10*x + y + oy
    canvas.save()
    canvas.translate(ox, oy)
    canvas.skew(0f, 0.10f)
    drawSpine(
        comic = comic,
        number = number,
        width = spine,
        height = height,
        colors = colors,
        textMeasurer = textMeasurer,
        density = metrics.density,
    )
    canvas.restore()

    if (scaled) canvas.restore()
}

private fun DrawScope.drawSpine(
    comic: JmComic,
    number: Int,
    width: Float,
    height: Float,
    colors: ShelfColors,
    textMeasurer: TextMeasurer,
    density: Float,
) {
    drawRect(color = colors.paper, size = androidx.compose.ui.geometry.Size(width, height))
    drawRect(
        color = colors.border,
        size = androidx.compose.ui.geometry.Size(width, height),
        style = Stroke(width = 0.7f * density),
    )

    val codeStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 6.sp,
        letterSpacing = 0.4.sp,
        color = colors.muted,
    )
    val code = textMeasurer.measure(number.toString().padStart(2, '0'), codeStyle)
    val codeWidth = code.size.width.toFloat()
    val codeScale = if (codeWidth > width - 2f * density) {
        (width - 2f * density) / codeWidth
    } else {
        1f
    }
    withScale(codeScale, center = Offset(width / 2f, 9f * density)) {
        drawText(
            textLayoutResult = code,
            topLeft = Offset(
                (width - codeWidth) / 2f,
                9f * density,
            ),
        )
    }

    val titleStyle = TextStyle(
        fontSize = 9.sp,
        lineHeight = 9.7.sp,
        fontWeight = FontWeight.W600,
        color = colors.ink,
    )
    val runs = spineRuns(comic.name).take(7)
    val layouts = runs.map { run ->
        run to textMeasurer.measure(run, titleStyle)
    }
    val runHeights = layouts.map { (run, layout) ->
        if (isLatin(run)) layout.size.width.toFloat() else layout.size.height.toFloat()
    }
    val totalHeight = runHeights.sum()
    val availableTop = 22f * density
    val availableBottom = height - 14f * density
    val available = availableBottom - availableTop
    val titleScale = if (totalHeight > available && totalHeight > 0f) available / totalHeight else 1f

    var cursor = availableTop + (available - totalHeight * titleScale) / 2f
    withScale(titleScale, center = Offset(width / 2f, availableTop + available / 2f)) {
        layouts.forEachIndexed { index, (run, layout) ->
            val runHeight = runHeights[index]
            if (isLatin(run)) {
                val centerY = cursor + runHeight / 2f
                rotate(90f, pivot = Offset(width / 2f, centerY)) {
                    drawText(
                        textLayoutResult = layout,
                        topLeft = Offset(
                            width / 2f - layout.size.width / 2f,
                            centerY - layout.size.height / 2f,
                        ),
                    )
                }
            } else {
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(
                        width / 2f - layout.size.width / 2f,
                        cursor + (runHeight - layout.size.height) / 2f,
                    ),
                )
            }
            cursor += runHeight
        }
    }

    drawCircle(
        color = colors.muted,
        radius = 2.4f * density,
        center = Offset(width / 2f, height - 6f * density),
    )
}

private fun DrawScope.drawCoverCard(
    comic: JmComic,
    number: Int,
    width: Float,
    height: Float,
    label: String,
    selected: Boolean,
    hasUpdate: Boolean,
    editMode: Boolean,
    cover: ImageBitmap?,
    colors: ShelfColors,
    textMeasurer: TextMeasurer,
    density: Float,
    placeholder: Boolean,
    updateLabel: String,
) {    drawRect(color = colors.card, size = androidx.compose.ui.geometry.Size(width, height))
    drawRect(
        color = colors.border,
        size = androidx.compose.ui.geometry.Size(width, height),
        style = Stroke(width = 0.7f * density),
    )

    val padH = 10f * density
    val padTop = 9f * density
    val codeStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 7.sp,
        letterSpacing = 0.5.sp,
        color = colors.muted,
    )
    val topCode = textMeasurer.measure("NO.${number.toString().padStart(3, '0')}", codeStyle)
    drawText(textLayoutResult = topCode, topLeft = Offset(padH, padTop))

    val imageTop = padTop + topCode.size.height + 7f * density
    val imageWidth = width - padH * 2f
    val imageHeight = imageWidth * 166f / 118f
    val imageBottom = imageTop + imageHeight
    val cardBottomCodeTop = height - 8f * density - topCode.size.height

    if (cover != null && imageHeight > 0f) {
        val dstW = imageWidth
        val dstH = imageHeight
        val srcRatio = cover.width.toFloat() / cover.height.toFloat()
        val dstRatio = dstW / dstH
        var srcW = cover.width.toFloat()
        var srcH = cover.height.toFloat()
        if (srcRatio > dstRatio) {
            srcW = cover.height * dstRatio
        } else {
            srcH = cover.width / dstRatio
        }
        val srcX = (cover.width - srcW) / 2f
        val srcY = (cover.height - srcH) / 2f
        drawImage(
            image = cover,
            srcOffset = androidx.compose.ui.unit.IntOffset(srcX.toInt(), srcY.toInt()),
            srcSize = androidx.compose.ui.unit.IntSize(srcW.toInt(), srcH.toInt()),
            dstOffset = androidx.compose.ui.unit.IntOffset(padH.toInt(), imageTop.toInt()),
            dstSize = androidx.compose.ui.unit.IntSize(dstW.toInt(), dstH.toInt()),
            alpha = 1f,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
        )
    } else if (placeholder) {
        drawRect(
            color = Color(0xFF121212),
            topLeft = Offset(padH, imageTop),
            size = androidx.compose.ui.geometry.Size(imageWidth, imageHeight),
        )
        val titleLayout = textMeasurer.measure(
            label,
            TextStyle(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.W700,
                color = Color(0xFFF4F4F4),
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        drawText(
            textLayoutResult = titleLayout,
            topLeft = Offset(
                padH + 8f * density,
                imageTop + imageHeight * 0.62f,
            ),
        )
        val initial = textMeasurer.measure(
            if (comic.id > 0) "JM" else ComicSources.forComicId(comic.id).title,
            TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Medium, color = Color(0xFF8A8A8A)),
        )
        drawText(
            textLayoutResult = initial,
            topLeft = Offset(padH + 8f * density, imageTop + 8f * density),
        )
    }

    val fileCode = textMeasurer.measure(
        ComicSources.displayReference(comic.id),
        codeStyle,
    )
    drawText(
        textLayoutResult = fileCode,
        topLeft = Offset(padH, min(cardBottomCodeTop, imageBottom + 4f * density)),
    )

    if (hasUpdate) {
        val badge = textMeasurer.measure(
            updateLabel,
            TextStyle(fontSize = 7.sp, fontWeight = FontWeight.SemiBold, color = colors.onAccent),
        )
        val badgeW = badge.size.width + 8f * density
        val badgeH = badge.size.height + 3f * density
        val badgeLeft = width - padH - badgeW
        drawRoundRect(
            color = colors.accent,
            topLeft = Offset(badgeLeft, padTop),
            size = androidx.compose.ui.geometry.Size(badgeW, badgeH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(badgeH / 2f),
        )
        drawText(
            textLayoutResult = badge,
            topLeft = Offset(badgeLeft + 4f * density, padTop + 1.5f * density),
        )
    }

    if (editMode && selected) {
        drawRect(
            color = colors.accent,
            size = androidx.compose.ui.geometry.Size(width, height),
            style = Stroke(width = 2.5f * density),
        )
    }
}

private fun DrawScope.withScale(scale: Float, center: Offset, block: DrawScope.() -> Unit) {
    if (scale >= 0.999f) {
        block()
        return
    }
    val canvas = drawContext.canvas
    canvas.save()
    canvas.translate(center.x, center.y)
    canvas.scale(scale, scale)
    canvas.translate(-center.x, -center.y)
    block()
    canvas.restore()
}

private fun isLatin(text: String): Boolean =
    text.isNotEmpty() && text.all { it.code in 0x20..0x7e }

/** Same runs as Wenku8 archiveSpineRuns: CJK per char, latin words rotated. */
private fun spineRuns(title: String): List<String> {
    val runs = ArrayList<String>()
    val latin = StringBuilder()
    fun flush() {
        val value = latin.toString().trim()
        if (value.isNotEmpty()) runs.add(value)
        latin.clear()
    }
    for (glyph in title) {
        if (glyph.code in 0x20..0x7e) {
            latin.append(glyph)
        } else {
            flush()
            runs.add(glyph.toString())
        }
    }
    flush()
    return runs
}
