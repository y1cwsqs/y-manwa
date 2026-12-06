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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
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
    val offsetXState = remember { mutableFloatStateOf(0f) }
    val offsetYState = remember { mutableFloatStateOf(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var wheelAccum by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val doubleTapEnabled by rememberUpdatedState(doubleTapZoom)
    val tapCallback by rememberUpdatedState(onTap)
    val wheelCallback by rememberUpdatedState(onWheel)

    fun clampOffset() {
        val scale = scaleState.floatValue
        if (scale <= 1.0001f) {
            offsetXState.floatValue = 0f
            offsetYState.floatValue = 0f
            return
        }
        val w = containerSize.width
        val h = containerSize.height
        if (w <= 0 || h <= 0) return

        offsetXState.floatValue = offsetXState.floatValue.coerceIn(-(scale - 1f) * w / 2f, (scale - 1f) * w / 2f)
        offsetYState.floatValue = offsetYState.floatValue.coerceIn(-(scale - 1f) * h / 2f, (scale - 1f) * h / 2f)
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { containerSize = it }

            .pointerInput(Unit) {
                awaitEachGesture {

                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        val zoomed = scaleState.floatValue > 1f

                        if (pressedCount >= 2 || zoomed) {
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val currentScale = scaleState.floatValue
                                if (zoomChange != 1f) {
                                    val newScale = (currentScale * zoomChange).coerceIn(1f, MAX_SCALE)
                                    if (newScale != currentScale) {
                                        val factor = newScale / currentScale
                                        offsetXState.floatValue =
                                            centroid.x - (centroid.x - offsetXState.floatValue) * factor
                                        offsetYState.floatValue =
                                            centroid.y - (centroid.y - offsetYState.floatValue) * factor
                                        scaleState.floatValue = newScale
                                    }
                                } else {
                                    offsetXState.floatValue += panChange.x
                                    offsetYState.floatValue += panChange.y
                                }
                                clampOffset()
                            }
                        }

                        if (pressedCount >= 2 || zoomed) {
                            event.changes.forEach { change -> change.consume() }
                        }

                        if (event.changes.none { it.pressed }) break
                    }
                }
            }

            .pointerInput(doubleTapZoom) {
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
                            val nextScale = (currentScale * (1f - delta * 0.005f)).coerceIn(1f, MAX_SCALE)
                            if (nextScale != currentScale) {
                                val factor = nextScale / currentScale
                                val pos = change.position
                                scaleState.floatValue = nextScale
                                offsetXState.floatValue = pos.x - (pos.x - offsetXState.floatValue) * factor
                                offsetYState.floatValue = pos.y - (pos.y - offsetYState.floatValue) * factor
                                clampOffset()
                            }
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
            .pointerInput(doubleTapZoom) {
                detectTapGestures(
                    onTap = { position -> tapCallback(position) },
                    onDoubleTap = { pos ->
                        if (doubleTapEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            scope.launch {
                                val currentScale = scaleState.floatValue
                                if (currentScale > 1f) {

                                    animate(
                                        initialValue = currentScale,
                                        targetValue = 1f,
                                        animationSpec = tween(220),
                                    ) { value, _ ->
                                        scaleState.floatValue = value
                                        offsetXState.floatValue = pos.x * (1f - value)
                                        offsetYState.floatValue = pos.y * (1f - value)
                                    }
                                    offsetXState.floatValue = 0f
                                    offsetYState.floatValue = 0f
                                } else {

                                    animate(
                                        initialValue = 1f,
                                        targetValue = DOUBLE_TAP_SCALE,
                                        animationSpec = tween(220),
                                    ) { value, _ ->
                                        scaleState.floatValue = value
                                        offsetXState.floatValue = pos.x * (1f - value)
                                        offsetYState.floatValue = pos.y * (1f - value)
                                    }
                                    clampOffset()
                                }
                            }
                        }
                    },
                )
            }
            .graphicsLayer {
                scaleX = scaleState.floatValue
                scaleY = scaleState.floatValue
                translationX = offsetXState.floatValue
                translationY = offsetYState.floatValue
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
