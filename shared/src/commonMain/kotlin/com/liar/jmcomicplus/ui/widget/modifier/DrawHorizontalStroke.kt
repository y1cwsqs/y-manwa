package com.liar.jmcomicplus.ui.widget.modifier

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Modifier.drawHorizontalStroke(
    top: Boolean = false,
    strokeWidth: Dp = 0.5.dp,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    return this.drawBehind {
        val y = if (top) strokeWidth.toPx() / 2f else size.height - strokeWidth.toPx() / 2f
        drawLine(
            color = color,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = strokeWidth.toPx(),
        )
    }
}
