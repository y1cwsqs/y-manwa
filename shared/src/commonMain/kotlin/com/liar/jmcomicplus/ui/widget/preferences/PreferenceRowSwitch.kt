package com.liar.jmcomicplus.ui.widget.preferences

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.widget.container
import com.liar.jmcomicplus.ui.widget.theme.blend
import com.liar.jmcomicplus.ui.widget.theme.compositeOver

@Composable
fun PreferenceRowSwitch(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    startIcon: ImageVector? = null,
    containerColor: Color = Color.Unspecified,
    shape: Shape = ShapeDefaults.center,
    autoShadowElevation: Dp = 1.dp,
    additionalContent: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val rowContainerColor = if (containerColor == Color.Unspecified) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else containerColor
    PreferenceRow(
        modifier = modifier,
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        containerColor = containerColor,
        shape = shape,
        startIcon = startIcon,
        autoShadowElevation = autoShadowElevation,
        additionalContent = additionalContent,
        interactionSource = interactionSource,
        onClick = { onCheckedChange(!checked) },
        endContent = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                interactionSource = interactionSource,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .container(
                        shape = ShapeDefaults.circle,
                        color = Color.Transparent,
                        resultPadding = 0.dp,
                        borderColor = Color.Transparent,
                        autoShadowElevation = 0.dp,
                        isStandaloneContainer = false,
                    ),
                thumbContent = if (checked) {
                    {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else null,
                colors = SwitchDefaults.colors(
                    uncheckedBorderColor = MaterialTheme.colorScheme.outline.blend(
                        rowContainerColor,
                        0.3f,
                    ),
                    uncheckedThumbColor = MaterialTheme.colorScheme.outline.blend(
                        rowContainerColor,
                        0.3f,
                    ),
                    uncheckedTrackColor = rowContainerColor,
                    checkedIconColor = MaterialTheme.colorScheme.primary,
                    disabledUncheckedThumbColor = MaterialTheme.colorScheme.onSurface
                        .copy(alpha = 0.12f)
                        .compositeOver(MaterialTheme.colorScheme.surface),
                ),
            )
        },
    )
}
