package com.liar.jmcomicplus.ui.widget.preferences

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.IconShapeContainer
import com.liar.jmcomicplus.ui.widget.LocalContainerColor
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.widget.container
import com.liar.jmcomicplus.ui.widget.shapeByInteraction

@Composable
fun PreferenceItem(
    onClick: (() -> Unit)?,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    startIcon: ImageVector? = null,
    endContent: (@Composable () -> Unit)? = null,
    containerColor: Color = Color.Unspecified,
    contentColor: Color? = null,
    shape: Shape = ShapeDefaults.center,
    pressedShape: Shape = ShapeDefaults.pressed,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp),
    autoShadowElevation: Dp = 1.dp,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },

    composeColorOnTopOfBackground: Boolean = true,
) {
    val animatedShape = shapeByInteraction(
        shape = shape,
        pressedShape = pressedShape,
        interactionSource = interactionSource
    )

    val resolvedContainerColor = containerColor.takeUnless { it == Color.Unspecified }
        ?: LocalContainerColor.current
        ?: MaterialTheme.colorScheme.surfaceContainerLow

    val internalColor = contentColor ?: contentColorFor(
        backgroundColor = containerColor.takeUnless { it == Color.Unspecified } ?: resolvedContainerColor,
    )

    CompositionLocalProvider(
        LocalContentColor provides internalColor,
        LocalContainerColor provides resolvedContainerColor
    ) {
        Column(
            modifier = modifier
                .container(
                    shape = animatedShape,
                    color = containerColor,
                    resultPadding = 0.dp,
                    autoShadowElevation = autoShadowElevation,
                    composeColorOnTopOfBackground = composeColorOnTopOfBackground
                )
                .alpha(if (enabled) 1f else 0.5f)
        ) {
            Row(
                modifier = Modifier
                    .then(
                        onClick?.let {
                            if (enabled) {
                                Modifier.clickable(
                                    interactionSource = interactionSource,
                                    indication = LocalIndication.current,
                                    onClick = it
                                )
                            } else Modifier
                        } ?: Modifier
                    )
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (startIcon != null) {
                    IconShapeContainer(
                        content = {
                            Icon(
                                imageVector = startIcon,
                                contentDescription = null
                            )
                        },
                        modifier = Modifier.padding(end = 16.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 16.dp)
                ) {
                    AnimatedContent(
                        targetState = title,
                        transitionSpec = { fadeIn() togetherWith fadeOut() }
                    ) { animatedTitle ->
                        Text(
                            text = animatedTitle,
                            style = PreferenceDefaults.TitleFontStyle,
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
                                style = PreferenceDefaults.SubtitleFontStyle,
                                color = LocalContentColor.current.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
                endContent?.invoke()
            }
        }
    }
}
