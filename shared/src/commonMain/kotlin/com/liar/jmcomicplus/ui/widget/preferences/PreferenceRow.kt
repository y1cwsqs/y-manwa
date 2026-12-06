package com.liar.jmcomicplus.ui.widget.preferences

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.IconShapeContainer
import com.liar.jmcomicplus.ui.widget.LocalContainerColor
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.widget.container
import com.liar.jmcomicplus.ui.widget.shapeByInteraction

@Composable
fun PreferenceRow(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    containerColor: Color = Color.Unspecified,
    contentColor: Color? = null,
    shape: Shape = ShapeDefaults.center,
    pressedShape: Shape = ShapeDefaults.pressed,
    titleFontStyle: TextStyle = PreferenceDefaults.TitleFontStyle,
    subtitleFontStyle: TextStyle = PreferenceDefaults.SubtitleFontStyle,
    startIcon: ImageVector? = null,
    endContent: (@Composable () -> Unit)? = null,
    additionalContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)?,
    onDisabledClick: (() -> Unit)? = null,
    autoShadowElevation: Dp = 1.dp,
    drawContainer: Boolean = true,
    drawStartIconContainer: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val animatedShape = shapeByInteraction(
        shape = shape,
        pressedShape = pressedShape,
        interactionSource = interactionSource
    )

    val resolvedContainerColor = containerColor.takeUnless { it == Color.Unspecified }
        ?: LocalContainerColor.current
        ?: MaterialTheme.colorScheme.surfaceContainerLow
    val internalColor = contentColor ?: contentColorFor(backgroundColor = resolvedContainerColor)

    CompositionLocalProvider(
        LocalContentColor provides internalColor,
        LocalContainerColor provides resolvedContainerColor
    ) {
        val rowModifier = modifier
            .then(
                if (drawContainer) {
                    Modifier.container(
                        color = containerColor,
                        shape = animatedShape,
                        resultPadding = 0.dp,
                        autoShadowElevation = autoShadowElevation
                    )
                } else Modifier
            )
            .then(
                onClick?.let {
                    if (enabled) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = it
                        )
                    } else if (onDisabledClick != null) {
                        Modifier.clickable(onClick = onDisabledClick)
                    } else Modifier
                } ?: Modifier
            )
            .then(
                Modifier.padding(16.dp)
            )
            .then(
                if (enabled.not()) {
                    Modifier.alpha(animateFloatAsState(targetValue = 0.5f).value)
                } else Modifier
            )

        val rowContent: @Composable (Modifier) -> Unit = { modifier: Modifier ->
            Row(
                modifier = modifier,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (startIcon != null) {
                    if (drawStartIconContainer) {
                        IconShapeContainer(
                            content = {
                                Icon(
                                    imageVector = startIcon,
                                    contentDescription = null
                                )
                            },
                            modifier = Modifier.padding(end = 16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = startIcon,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 16.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = title,
                        transitionSpec = { fadeIn() togetherWith fadeOut() }
                    ) { animatedTitle ->
                        Text(
                            text = animatedTitle,
                            style = titleFontStyle,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    AnimatedContent(
                        targetState = subtitle,
                        transitionSpec = { fadeIn() togetherWith fadeOut() }
                    ) { animatedSubtitle ->
                        animatedSubtitle?.let {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = it,
                                style = subtitleFontStyle,
                                color = LocalContentColor.current.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                endContent?.invoke()
            }
        }

        if (additionalContent != null) {
            Column(modifier = rowModifier) {
                rowContent(Modifier)
                Column(modifier = Modifier.fillMaxWidth()) {
                    additionalContent()
                }
            }
        } else {
            rowContent(rowModifier)
        }
    }
}
