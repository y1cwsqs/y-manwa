package com.liar.jmcomicplus.ui.widget

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isUnspecified
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.takeOrElse
import com.liar.jmcomicplus.ui.widget.theme.compositeOver

val LocalContainerColor = compositionLocalOf<Color?> { null }

@Composable
fun Modifier.container(
    shape: Shape = ShapeDefaults.default,
    color: Color = Color.Unspecified,
    resultPadding: Dp = 0.dp,
    borderWidth: Dp = Dp.Unspecified,
    borderColor: Color? = null,
    autoShadowElevation: Dp = 1.dp,
    isStandaloneContainer: Boolean = true,
    composeColorOnTopOfBackground: Boolean = true
): Modifier {
    val settingsState = LocalSettingsState.current
    val colorScheme = MaterialTheme.colorScheme

    val containerColor = if (color.isUnspecified) {
        LocalContainerColor.current ?: colorScheme.surfaceContainerLow
    } else if (composeColorOnTopOfBackground) {
        color.compositeOver(colorScheme.background)
    } else {
        color
    }

    val targetBorderWidth = borderWidth.takeOrElse { settingsState.borderWidth }
    val enableShadow = isStandaloneContainer && settingsState.drawContainerShadows

    val elevation = animateDpAsState(
        targetValue = if (targetBorderWidth > 0.dp || !enableShadow) {
            0.dp
        } else {
            autoShadowElevation.coerceAtLeast(0.dp)
        },
        label = "containerElevation",
    ).value

    val outlineColor = borderColor ?: colorScheme.outlineVariant

    return this
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    clip = false,
                )
            } else Modifier
        )
        .then(
            Modifier.background(color = containerColor, shape = shape)
        )
        .then(
            if (targetBorderWidth > 0.dp) {
                Modifier.border(
                    width = targetBorderWidth,
                    color = outlineColor,
                    shape = shape,
                )
            } else Modifier
        )
        .then(
            Modifier.clip(shape)
        )
        .then(
            if (resultPadding > 0.dp) Modifier.padding(resultPadding) else Modifier
        )
}

@Composable
fun shapeByInteraction(
    shape: Shape,
    pressedShape: Shape,
    interactionSource: InteractionSource?,
    enabled: Boolean = true
): Shape {
    if (!enabled || interactionSource == null) return shape

    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val active = pressed || focused

    if (shape !is CornerBasedShape || pressedShape !is CornerBasedShape) {
        return if (active) pressedShape else shape
    }

    val density = LocalDensity.current

    fun cornerDp(corner: CornerSize): Dp =
        with(density) { corner.toPx(Size.Unspecified, density).toDp() }

    val topStart by animateDpAsState(
        targetValue = if (active) cornerDp(pressedShape.topStart) else cornerDp(shape.topStart),
        label = "cornerTopStart",
    )
    val topEnd by animateDpAsState(
        targetValue = if (active) cornerDp(pressedShape.topEnd) else cornerDp(shape.topEnd),
        label = "cornerTopEnd",
    )
    val bottomStart by animateDpAsState(
        targetValue = if (active) cornerDp(pressedShape.bottomStart) else cornerDp(shape.bottomStart),
        label = "cornerBottomStart",
    )
    val bottomEnd by animateDpAsState(
        targetValue = if (active) cornerDp(pressedShape.bottomEnd) else cornerDp(shape.bottomEnd),
        label = "cornerBottomEnd",
    )

    return RoundedCornerShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomStart = bottomStart,
        bottomEnd = bottomEnd,
    )
}
