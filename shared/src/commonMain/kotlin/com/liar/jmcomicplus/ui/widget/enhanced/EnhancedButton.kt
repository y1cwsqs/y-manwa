package com.liar.jmcomicplus.ui.widget.enhanced

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.LocalSettingsState
import com.liar.jmcomicplus.ui.widget.modifier.materialShadow
import com.liar.jmcomicplus.ui.widget.modifier.shapeByInteraction
import com.liar.jmcomicplus.ui.widget.shape.AutoCircleShape
import com.liar.jmcomicplus.ui.widget.theme.mixedContainer
import com.liar.jmcomicplus.ui.widget.theme.onMixedContainer
import com.liar.jmcomicplus.ui.widget.theme.outlineVariant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val DisabledAlpha = 0.38f

@Composable
fun EnhancedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = contentColor(containerColor),
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant(onTopOf = containerColor),
    shape: Shape = AutoCircleShape(),
    pressedShape: Shape = ButtonDefaults.pressedShape,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    isShadowClip: Boolean = containerColor.alpha != 1f,
    content: @Composable RowScope.() -> Unit,
) {
    val settingsState = LocalSettingsState.current
    val focus = LocalFocusManager.current

    CompositionLocalProvider(
        LocalMinimumInteractiveComponentSize provides Dp.Unspecified,
    ) {
        Box {
            if (onLongClick != null) {
                val viewConfiguration = LocalViewConfiguration.current

                LaunchedEffect(interactionSource) {
                    var isLongClick = false

                    interactionSource.interactions.collectLatest { interaction ->
                        when (interaction) {
                            is PressInteraction.Press -> {
                                isLongClick = false
                                delay(viewConfiguration.longPressTimeoutMillis)
                                isLongClick = true
                                onLongClick()
                                focus.clearFocus()
                            }

                            is PressInteraction.Release -> {
                                if (!isLongClick) {
                                    onClick()
                                    focus.clearFocus()
                                }
                            }

                            is PressInteraction.Cancel -> {
                                isLongClick = false
                            }
                        }
                    }
                }
            }

            val animatedShape = shapeByInteraction(
                shape = shape,
                pressedShape = pressedShape,
                interactionSource = interactionSource,
            )

            OutlinedButton(
                onClick = {
                    if (onLongClick == null) {
                        onClick()
                        focus.clearFocus()
                    }
                },
                modifier = modifier.materialShadow(
                    shape = animatedShape,
                    elevation = animateDpAsState(
                        if (settingsState.borderWidth > 0.dp || !enabled) 0.dp else 0.5.dp,
                    ).value,
                    enabled = LocalSettingsState.current.drawButtonShadows,
                    isClipped = isShadowClip,
                ),
                shape = animatedShape,
                colors = ButtonDefaults.buttonColors(
                    contentColor = animateColorAsState(
                        if (enabled) {
                            contentColor
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = DisabledAlpha)
                        },
                    ).value,
                    containerColor = animateColorAsState(
                        if (enabled) {
                            containerColor
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        },
                    ).value,
                ),
                enabled = true,
                border = BorderStroke(
                    width = animateDpAsState(
                        if (!enabled) 0.dp else settingsState.borderWidth,
                    ).value,
                    color = borderColor,
                ),
                contentPadding = contentPadding,
                interactionSource = interactionSource,
                content = content,
            )

            if (!enabled) {
                Surface(color = Color.Transparent, modifier = Modifier.matchParentSize()) {}
            }
        }
    }
}

@Composable
private fun contentColor(
    backgroundColor: Color,
): Color = MaterialTheme.colorScheme.contentColorFor(backgroundColor).takeOrElse {
    if (backgroundColor == MaterialTheme.colorScheme.mixedContainer) {
        MaterialTheme.colorScheme.onMixedContainer
    } else {
        LocalContentColor.current
    }
}
