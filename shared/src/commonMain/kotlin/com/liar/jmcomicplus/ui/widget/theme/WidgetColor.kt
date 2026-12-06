package com.liar.jmcomicplus.ui.widget.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

@Stable
fun Color.blend(
    color: Color,
    fraction: Float = 0.2f
): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = red * (1f - f) + color.red * f,
        green = green * (1f - f) + color.green * f,
        blue = blue * (1f - f) + color.blue * f,
        alpha = alpha * (1f - f) + color.alpha * f
    )
}

@Stable
fun Color.compositeOver(background: Color): Color {
    val sa = alpha
    if (sa >= 1f) return this
    val a = sa + background.alpha * (1f - sa)
    if (a <= 0f) return Color.Transparent
    return Color(
        red = (red * sa + background.red * background.alpha * (1f - sa)) / a,
        green = (green * sa + background.green * background.alpha * (1f - sa)) / a,
        blue = (blue * sa + background.blue * background.alpha * (1f - sa)) / a,
        alpha = a
    )
}

@Stable
fun Color.inverseByLuma(
    fraction: (Boolean) -> Float = { 0.5f }
): Color = if (luminance() < 0.3f) blend(Color.White, fraction(true))
else blend(Color.Black, fraction(false))

@Composable
fun ColorScheme.outlineVariant(
    luminance: Float = 0.1f,
    onTopOf: Color = surfaceContainer
): Color = onSecondaryContainer
    .copy(alpha = luminance)
    .compositeOver(onTopOf)

@Composable
fun Color.harmonizeWithPrimary(): Color {
    val primary = MaterialTheme.colorScheme.primary
    val l = luminance()
    val fraction = if (l < 0.5f) 0.35f else 0.3f
    return blend(primary, fraction)
}

inline val ColorScheme.mixedContainer: Color
    @Composable get() = tertiaryContainer.blend(primaryContainer, 0.4f)

inline val ColorScheme.onMixedContainer: Color
    @Composable get() = onTertiaryContainer.blend(onPrimaryContainer, 0.4f)
