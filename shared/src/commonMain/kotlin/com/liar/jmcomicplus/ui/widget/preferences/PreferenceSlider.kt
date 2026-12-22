package com.liar.jmcomicplus.ui.widget.preferences

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.IconShapeContainer
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.widget.container
import com.liar.jmcomicplus.ui.widget.sliders.FancySlider

@Composable
fun PreferenceSlider(
    modifier: Modifier = Modifier,
    value: Float,
    title: String,
    icon: ImageVector? = null,
    valueSuffix: String = "",
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
    enabled: Boolean = true,
    containerColor: Color = Color.Unspecified,
    shape: Shape = ShapeDefaults.default,
    valueLabel: String? = null,
) {
    val resolvedContainerColor = containerColor.takeUnless { it == Color.Unspecified }
        ?: MaterialTheme.colorScheme.surfaceContainerLow
    val internalColor = contentColorFor(backgroundColor = resolvedContainerColor)
    val valueText = valueLabel ?: (value.trimTrailingZero() + valueSuffix)

    CompositionLocalProvider(LocalContentColor provides internalColor) {
        Column(
            modifier = modifier
                .container(
                    shape = shape,
                    color = containerColor,
                    resultPadding = 4.dp,
                    autoShadowElevation = 1.dp
                )
                .alpha(if (enabled) 1f else 0.5f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                if (icon != null) {
                    IconShapeContainer(
                        content = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null
                            )
                        },
                        modifier = Modifier.padding(top = 8.dp, start = 12.dp)
                    )
                }
                Text(
                    text = title,
                    style = PreferenceDefaults.TitleFontStyle,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                AnimatedContent(
                    targetState = valueText,
                    transitionSpec = { fadeIn() togetherWith fadeOut() }
                ) { animatedText ->
                    Text(
                        text = animatedText,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        color = LocalContentColor.current.copy(alpha = 0.5f),
                        modifier = Modifier
                            .padding(top = 8.dp, end = 14.dp)
                            .container(
                                shape = ShapeDefaults.circle,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(0.25f),
                                resultPadding = 0.dp,
                                autoShadowElevation = 0.dp,
                                isStandaloneContainer = false
                            )
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
            FancySlider(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                valueRange = valueRange,
                steps = steps,
                containerColor = containerColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
            )
        }
    }
}

private fun Float.trimTrailingZero(): String =
    if (this % 1f == 0f) toInt().toString() else toString()
