package com.liar.jmcomicplus.ui.widget.shape

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

class SquircleShape(
    private val topStart: CornerSize = CornerSize(100),
    private val topEnd: CornerSize = CornerSize(100),
    private val bottomStart: CornerSize = CornerSize(100),
    private val bottomEnd: CornerSize = CornerSize(100),
    private val smoothing: Float = 0.766f
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        fun corner(cornerSize: CornerSize): Float =
            cornerSize.toPx(size, density).coerceIn(0f, size.minDimension / 2f)

        val topLeft = corner(topStart)
        val topRight = corner(topEnd)
        val bottomLeft = corner(bottomStart)
        val bottomRight = corner(bottomEnd)

        val smoothingFactor = 1f - smoothing
        val width = size.width
        val height = size.height

        val path = Path().apply {
            moveTo(topLeft, 0f)
            lineTo(width - topRight, 0f)
            cubicTo(
                width - topRight * smoothingFactor, 0f,
                width, topRight * smoothingFactor,
                width, topRight
            )
            lineTo(width, height - bottomRight)
            cubicTo(
                width, height - bottomRight * smoothingFactor,
                width - bottomRight * smoothingFactor, height,
                width - bottomRight, height
            )
            lineTo(bottomLeft, height)
            cubicTo(
                bottomLeft * smoothingFactor, height,
                0f, height - bottomLeft * smoothingFactor,
                0f, height - bottomLeft
            )
            lineTo(0f, topLeft)
            cubicTo(
                0f, topLeft * smoothingFactor,
                topLeft * smoothingFactor, 0f,
                topLeft, 0f
            )
            close()
        }

        return Outline.Generic(path)
    }
}
