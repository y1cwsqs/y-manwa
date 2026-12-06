package com.liar.jmcomicplus.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController
import kotlinx.coroutines.delay

/** 策略组（自动选择/故障转移等）的延迟标记：非真实服务器，不参与测速。 */
private const val GROUP_MARKER = -2

/**
 * 左侧抽屉：漫蛙线路切换。
 * - 直连线路：6 条镜像域名，点选切换并显示延迟；
 * - 内置代理：开关控制是否走代理，运行中可展开节点列表并点选节点。
 * 测速随抽屉打开自动进行，每 5 秒刷新，关闭即停。
 */
@Composable
fun SourceDrawer(
    onClose: () -> Unit,
) {
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val proxyState by ProxyController.state.collectAsStateWithLifecycle()

    var directDelays by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var measuring by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            if (!measuring && !proxyState.measuring) {
                measuring = true
                directDelays = ManwaApi.measureAllLines()
                if (proxyState.running) ProxyController.measureDelays()
                measuring = false
            }
            delay(5_000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(296.dp)
            .padding(16.dp),
    ) {
        // 标题 + 重新测速
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "漫蛙线路",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { measuring = true },
                enabled = !measuring && !proxyState.measuring,
            ) {
                Text(if (measuring || proxyState.measuring) "测速中" else "重测")
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(6.dp))

            // 直连线路
            Text(
                text = "直连线路",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            ManwaApi.lines.forEach { line ->
                val selected = settings.manwaHost == line.baseUrl
                val active = selected && !settings.manwaUseProxy
                LineRow(
                    label = line.label,
                    delay = directDelays[line.baseUrl],
                    selected = selected,
                    active = active,
                    onClick = {
                        AppContainer.repository.updateSettings {
                            it.copy(manwaHost = line.baseUrl, manwaUseProxy = false)
                        }
                        ManwaApi.configure(line.baseUrl, false)
                    },
                )
                Spacer(Modifier.height(6.dp))
            }

            Spacer(Modifier.height(8.dp))

            // 内置代理开关
            Text(
                text = "内置代理",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "启用内置代理",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = when {
                                proxyState.running -> "运行中 · ${proxyState.nodes.size} 个节点"
                                proxyState.busy -> "启动中…"
                                proxyState.error.isNotBlank() -> "启动失败"
                                else -> "关闭"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = proxyState.running,
                        onCheckedChange = { on ->
                            if (on) {
                                ProxyController.setEnabled(true)
                                AppContainer.repository.updateSettings {
                                    it.copy(proxyEnabled = true, manwaUseProxy = true)
                                }
                                ManwaApi.configure(null, true)
                            } else {
                                ProxyController.setEnabled(false)
                                AppContainer.repository.updateSettings {
                                    it.copy(proxyEnabled = false, manwaUseProxy = false)
                                }
                                ManwaApi.configure(settings.manwaHost.ifBlank { null }, false)
                            }
                        },
                    )
                }
            }

            // 代理节点列表（运行中才显示）
            if (proxyState.running && proxyState.nodes.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "代理节点",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                val selectedNodeName = proxyState.selectedNode.ifBlank { settings.proxySelectedNode }
                proxyState.nodes.forEach { node ->
                    val selected = selectedNodeName == node.name
                    val active = selected && settings.manwaUseProxy
                    NodeRow(
                        title = node.name,
                        delay = if (node.isGroup) GROUP_MARKER else proxyState.delays[node.name],
                        selected = selected,
                        active = active,
                        onClick = {
                            ProxyController.selectNode(node.name)
                            AppContainer.repository.updateSettings {
                                it.copy(
                                    manwaUseProxy = true,
                                    proxyEnabled = true,
                                    proxySelectedNode = node.name,
                                )
                            }
                            ManwaApi.configure(null, true)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LineRow(
    label: String,
    delay: Int?,
    selected: Boolean,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = delayText(delay),
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    delayColor(delay)
                },
            )
            if (selected) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "当前线路",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(18.dp),
                )
            }
        }
    }
}

@Composable
private fun NodeRow(
    title: String,
    delay: Int?,
    selected: Boolean,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = delayText(delay),
                style = MaterialTheme.typography.labelLarge,
                color = delayColor(delay),
            )
        }
    }
}

private fun delayText(delay: Int?): String = when {
    delay == null -> "…"
    delay == GROUP_MARKER -> "自动"
    delay < 0 -> "超时"
    else -> "${delay}ms"
}

@Composable
private fun delayColor(delay: Int?): Color = when {
    delay == null -> MaterialTheme.colorScheme.onSurfaceVariant
    delay == GROUP_MARKER -> MaterialTheme.colorScheme.onSurfaceVariant
    delay < 0 -> Color(0xFF9E9E9E)
    delay < 500 -> Color(0xFF34C759)
    delay <= 1000 -> Color(0xFFFF9500)
    else -> Color(0xFFFF3B30)
}
