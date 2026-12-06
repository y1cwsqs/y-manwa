package com.liar.jmcomicplus.ui.manwa

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.ManwaCoverRate
import com.liar.jmcomicplus.data.model.ManwaPagerMode
import com.liar.jmcomicplus.data.model.ManwaViewMode
import com.liar.jmcomicplus.di.AppContainer

/** 漫蛙首页布局设置弹窗：展现形式 / 分页模式 / 封面比例 / 每行漫画数。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManwaLayoutSettingsSheet(
    settings: AppSettings,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("首页布局", style = MaterialTheme.typography.titleMedium)

            SettingChips(
                title = "展现形式",
                options = ManwaViewMode.entries.map { it to it.label },
                selected = settings.manwaViewMode,
                onSelect = { v -> AppContainer.repository.updateSettings { it.copy(manwaViewMode = v) } },
            )

            SettingChips(
                title = "分页模式",
                options = ManwaPagerMode.entries.map { it to it.label },
                selected = settings.manwaPagerMode,
                onSelect = { v -> AppContainer.repository.updateSettings { it.copy(manwaPagerMode = v) } },
            )

            SettingChips(
                title = "封面比例",
                options = ManwaCoverRate.entries.map { it to it.label },
                selected = settings.manwaCoverRate,
                onSelect = { v -> AppContainer.repository.updateSettings { it.copy(manwaCoverRate = v) } },
            )

            Column {
                Text(
                    text = "每行漫画数",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (1..10).forEach { n ->
                        FilterChip(
                            selected = settings.manwaColumnCount == n,
                            onClick = {
                                AppContainer.repository.updateSettings { it.copy(manwaColumnCount = n) }
                            },
                            label = { Text("$n") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> SettingChips(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (value, label) ->
                FilterChip(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    label = { Text(label) },
                )
            }
        }
    }
}
