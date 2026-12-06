package com.liar.jmcomicplus.ui.widget.other

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.expandable_expand
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.widget.container
import com.liar.jmcomicplus.ui.widget.shapeByInteraction

@Composable
fun ExpandableItem(
    modifier: Modifier = Modifier,
    visibleContent: @Composable RowScope.(Boolean) -> Unit,
    expandableContent: @Composable ColumnScope.(Boolean) -> Unit,
    initialState: Boolean = false,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    shape: Shape = ShapeDefaults.large,
    pressedShape: Shape = ShapeDefaults.pressed,
    color: Color = Color.Unspecified,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    canExpand: Boolean = true,
    onClick: () -> Unit = {},
) {
    val animatedShape = shapeByInteraction(
        shape = shape,
        pressedShape = pressedShape,
        interactionSource = interactionSource
    )

    Column(
        modifier = modifier.container(
            color = color,
            resultPadding = 0.dp,
            shape = animatedShape
        )
    ) {
        var expanded by rememberSaveable(initialState) { mutableStateOf(initialState) }
        val rotation by animateFloatAsState(if (expanded) 180f else 0f)

        Row(
            modifier = Modifier
                .clip(animatedShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current
                ) {
                    if (canExpand) {
                        expanded = !expanded
                    }
                    onClick()
                }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(Modifier.weight(1f)) {
                visibleContent(expanded)
            }
            if (canExpand) {
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(Res.string.expandable_expand),
                        modifier = Modifier.rotate(rotation)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(spec(500)) + expandVertically(spec(500)),
            exit = fadeOut(spec(700)) + shrinkVertically(spec(700))
        ) {
            Column(verticalArrangement = verticalArrangement) {
                Spacer(modifier = Modifier.height(8.dp))
                expandableContent(expanded)
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

private fun <T> spec(duration: Int): FiniteAnimationSpec<T> = tween(durationMillis = duration)
