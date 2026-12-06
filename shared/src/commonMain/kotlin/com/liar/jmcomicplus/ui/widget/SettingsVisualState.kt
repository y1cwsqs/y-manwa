package com.liar.jmcomicplus.ui.widget

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class SettingsVisualState(
    val drawContainerShadows: Boolean = true,
    val drawButtonShadows: Boolean = true,
    val borderWidth: Dp = 0.dp,
)

val LocalSettingsState = compositionLocalOf { SettingsVisualState() }

@Composable
fun rememberSettingsVisualState(
    drawContainerShadows: Boolean = true,
    drawButtonShadows: Boolean = true,
    borderWidth: Dp = 0.dp,
): SettingsVisualState = remember(drawContainerShadows, drawButtonShadows, borderWidth) {
    SettingsVisualState(
        drawContainerShadows = drawContainerShadows,
        drawButtonShadows = drawButtonShadows,
        borderWidth = borderWidth,
    )
}
