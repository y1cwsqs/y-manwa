package com.liar.jmcomicplus.ui.widget

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.shape.SquircleShape
import com.liar.jmcomicplus.ui.widget.theme.blend
import com.liar.jmcomicplus.ui.widget.theme.compositeOver

object IconShapeDefaults {

    val containerColor: Color
        @Composable
        get() {
            val colorScheme = MaterialTheme.colorScheme
            val isDark = colorScheme.surface.luminance() < 0.5f
            return if (isDark) {
                colorScheme.primary.blend(colorScheme.primaryContainer).copy(alpha = 0.2f)
            } else {
                colorScheme.primaryContainer.blend(colorScheme.primary).copy(alpha = 0.35f)
            }
        }

    val contentColor: Color
        @Composable
        get() {
            val colorScheme = MaterialTheme.colorScheme
            val baseContainer = LocalContainerColor.current ?: colorScheme.surface
            val container = containerColor.compositeOver(baseContainer)
            val isLight = container.luminance() > 0.2f
            return if (isLight) {
                Color.Black.blend(colorScheme.onPrimaryContainer, 0.35f)
            } else {
                Color.White.blend(colorScheme.primary, 0.35f)
            }
        }
}

@Composable
fun IconShapeContainer(
    modifier: Modifier = Modifier,
    shape: Shape = SquircleShape(),
    iconSize: Dp = 24.dp,
    padding: Dp = 4.dp,
    containerColor: Color = IconShapeDefaults.containerColor,
    contentColor: Color = IconShapeDefaults.contentColor,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Box(
            modifier = modifier.container(
                shape = shape,
                color = containerColor,
                resultPadding = padding,
                autoShadowElevation = 0.dp,
                isStandaloneContainer = false,
                composeColorOnTopOfBackground = false,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.size(iconSize),
                contentAlignment = Alignment.Center,
            ) {
                content()
            }
        }
    }
}
