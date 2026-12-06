package com.liar.jmcomicplus.ui.adaptive

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

fun comicGridCells(availableWidth: Dp): GridCells = when {
    availableWidth < 600.dp -> GridCells.Fixed(3)
    availableWidth < 840.dp -> GridCells.Adaptive(150.dp)
    availableWidth < 1280.dp -> GridCells.Adaptive(160.dp)
    else -> GridCells.Adaptive(172.dp)
}

fun Modifier.mouseDragScroll(
    orientation: Orientation,
    state: ScrollableState,
    enabled: () -> Boolean = { true },
): Modifier = pointerInput(orientation, state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.type != PointerType.Mouse) return@awaitEachGesture
        if (!enabled()) return@awaitEachGesture
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id && it.pressed } ?: break
            if (change.isConsumed) continue
            val delta = if (orientation == Orientation.Horizontal) {
                change.positionChange().x
            } else {
                change.positionChange().y
            }
            if (delta != 0f) {
                state.dispatchRawDelta(delta)
                change.consume()
            }
        }
    }
}

fun Modifier.mouseDragPager(
    state: PagerState,
    orientation: Orientation,
    enabled: () -> Boolean = { true },
): Modifier = pointerInput(state, orientation) {
    while (true) {
        var pendingTarget = -1
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != PointerType.Mouse) return@awaitEachGesture
            if (!enabled()) return@awaitEachGesture
            var dragged = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id && it.pressed } ?: break
                if (change.isConsumed) return@awaitEachGesture
                val delta = if (orientation == Orientation.Horizontal) {
                    change.positionChange().x
                } else {
                    change.positionChange().y
                }
                if (delta != 0f) {
                    dragged = true
                    state.dispatchRawDelta(delta)
                    change.consume()
                }
            }
            if (dragged) {
                pendingTarget = (state.currentPage + state.currentPageOffsetFraction.roundToInt())
                    .coerceIn(0, state.pageCount - 1)
            }
        }
        if (pendingTarget >= 0 && pendingTarget != state.currentPage) {
            state.scrollToPage(pendingTarget)
        }
    }
}
