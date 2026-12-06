package com.liar.jmcomicplus.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.common_cancel
import com.liar.jmcomicplus.generated.resources.common_done
import com.liar.jmcomicplus.generated.resources.settings_proxy
import com.liar.jmcomicplus.generated.resources.settings_proxy_delay_format
import com.liar.jmcomicplus.generated.resources.settings_proxy_failed
import com.liar.jmcomicplus.generated.resources.settings_proxy_measure
import com.liar.jmcomicplus.generated.resources.settings_proxy_measuring
import com.liar.jmcomicplus.generated.resources.settings_proxy_node
import com.liar.jmcomicplus.generated.resources.settings_proxy_node_current_delay
import com.liar.jmcomicplus.generated.resources.settings_proxy_node_current_timeout
import com.liar.jmcomicplus.generated.resources.settings_proxy_node_empty
import com.liar.jmcomicplus.generated.resources.settings_proxy_node_none
import com.liar.jmcomicplus.generated.resources.settings_proxy_running
import com.liar.jmcomicplus.generated.resources.settings_proxy_save
import com.liar.jmcomicplus.generated.resources.settings_proxy_starting
import com.liar.jmcomicplus.generated.resources.settings_proxy_stopped
import com.liar.jmcomicplus.generated.resources.settings_proxy_subscription
import com.liar.jmcomicplus.generated.resources.settings_proxy_subscription_hint
import com.liar.jmcomicplus.generated.resources.settings_proxy_switch
import com.liar.jmcomicplus.generated.resources.settings_proxy_switch_hint
import com.liar.jmcomicplus.generated.resources.settings_proxy_timeout
import com.liar.jmcomicplus.generated.resources.settings_proxy_unsupported
import com.liar.jmcomicplus.generated.resources.settings_proxy_update
import com.liar.jmcomicplus.generated.resources.settings_proxy_update_hint
import com.liar.jmcomicplus.generated.resources.settings_proxy_url_placeholder
import com.liar.jmcomicplus.generated.resources.settings_proxy_url_title
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.proxy.ProxyDefaults
import com.liar.jmcomicplus.proxy.ProxyUiState
import com.liar.jmcomicplus.ui.widget.enhanced.EnhancedModalBottomSheet
import com.liar.jmcomicplus.ui.widget.other.LocalToastHost
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceItem
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceRowSwitch
import com.liar.jmcomicplus.ui.widget.text.TitleItem
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun ColumnScope.EmbeddedProxyItems(
    containerColor: Color,
    shape: @Composable (index: Int, size: Int) -> Shape,
) {
    val state by ProxyController.state.collectAsStateWithLifecycle()
    val toastHost = LocalToastHost.current
    val scope = rememberCoroutineScope()

    val isDefaultSubscription = state.subscriptionUrl.isBlank() ||
        state.subscriptionUrl.trim() == ProxyDefaults.SUBSCRIPTION_URL

    var showUrlDialog by rememberSaveable { mutableStateOf(false) }
    var showNodeSheet by rememberSaveable { mutableStateOf(false) }
    var urlDraft by rememberSaveable { mutableStateOf("") }

    PreferenceRowSwitch(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_proxy_switch),
        subtitle = proxyStatusText(state),
        startIcon = Icons.Outlined.SettingsEthernet,
        shape = shape(0, 4),
        containerColor = containerColor,
        checked = state.enabled,
        enabled = state.supported && !state.busy,
        onCheckedChange = ProxyController::setEnabled,
    )

    PreferenceItem(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_proxy_subscription),
        subtitle = if (isDefaultSubscription) {
            "默认订阅（已隐藏）"
        } else {
            "已切换：" + shortenUrl(state.subscriptionUrl)
        },
        startIcon = Icons.Outlined.Link,
        shape = shape(1, 4),
        containerColor = containerColor,
        enabled = state.supported,
        endContent = {
            TextButton(
                onClick = {
                    ProxyController.resetSubscription()
                    scope.launch { toastHost.showToast("已恢复默认订阅，代理重启生效") }
                },
                enabled = state.supported && !isDefaultSubscription,
            ) {
                Text("重置订阅")
            }
        },
        onClick = {
            urlDraft = if (isDefaultSubscription) "" else state.subscriptionUrl
            showUrlDialog = true
        },
    )

    PreferenceItem(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_proxy_node),
        subtitle = when {
            state.selectedNode.isBlank() -> stringResource(Res.string.settings_proxy_node_none)
            state.delays[state.selectedNode] == null -> state.selectedNode
            (state.delays[state.selectedNode] ?: 0) < 0 ->
                stringResource(Res.string.settings_proxy_node_current_timeout, state.selectedNode)
            else -> stringResource(
                Res.string.settings_proxy_node_current_delay,
                state.selectedNode,
                state.delays[state.selectedNode] ?: 0,
            )
        },
        startIcon = Icons.Outlined.SwapVert,
        shape = shape(2, 4),
        containerColor = containerColor,
        enabled = state.supported && state.running && state.nodes.isNotEmpty(),
        onClick = { showNodeSheet = true },
    )

    PreferenceItem(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_proxy_update),
        subtitle = stringResource(Res.string.settings_proxy_update_hint),
        startIcon = Icons.Outlined.Refresh,
        shape = shape(3, 4),
        containerColor = containerColor,
        enabled = state.supported && !state.busy,
        onClick = { ProxyController.refreshSubscription(state.subscriptionUrl) },
    )

    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            title = { Text("切换订阅链接") },
            text = {
                Column {
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false,
                        maxLines = 4,
                        label = { Text("新的订阅链接") },
                        placeholder = { Text("粘贴 Clash 订阅链接，默认订阅不会显示在这里") },
                    )
                    Text(
                        text = "保存后会自动重启代理生效；默认订阅保持隐藏。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUrlDialog = false
                        val url = urlDraft.trim()
                        if (url.isEmpty()) return@TextButton
                        if (url == ProxyDefaults.SUBSCRIPTION_URL) {
                            ProxyController.resetSubscription()
                            scope.launch { toastHost.showToast("已是默认订阅，代理重启生效") }
                        } else {
                            ProxyController.setSubscriptionUrl(url)
                            ProxyController.refreshSubscription(url)
                            scope.launch { toastHost.showToast("订阅已切换，代理重启生效") }
                        }
                    },
                ) {
                    Text("保存并重启")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) {
                    Text(stringResource(Res.string.common_cancel))
                }
            },
        )
    }

    LaunchedEffect(showNodeSheet) {
        if (showNodeSheet && state.running && state.delays.isEmpty() && !state.measuring) {
            ProxyController.measureDelays()
        }
    }

    EnhancedModalBottomSheet(
        visible = showNodeSheet,
        onDismiss = { showNodeSheet = it },
        title = {
            TitleItem(
                text = stringResource(Res.string.settings_proxy),
                icon = Icons.Outlined.SwapVert,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { ProxyController.measureDelays() },
                enabled = state.running && !state.measuring,
            ) {
                Text(
                    if (state.measuring) {
                        stringResource(Res.string.settings_proxy_measuring)
                    } else {
                        stringResource(Res.string.settings_proxy_measure)
                    },
                )
            }
            TextButton(onClick = { showNodeSheet = false }) {
                Text(stringResource(Res.string.common_done))
            }
        },
    ) {
        val nodes = state.nodes
        if (nodes.isEmpty()) {
            Text(
                text = stringResource(Res.string.settings_proxy_node_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                contentPadding = PaddingValues(8.dp),
            ) {
                items(nodes, key = { it.name }) { node ->
                    PreferenceItem(
                        title = node.name,
                        endContent = {
                            val delay = state.delays[node.name]
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (delay != null) {
                                    Text(
                                        text = if (delay < 0) {
                                            stringResource(Res.string.settings_proxy_timeout)
                                        } else {
                                            stringResource(
                                                Res.string.settings_proxy_delay_format,
                                                delay,
                                            )
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            delay < 0 -> MaterialTheme.colorScheme.error
                                            delay <= 300 -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                    Spacer(Modifier.width(10.dp))
                                } else if (state.measuring) {
                                    Text(
                                        text = "…",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                }
                                if (node.name == state.selectedNode) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        },
                        onClick = {
                            ProxyController.selectNode(node.name)
                            showNodeSheet = false
                        },
                    )
                }
            }
        }
    }
}

private fun shortenUrl(url: String): String {
    val trimmed = url.trim()
    if (trimmed.length <= 34) return trimmed
    return trimmed.take(34) + "…"
}

@Composable
private fun proxyStatusText(state: ProxyUiState): String = when {
    !state.supported -> stringResource(Res.string.settings_proxy_unsupported)
    state.busy -> stringResource(Res.string.settings_proxy_starting)
    state.error.isNotBlank() -> stringResource(Res.string.settings_proxy_failed, state.error)
    state.running -> stringResource(Res.string.settings_proxy_running, state.nodes.size, state.port)
    state.enabled -> stringResource(Res.string.settings_proxy_stopped)
    else -> stringResource(Res.string.settings_proxy_switch_hint)
}
