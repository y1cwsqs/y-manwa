package com.liar.jmcomicplus.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.chapter_order_ascending
import com.liar.jmcomicplus.generated.resources.chapter_order_descending
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ChapterOrderButton(descending: Boolean, onToggle: () -> Unit) {
    TextButton(onClick = onToggle) {
        Icon(
            imageVector = if (descending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(stringResource(if (descending) Res.string.chapter_order_descending else Res.string.chapter_order_ascending))
    }
}
