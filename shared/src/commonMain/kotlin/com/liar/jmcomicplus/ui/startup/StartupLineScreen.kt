package com.liar.jmcomicplus.ui.startup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.proxy.ProxyDefaults
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor
import kotlinx.coroutines.launch

/** First Android launch step: user choice, confirmed core selection, then a real HTTPS check. */
@Composable
internal fun StartupLineScreen(onEnter: () -> Unit, onEnterBaozi: () -> Unit) {
    val proxy by ProxyController.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf("") }
    var showSubscription by remember { mutableStateOf(false) }
    var subscription by remember { mutableStateOf("") }
    val defaultSubscription = proxy.subscriptionUrl.isBlank() || proxy.subscriptionUrl.trim() == ProxyDefaults.SUBSCRIPTION_URL
    val orderedNodes = remember(proxy.nodes, proxy.delays) {
        startupNodes(proxy.nodes, proxy.delays)
    }
    val listState = rememberLazyListState()
    val completedTests = proxy.completedDelayTests
    var scrolledAfterTest by remember { mutableLongStateOf(completedTests) }
    LaunchedEffect(completedTests, orderedNodes.isNotEmpty()) {
        if (completedTests != scrolledAfterTest && orderedNodes.isNotEmpty()) {
            // Override key-based position retention after the test has reordered the rows.
            listState.requestScrollToItem(0)
            scrolledAfterTest = completedTests
        }
    }
    val recommended = orderedNodes.firstOrNull { (proxy.delays[it.name] ?: 0) > 0 }?.name
    val ready = proxy.running && !proxy.busy && proxy.port in 1..65535
    val selected = chosen?.takeIf { name -> orderedNodes.any { it.name == name } }

    Column(
        modifier = Modifier.fillMaxSize().background(wallpaperPageColor(MaterialTheme.colorScheme.background))
            .safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("先选代理节点", style = MaterialTheme.typography.headlineSmall)
        Text("使用代理的漫画源须先验证节点；包子漫画可以直接进入。",
            style = MaterialTheme.typography.bodyMedium)

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    proxy.busy -> "正在加载订阅和启动代理…"
                    ready && proxy.measuring -> "正在测速 · 可以先选节点"
                    ready -> "${orderedNodes.size} 个可选节点"
                    proxy.error.isNotBlank() -> "代理未连接"
                    else -> "正在连接内置代理…"
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (ready) {
                TextButton(enabled = !checking && !proxy.measuring, onClick = ProxyController::measureDelays) { Text("重新测速") }
            } else if (!proxy.busy) {
                TextButton(enabled = !checking, onClick = { hint = ""; ProxyController.setEnabled(true) }) { Text("重试连接") }
            }
        }

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(orderedNodes, key = { it.name }) { node ->
                val checked = node.name == selected
                val delay = proxy.delays[node.name]
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().selectable(
                        selected = checked, enabled = ready && !checking, role = Role.RadioButton,
                        onClick = { chosen = node.name; hint = "" },
                    ),
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = checked, onClick = null, modifier = Modifier.padding(end = 10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(node.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val label = when (node.name) {
                                recommended -> "实测延迟最低"
                                proxy.selectedNode -> "上次连接节点"
                                else -> ""
                            }
                            if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            when {
                                delay == null -> if (proxy.measuring) "测速中" else "未测速"
                                delay <= 0 -> "测速超时"
                                else -> "${delay} ms"
                            },
                            modifier = Modifier.padding(start = 8.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (delay != null && delay <= 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        val error = hint.ifBlank { proxy.error }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        else if (ready && orderedNodes.isEmpty()) Text("当前订阅没有可显示的节点，请切换订阅。", style = MaterialTheme.typography.bodySmall)
        else if (selected == null) Text("请选择一个节点。", style = MaterialTheme.typography.bodySmall)

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (defaultSubscription) "默认订阅" else "自定义订阅", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(enabled = !checking && !proxy.busy, onClick = { subscription = ""; showSubscription = true }) { Text("切换订阅") }
            if (!defaultSubscription) {
                TextButton(enabled = !checking && !proxy.busy, onClick = {
                    chosen = null; hint = ""; ProxyController.resetSubscription()
                }) { Text("恢复默认") }
            }
        }

        Button(enabled = ready && selected != null && !checking, modifier = Modifier.fillMaxWidth(), onClick = {
            val name = selected ?: return@Button
            if (checking) return@Button
            checking = true
            hint = ""
            scope.launch {
                try {
                    if (!ProxyController.activateNode(name)) {
                        hint = "内核未能应用这个节点，请重试或换一个节点。"
                    } else if (verifyStartupProxy(name)) {
                        onEnter()
                    } else {
                        hint = "所选节点未通过 HTTPS 检测，请换一个低延迟节点再试。"
                    }
                } finally {
                    checking = false
                }
            }
        }) { Text(if (checking) "正在应用节点并验证连接…" else "确认节点，选择漫画源") }
        TextButton(onClick = onEnterBaozi, modifier = Modifier.fillMaxWidth()) { Text("直连进入包子漫画") }
    }

    if (showSubscription) {
        AlertDialog(
            onDismissRequest = { showSubscription = false },
            title = { Text("切换 Clash 订阅") },
            text = {
                OutlinedTextField(
                    value = subscription, onValueChange = { subscription = it }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("粘贴新订阅地址") }, modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(enabled = subscription.isNotBlank(), onClick = {
                    val url = subscription.trim()
                    showSubscription = false
                    subscription = ""
                    chosen = null
                    hint = ""
                    ProxyController.refreshSubscription(url)
                }) { Text("验证并保存") }
            },
            dismissButton = { TextButton(onClick = { showSubscription = false }) { Text("取消") } },
        )
    }
}
