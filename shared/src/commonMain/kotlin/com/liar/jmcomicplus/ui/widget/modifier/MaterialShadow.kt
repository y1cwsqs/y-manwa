package com.liar.jmcomicplus.ui.widget.modifier

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Modifier.materialShadow(
    shape: Shape,
    elevation: Dp,
    enabled: Boolean = true,
    isClipped: Boolean = true,
    color: Color = Color.Black,
): Modifier = materialShadow(
    shape = shape,
    elevation = animateDpAsState(if (enabled) elevation else 0.dp),
    isClipped = isClipped,
    color = color,
)

@Composable
fun Modifier.materialShadow(
    shape: Shape,
    elevation: State<Dp>,
    isClipped: Boolean = true,
    color: Color = Color.Black,
): Modifier {
    val value = elevation.value
    if (value <= 0.dp) return this
    return shadow(
        elevation = value,
        shape = shape,
        clip = false,
        ambientColor = color,
        spotColor = color,
    )
}
