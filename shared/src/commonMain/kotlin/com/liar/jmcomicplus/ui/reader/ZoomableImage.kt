package com.liar.jmcomicplus.ui.reader

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val MAX_SCALE = 5f

private const val DOUBLE_TAP_SCALE = 2.5f

private const val WHEEL_PAGE_THRESHOLD = 36f

@Composable
fun ZoomableImage(
    modifier: Modifier = Modifier,
    doubleTapZoom: Boolean,
    onTap: (Offset) -> Unit,
    onWheel: ((Float) -> Boolean)? = null,
    zoomState: MutableFloatState? = null,
    content: @Composable () -> Unit,
) {
    val internalScale = remember { mutableFloatStateOf(1f) }
    val scaleState = zoomState ?: internalScale
    var translation by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var wheelAccum by remember { mutableFloatStateOf(0f) }
    var zoomAnimation by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val tapCallback by rememberUpdatedState(onTap)
    val wheelCallback by rememberUpdatedState(onWheel)

    fun setTransform(scale: Float, offset: Offset) {
        val maxX = (scale - 1f) * containerSize.width / 2f
        val maxY = (scale - 1f) * containerSize.height / 2f
        translation = Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
        scaleState.floatValue = scale
    }

    fun scaleAround(
        focus: Offset,
        startScale: Float,
        startOffset: Offset,
        nextScale: Float,
        pan: Offset = Offset.Zero,
    ) {
        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
        val relativeFocus = focus - center
        // Keep the content at the previous focus under the current focus (previous + pan).
        setTransform(nextScale, relativeFocus + (startOffset - relativeFocus) * (nextScale / startScale) + pan)
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged {
                containerSize = it
                setTransform(scaleState.floatValue, translation)
            }
            .pointerInput(scaleState) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var transforming = false
                    var pendingPan = Offset.Zero
                    do {
                        // Claim pinch and zoomed drag before the child pager/list processes them.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressedCount = event.changes.count { it.pressed }
                        val panChange = event.calculatePan()
                        if (!transforming) {
                            if (pressedCount >= 2) {
                                transforming = true
                            } else if (pressedCount == 1 && scaleState.floatValue > 1f) {
                                pendingPan += panChange
                                transforming = pendingPan.getDistance() >= viewConfiguration.touchSlop
                            }
                            if (transforming) zoomAnimation?.cancel()
                        }
                        if (transforming) {
                            val currentScale = scaleState.floatValue
                            val nextScale = (currentScale * event.calculateZoom()).coerceIn(1f, MAX_SCALE)
                            if (nextScale != currentScale) {
                                scaleAround(
                                    focus = event.calculateCentroid(useCurrent = false),
                                    startScale = currentScale,
                                    startOffset = translation,
                                    nextScale = nextScale,
                                    pan = panChange,
                                )
                            } else if (panChange != Offset.Zero) {
                                setTransform(currentScale, translation + panChange)
                            }
                            event.changes.forEach { change -> change.consume() }
                        }
                    } while (pressedCount > 0)
                }
            }

            .pointerInput(scaleState) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.firstOrNull() ?: continue
                        if (change.isConsumed) continue
                        val delta = change.scrollDelta.y
                        if (delta == 0f) continue
                        val currentScale = scaleState.floatValue
                        if (currentScale > 1f) {
                            zoomAnimation?.cancel()
                            val nextScale = (currentScale * (1f - delta * 0.005f)).coerceIn(1f, MAX_SCALE)
                            scaleAround(change.position, currentScale, translation, nextScale)
                            change.consume()
                        } else {
                            val callback = wheelCallback
                            if (callback != null) {
                                wheelAccum += delta
                                if (abs(wheelAccum) >= WHEEL_PAGE_THRESHOLD) {
                                    val handled = callback(wheelAccum)
                                    wheelAccum = 0f
                                    if (handled) change.consume()
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(doubleTapZoom, scaleState, haptics) {
                detectTapGestures(
                    onTap = { position -> tapCallback(position) },
                    onDoubleTap = if (doubleTapZoom) { position ->
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        zoomAnimation?.cancel()
                        zoomAnimation = scope.launch {
                            val startScale = scaleState.floatValue
                            val startOffset = translation
                            animate(
                                initialValue = startScale,
                                targetValue = if (startScale > 1f) 1f else DOUBLE_TAP_SCALE,
                                animationSpec = tween(220),
                            ) { value, _ ->
                                scaleAround(position, startScale, startOffset, value)
                            }
                        }
                    } else null,
                )
            },
    ) {
        // Only the content layer moves; gesture coordinates and clipping stay in viewport space.
        Box(
            modifier = Modifier.matchParentSize().graphicsLayer {
                scaleX = scaleState.floatValue
                scaleY = scaleState.floatValue
                translationX = translation.x
                translationY = translation.y
            },
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}
