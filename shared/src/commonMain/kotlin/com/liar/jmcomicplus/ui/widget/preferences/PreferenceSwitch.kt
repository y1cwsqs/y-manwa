package com.liar.jmcomicplus.ui.widget.preferences

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@Composable
fun PreferenceSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource,
    thumbContent: (@Composable () -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val trackHeight = 32.dp
    val thumbDiameter = 20.dp
    val thumbPadding = (trackHeight - thumbDiameter) / 2
    val trackWidth = 52.dp
    val travel = trackWidth - thumbDiameter - thumbPadding * 2

    val thumbOffset by animateDpAsState(
        targetValue = if (checked) travel else 0.dp,
        label = "preferenceSwitchThumb",
    )

    Box(
        modifier = modifier
            .size(width = trackWidth, height = trackHeight)
            .clip(RoundedCornerShape(trackHeight / 2))
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = { onCheckedChange(!checked) },
            )
            .background(
                color = if (checked) colorScheme.primary else colorScheme.surfaceContainerHighest,
            )
            .then(
                if (!checked) {
                    Modifier.border(
                        width = 2.dp,
                        color = colorScheme.outline,
                        shape = RoundedCornerShape(16.dp),
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = thumbPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .size(thumbDiameter)
                .graphicsLayer {
                    translationX = thumbOffset.toPx()
                }
                .clip(CircleShape)
                .background(if (checked) colorScheme.surface else colorScheme.outline),
            contentAlignment = Alignment.Center,
        ) {
            thumbContent?.invoke()
        }
    }
}
