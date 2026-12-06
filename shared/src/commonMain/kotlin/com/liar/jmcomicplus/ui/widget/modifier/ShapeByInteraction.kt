package com.liar.jmcomicplus.ui.widget.modifier

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Stable
internal class AnimatedShape(
    initialShape: CornerBasedShape,
    private val density: Density,
    private val animationSpec: FiniteAnimationSpec<Float>,
) : Shape {

    private var referenceSize: Size = Size(
        width = with(density) { 48.dp.toPx() },
        height = with(density) { 48.dp.toPx() },
    )

    private val topStart = Animatable(initialShape.topStart.toPx(referenceSize, density))
    private val topEnd = Animatable(initialShape.topEnd.toPx(referenceSize, density))
    private val bottomStart = Animatable(initialShape.bottomStart.toPx(referenceSize, density))
    private val bottomEnd = Animatable(initialShape.bottomEnd.toPx(referenceSize, density))

    private val corners: List<Animatable<Float, androidx.compose.animation.core.AnimationVector1D>>
        get() = listOf(topStart, topEnd, bottomStart, bottomEnd)

    suspend fun animateTo(targetShape: CornerBasedShape) = coroutineScope {
        val targets = listOf(
            targetShape.topStart.toPx(referenceSize, density),
            targetShape.topEnd.toPx(referenceSize, density),
            targetShape.bottomStart.toPx(referenceSize, density),
            targetShape.bottomEnd.toPx(referenceSize, density),
        )
        corners.forEachIndexed { index, corner ->
            launch {
                corner.animateTo(
                    targetValue = targets[index],
                    animationSpec = animationSpec,
                )
            }
        }
    }

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (size.width > 1f && size.height > 1f) {
            referenceSize = size
        }
        val scale = density.density / this.density.density
        val maxRadius = size.minDimension / 2f
        fun radius(value: Float): Float = (value * scale).coerceIn(0f, maxRadius)

        val roundRect = RoundRect(
            rect = Rect(Offset.Zero, size),
            topLeft = CornerRadius(radius(topStart.value), radius(topStart.value)),
            topRight = CornerRadius(radius(topEnd.value), radius(topEnd.value)),
            bottomRight = CornerRadius(radius(bottomEnd.value), radius(bottomEnd.value)),
            bottomLeft = CornerRadius(radius(bottomStart.value), radius(bottomStart.value)),
        )
        return Outline.Rounded(roundRect)
    }
}

@Composable
fun shapeByInteraction(
    shape: Shape,
    pressedShape: Shape,
    interactionSource: InteractionSource?,
): Shape {
    if (interactionSource == null) return shape
    var active by remember { mutableStateOf(false) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collectLatest { interaction ->
            when (interaction) {
                is PressInteraction.Press -> active = true
                is PressInteraction.Release -> active = false
                is PressInteraction.Cancel -> active = false
                is FocusInteraction.Focus -> active = true
                is FocusInteraction.Unfocus -> active = false
            }
        }
    }
    val source = shape as? CornerBasedShape
    val pressed = pressedShape as? CornerBasedShape
    if (source == null || pressed == null) {
        return if (active) pressedShape else shape
    }
    val density = LocalDensity.current
    val animatedShape = remember(source, pressed, density) {
        AnimatedShape(
            initialShape = source,
            density = density,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
    val target = if (active) pressed else source
    LaunchedEffect(target) {
        animatedShape.animateTo(target)
    }
    return animatedShape
}