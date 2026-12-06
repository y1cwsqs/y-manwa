package com.liar.jmcomicplus.ui.widget.color_picker

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.data.model.ThemeDefaults
import com.liar.jmcomicplus.ui.widget.container
import com.liar.jmcomicplus.ui.widget.shape.MaterialStarShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeColorPalette(
    selectedArgb: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ThemeDefaults.themeColors.forEach { option ->
            ColorTuplePreviewButton(
                primary = Color(option.argb),
                selected = option.argb == selectedArgb,
                onClick = { onSelect(option.argb) },
            )
        }
    }
}

@Composable
private fun ColorTuplePreviewButton(
    primary: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {

    val secondary = remember(primary) { primary.deriveSecondary() }
    val tertiary = remember(primary) { primary.deriveTertiary() }

    Box(
        modifier = modifier
            .size(52.dp)
            .container(
                shape = MaterialStarShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                resultPadding = 0.dp,
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                shape = MaterialStarShape,
            )
            .clickable(onClick = onClick)

            .padding(3.dp)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {

        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(primary),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(tertiary),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(secondary),
                )
            }
        }

        AnimatedContent(targetState = selected, label = "paletteSelected") { isSelected ->
            if (isSelected) {
                BoxWithConstraints(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val badgeSize: Dp = maxWidth * (5f / 9f)
                    val darkMode = primary.luminance() < 0.3f
                    val badgeColor by animateColorAsState(
                        targetValue = lerp(
                            start = primary,
                            stop = if (darkMode) Color.White else Color.Black,
                            fraction = if (darkMode) 0.8f else 0.5f,
                        ),
                        label = "paletteBadge",
                    )
                    Box(
                        modifier = Modifier
                            .size(badgeSize)
                            .background(color = badgeColor, shape = CircleShape),
                    )
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(maxWidth * (1f / 3f)),
                    )
                }
            }
        }
    }
}

private data class Hsl(val hue: Float, val saturation: Float, val lightness: Float)

private fun Color.toHsl(): Hsl {
    val r = red
    val g = green
    val b = blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    if (max == min) return Hsl(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        r -> (g - b) / d + if (g < b) 6f else 0f
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    }
    return Hsl(hue = h * 60f, saturation = s, lightness = l)
}

private fun Color.Companion.fromHsl(h: Float, s: Float, l: Float, alpha: Float = 1f): Color {
    if (s == 0f) return Color(red = l, green = l, blue = l, alpha = alpha)
    val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
    val p = 2f * l - q
    val hk = ((h % 360f) + 360f) % 360f / 360f
    fun channel(t0: Float): Float {
        var t = t0
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    return Color(
        red = channel(hk + 1f / 3f),
        green = channel(hk),
        blue = channel(hk - 1f / 3f),
        alpha = alpha,
    )
}

private fun Color.deriveSecondary(): Color {
    val h = toHsl()
    return Color.fromHsl(
        h = h.hue + 30f,
        s = (h.saturation * 0.7f).coerceIn(0f, 1f),
        l = (h.lightness * 0.85f).coerceIn(0f, 1f),
        alpha = alpha,
    )
}

private fun Color.deriveTertiary(): Color {
    val h = toHsl()
    return Color.fromHsl(
        h = h.hue - 30f,
        s = (h.saturation * 0.9f).coerceIn(0f, 1f),
        l = (h.lightness * 1.15f).coerceAtMost(1f),
        alpha = alpha,
    )
}
