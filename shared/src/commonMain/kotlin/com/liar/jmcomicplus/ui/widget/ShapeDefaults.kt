package com.liar.jmcomicplus.ui.widget

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object ShapeDefaults {

    @Composable
    fun byIndex(
        index: Int,
        size: Int,
        forceDefault: Boolean = false,
        vertical: Boolean = true,
        roundedCorner: Dp = 16.dp,
        defaultCorner: Dp = 4.dp
    ): Shape {
        val allRounded = index == -1 || size == 1 || forceDefault

        val roundTop = allRounded || (vertical && index == 0 && size > 1)
        val roundBottom = allRounded || (vertical && index == size - 1 && size > 1)
        val roundStart = allRounded || (!vertical && index == 0 && size > 1)
        val roundEnd = allRounded || (!vertical && index == size - 1 && size > 1)

        return RoundedCornerShape(
            topStart = if (roundTop || roundStart) roundedCorner else defaultCorner,
            topEnd = if (roundTop || roundEnd) roundedCorner else defaultCorner,
            bottomStart = if (roundBottom || roundStart) roundedCorner else defaultCorner,
            bottomEnd = if (roundBottom || roundEnd) roundedCorner else defaultCorner
        )
    }

    val default
        @Composable get() = RoundedCornerShape(16.dp)

    val pressed
        @Composable get() = RoundedCornerShape(6.dp)

    val center
        @Composable get() = RoundedCornerShape(4.dp)

    val top
        @Composable get() = RoundedCornerShape(
            topStart = 16.dp,
            topEnd = 16.dp,
            bottomStart = 4.dp,
            bottomEnd = 4.dp
        )

    val bottom
        @Composable get() = RoundedCornerShape(
            topStart = 4.dp,
            topEnd = 4.dp,
            bottomStart = 16.dp,
            bottomEnd = 16.dp
        )

    val small
        @Composable get() = RoundedCornerShape(12.dp)

    val smallTop
        @Composable get() = RoundedCornerShape(
            topStart = 12.dp,
            topEnd = 12.dp,
            bottomStart = 4.dp,
            bottomEnd = 4.dp
        )

    val smallBottom
        @Composable get() = RoundedCornerShape(
            topStart = 4.dp,
            topEnd = 4.dp,
            bottomStart = 12.dp,
            bottomEnd = 12.dp
        )

    val circle
        @Composable get(): Shape = CircleShape

    val extraSmall
        @Composable get() = RoundedCornerShape(4.dp)

    val mini
        @Composable get() = RoundedCornerShape(8.dp)

    val smallMini
        @Composable get() = RoundedCornerShape(10.dp)

    val large
        @Composable get() = RoundedCornerShape(20.dp)
}
