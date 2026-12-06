package com.liar.jmcomicplus.ui.widget.enhanced

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.liar.jmcomicplus.ui.widget.modifier.drawHorizontalStroke
import kotlin.math.PI
import kotlin.math.tan

@Composable
fun EnhancedModalSheetDragHandle(
    modifier: Modifier = Modifier,
    color: Color = EnhancedBottomSheetDefaults.barContainerColor,
    drawStroke: Boolean = true,
    showDragHandle: Boolean = true,
    bendAngle: Float = 0f,
    strokeWidth: Dp = EnhancedBottomSheetDefaults.dragHandleHeight,
    heightWhenDisabled: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier = modifier
            .then(
                if (drawStroke) {
                    Modifier
                        .drawHorizontalStroke()
                        .zIndex(Float.MAX_VALUE)
                } else Modifier
            )
            .background(color),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showDragHandle) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                BendableDragHandle(
                    width = 40.dp,
                    angleDegrees = bendAngle,
                    strokeWidth = strokeWidth,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                        .copy(alpha = 0.4f),
                )
            }
        } else {
            Spacer(modifier = Modifier.height(heightWhenDisabled))
        }

        content()
    }
}

@Composable
private fun BendableDragHandle(
    width: Dp,
    angleDegrees: Float,
    strokeWidth: Dp,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val stroke = with(density) { strokeWidth.toPx() }
    val totalWidth = with(density) { width.toPx() }
    val halfWidth = totalWidth / 2f
    val halfStroke = stroke / 2f

    val angleRadians =
        ((angleDegrees * (64 / width.value).coerceAtMost(1f)) * PI / 180f).toFloat()
    val height = tan(angleRadians) * halfWidth

    Canvas(
        modifier = modifier
            .width(width)
            .height(height.dp + strokeWidth),
    ) {
        val centerY = size.height / 2f
        val centerX = size.width / 2f

        val leftStart = Offset(0f, centerY)
        val center = Offset(centerX, centerY + height)
        val rightEnd = Offset(size.width, centerY)

        drawLine(
            color = color,
            start = leftStart,
            end = center,
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = center,
            end = rightEnd,
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = color,
            radius = halfStroke,
            center = center,
        )
    }
}
