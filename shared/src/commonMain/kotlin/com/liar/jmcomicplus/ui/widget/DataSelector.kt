package com.liar.jmcomicplus.ui.widget

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.theme.compositeOver
import com.liar.jmcomicplus.ui.widget.text.TitleItem
import kotlinx.coroutines.delay

@Composable
fun <T : Any> DataSelector(
    value: T,
    onValueChange: (T) -> Unit,
    entries: List<T>,
    title: String?,
    titleIcon: ImageVector?,
    itemContentText: @Composable (T) -> String,
    modifier: Modifier = Modifier.padding(horizontal = 8.dp),
    shape: Shape = ShapeDefaults.center,
    containerColor: Color = Color.Unspecified,
    selectedItemColor: Color = MaterialTheme.colorScheme.secondary,
    chipHeight: Dp = 36.dp,
    enabled: Boolean = true,
) {

    val resolvedContainerColor = containerColor.takeUnless { it == Color.Unspecified }
        ?: LocalContainerColor.current
        ?: MaterialTheme.colorScheme.surfaceContainerLow

    Column(
        modifier = modifier
            .container(
                shape = shape,
                color = containerColor,
                autoShadowElevation = 0.dp,
            )
            .alpha(animateFloatAsState(targetValue = if (enabled) 1f else 0.5f).value),
    ) {
        if (title != null) {
            Row(
                modifier = Modifier.padding(top = 12.dp, start = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TitleItem(
                    icon = titleIcon,
                    text = title,
                    modifier = Modifier.weight(1f, fill = false),
                    iconEndPadding = 8.dp,
                )
            }
        }
        val listState = rememberLazyListState()

        LaunchedEffect(value, entries, enabled) {
            if (!enabled) return@LaunchedEffect
            delay(300)
            val targetIndex = entries.indexOf(value).takeIf { it >= 0 } ?: 0
            if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
                listState.scrollToItem(targetIndex)
            }
        }

        val fadeEdges by remember {
            derivedStateOf {
                listState.canScrollBackward to listState.canScrollForward
            }
        }
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = chipHeight + 16.dp)
                .horizontalEdgeFade(
                    showStart = fadeEdges.first,
                    showEnd = fadeEdges.second,
                    containerColor = resolvedContainerColor,
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(entries) { item ->
                DataSelectorChip(
                    selected = item == value,
                    label = itemContentText(item),
                    selectedColor = selectedItemColor,
                    chipHeight = chipHeight,
                    onClick = { if (enabled) onValueChange(item) },
                )
            }
        }
    }
}

private fun Modifier.horizontalEdgeFade(
    showStart: Boolean,
    showEnd: Boolean,
    containerColor: Color,
    length: Dp = 16.dp,
): Modifier = drawWithContent {
    drawContent()
    if (!showStart && !showEnd) return@drawWithContent
    val fade = length.toPx()
    if (showStart) {
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(containerColor, Color.Transparent),
                startX = 0f,
                endX = fade,
            ),
        )
    }
    if (showEnd) {
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, containerColor),
                startX = size.width - fade,
                endX = size.width,
            ),
        )
    }
}

@Composable
private fun DataSelectorChip(
    selected: Boolean,
    label: String,
    selectedColor: Color,
    chipHeight: Dp,
    onClick: () -> Unit,
) {
    val chipShape = ShapeDefaults.small
    val pressedShape = ShapeDefaults.extraSmall
    val interactionSource = remember { MutableInteractionSource() }

    val resultShape = shapeByInteraction(
        shape = chipShape,
        pressedShape = pressedShape,
        interactionSource = interactionSource,
    )

    val chipColor by animateColorAsState(
        targetValue = if (selected) selectedColor else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "chipColor",
    )
    val chipContentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.contentColorFor(selectedColor)
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        label = "chipContentColor",
    )

    val borderColor = if (selected) {
        selectedColor.copy(alpha = 0.9f).compositeOver(Color.Black)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = chipHeight, minHeight = chipHeight)
            .height(chipHeight)

            .container(
                shape = resultShape,
                color = chipColor,
                autoShadowElevation = 0.dp,
                borderColor = borderColor,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides chipContentColor) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = chipContentColor,
            )
        }
    }
}
