package com.liar.jmcomicplus.ui.widget.sliders

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.LocalContainerColor
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.widget.container
import com.liar.jmcomicplus.ui.widget.shape.MaterialStarShape
import com.liar.jmcomicplus.ui.widget.theme.compositeOver
import com.liar.jmcomicplus.ui.widget.theme.outlineVariant
import kotlin.math.roundToInt

@Composable
fun FancySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    enabled: Boolean = true,
    containerColor: Color = Color.Unspecified,
) {
    val colorScheme = MaterialTheme.colorScheme
    val activeTrackColor = colorScheme.primaryContainer
    val inactiveTrackColor = SwitchDefaults.colors().disabledCheckedTrackColor
    val thumbColor = colorScheme.onPrimaryContainer
    val activeTickColor = colorScheme.inverseSurface
    val inactiveTickColor = colorScheme.surface

    val resolvedContainer = if (containerColor == Color.Unspecified) {
        LocalContainerColor.current ?: colorScheme.surfaceContainerLow
    } else containerColor
    val pillColor = resolvedContainer
        .copy(alpha = 0.5f)
        .compositeOver(colorScheme.surface)
        .copy(alpha = activeTrackColor.alpha)

    val trackHeight = 38.dp
    val thumbSize = 26.dp

    val animatedValue by animateFloatAsState(
        targetValue = value,
        animationSpec = tween(100),
        label = "sliderValue"
    )
    val fraction = ((animatedValue - valueRange.start) /
        (valueRange.endInclusive - valueRange.start))
        .coerceIn(0f, 1f)

    val borderColor = colorScheme.outlineVariant(
        luminance = 0.1f,
        onTopOf = inactiveTrackColor
    ).copy(alpha = 0.3f)

    BoxWithConstraints(
        modifier = modifier
            .height(trackHeight)
            .container(
                shape = ShapeDefaults.circle,
                color = pillColor,
                resultPadding = 0.dp,
                borderColor = borderColor,
                autoShadowElevation = 0.dp,
                isStandaloneContainer = false,
                composeColorOnTopOfBackground = false
            )
            .padding(horizontal = 6.dp)
            .pointerInput(enabled, valueRange.start, valueRange.endInclusive, steps) {
                if (!enabled) return@pointerInput
                val thumbPx = thumbSize.toPx()
                val usableWidthPx = (size.width - thumbPx).coerceAtLeast(1f)

                fun xToValue(x: Float): Float {
                    val rawFraction = ((x - thumbPx / 2f) / usableWidthPx).coerceIn(0f, 1f)
                    val fraction = if (steps > 0) {
                        val stepCount = steps + 1
                        (rawFraction * stepCount).roundToInt().toFloat() / stepCount
                    } else {
                        rawFraction
                    }
                    return valueRange.start +
                        fraction * (valueRange.endInclusive - valueRange.start)
                }

                awaitEachGesture {
                    val down = awaitFirstDown()
                    val up = waitForUpOrCancellation()
                    if (up != null) {
                        onValueChange(xToValue(up.position.x))
                    } else {
                        drag(down.id) { change ->
                            change.consume()
                            onValueChange(xToValue(change.position.x))
                        }
                    }
                }
            }
    ) {
        val thumbOffset = (maxWidth - thumbSize) * fraction

        Canvas(modifier = Modifier.fillMaxSize()) {
            val capRadius = size.height / 2f
            val trackLeft = (thumbSize / 2f).toPx()
            val trackWidthPx = (size.width - thumbSize.toPx()).coerceAtLeast(1f)

            drawRoundRect(
                color = inactiveTrackColor,
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
                cornerRadius = CornerRadius(capRadius, capRadius)
            )

            val activeRight = trackLeft + trackWidthPx * fraction + capRadius
            if (activeRight > 0f) {
                drawRoundRect(
                    color = activeTrackColor,
                    topLeft = Offset(-capRadius, 0f),
                    size = Size(activeRight + capRadius, size.height),
                    cornerRadius = CornerRadius(capRadius, capRadius)
                )
            }

            if (steps > 0) {
                val tickRadius = 1.dp.toPx()
                val centerY = size.height / 2f
                for (i in 1..steps) {
                    val tick = i.toFloat() / (steps + 1)
                    drawCircle(
                        color = if (tick <= fraction) activeTickColor else inactiveTickColor,
                        radius = tickRadius,
                        center = Offset(trackLeft + trackWidthPx * tick, centerY)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .rotate(1080f * fraction)
                .shadow(
                    elevation = 0.dp,
                    shape = MaterialStarShape
                )
                .background(thumbColor, MaterialStarShape)
                .size(thumbSize)
        )
    }
}
