package com.liar.jmcomicplus.ui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.other.ExpandableItem
import com.liar.jmcomicplus.ui.widget.text.TitleItem
import com.liar.jmcomicplus.ui.widget.theme.blend

@Composable
fun SettingGroupItem(
    groupKey: Int,
    icon: ImageVector,
    text: String,
    initialState: Boolean = false,
    forceExpanded: Boolean = false,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .padding(2.dp),
    content: @Composable ColumnScope.(Boolean) -> Unit
) {
    val color = MaterialTheme.colorScheme.surfaceContainer.blend(
        MaterialTheme.colorScheme.surfaceContainerLowest,
        0.4f
    )

    ExpandableItem(
        modifier = modifier,
        visibleContent = {
            TitleItem(
                modifier = Modifier.padding(start = 8.dp),
                icon = icon,
                text = text
            )
        },
        color = color,
        initialState = forceExpanded || initialState,
        expandableContent = content
    )
}
