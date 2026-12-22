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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.common_back
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.proxy.ProxyDefaults
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Verify an explicit node selection before entering the previously selected source. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun StartupLineScreen(sourceName: String, onBack: () -> Unit, onVerified: () -> Unit) {
    val proxy = ProxyController.state.collectAsStateWithLifecycle().value
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var chosen by remember(proxy.coreGeneration) { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var verificationJob by remember { mutableStateOf<Job?>(null) }
    var hint by remember { mutableStateOf("") }
    var showSubscription by remember { mutableStateOf(false) }
    var subscription by remember { mutableStateOf("") }
    val defaultSubscription = proxy.subscriptionUrl.isBlank() || proxy.subscriptionUrl.trim() == ProxyDefaults.SUBSCRIPTION_URL
    val canAddSubscription = defaultSubscription && !proxy.running && ProxyDefaults.SUBSCRIPTION_URL.isBlank()

    val goBack = {
        verificationJob?.cancel()
        onBack()
    }
    BackHandler(enabled = !showSubscription, onBack = goBack)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { verificationJob?.cancel() }
    var autoStartRequested by remember { mutableStateOf(false) }
    LaunchedEffect(proxy.enabled, proxy.running, proxy.busy, proxy.error) {
        val current = ProxyController.state.value
        if (!autoStartRequested && current.supported && !current.enabled && !current.running &&
            !current.busy && current.error.isBlank()
        ) {
            autoStartRequested = true
            ProxyController.setEnabled(true)
        }
    }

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
    val ready = proxy.enabled && proxy.running && !proxy.busy && proxy.port in 1..65535
    val selected = chosen?.takeIf { name -> orderedNodes.any { it.name == name } }

    Column(
        modifier = Modifier.fillMaxSize().background(wallpaperPageColor(colors.background))
            .safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = goBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
            }
            Text("选择代理节点", style = MaterialTheme.typography.headlineSmall)
        }
        if (!proxy.supported) {
            Text(
                "$sourceName 需要内置代理，但当前版本或设备没有可用的代理内核。请返回选择其他漫画源。",
                color = colors.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            return@Column
        }
        Text("验证节点连接后进入 $sourceName。", style = MaterialTheme.typography.bodyMedium)

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    proxy.busy -> "正在处理代理订阅或启动内核…"
                    ready && proxy.measuring -> "正在测速 · 可以先选节点"
                    ready -> "${orderedNodes.size} 个可选节点"
                    proxy.error.isNotBlank() -> "代理未连接"
                    proxy.subscriptionUrl.isBlank() && ProxyDefaults.SUBSCRIPTION_URL.isBlank() -> "代理未启动 · 可添加自己的 Clash 订阅"
                    else -> "代理未连接"
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (ready) {
                TextButton(enabled = !checking && !proxy.measuring, onClick = ProxyController::measureDelays) { Text("重新测速") }
            } else if (!proxy.busy) {
                TextButton(enabled = !checking, onClick = { hint = ""; ProxyController.setEnabled(true) }) {
                    Text(if (proxy.enabled || proxy.error.isNotBlank()) "重试连接" else "启动代理")
                }
            }
        }

        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(orderedNodes, key = { it.name }) { node ->
                val checked = node.name == selected
                val delay = proxy.delays[node.name]
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (checked) colors.primaryContainer else colors.surfaceContainerLow,
                    contentColor = if (checked) colors.onPrimaryContainer else colors.onSurface,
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
                            color = if (delay != null && delay <= 0) colors.error else colors.primary,
                        )
                    }
                }
            }
        }

        val error = hint.ifBlank { proxy.error }
        if (error.isNotBlank()) Text(error, color = colors.error, style = MaterialTheme.typography.bodySmall)
        else if (ready && orderedNodes.isEmpty()) Text("当前订阅没有可显示的节点，请切换订阅。", style = MaterialTheme.typography.bodySmall)
        else if (ready && selected == null) Text("请选择一个节点。", style = MaterialTheme.typography.bodySmall)

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    !defaultSubscription -> "自定义订阅"
                    proxy.running || ProxyDefaults.SUBSCRIPTION_URL.isNotBlank() -> "默认订阅"
                    else -> "未填写自定义订阅"
                },
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            )
            TextButton(enabled = !checking && !proxy.busy, onClick = { subscription = ""; showSubscription = true }) {
                Text(if (canAddSubscription) "添加订阅" else "切换订阅")
            }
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
            verificationJob = scope.launch {
                try {
                    if (ProxyController.state.value.coreGeneration != proxy.coreGeneration ||
                        !ProxyController.activateNode(name)
                    ) {
                        hint = "内核未能应用这个节点，请重试或换一个节点。"
                    } else {
                        val checked = verifyStartupProxy(name, proxy.coreGeneration)
                        currentCoroutineContext().ensureActive()
                        if (checked != null && ProxyController.state.value.hasSameActiveRoute(checked)) {
                            onVerified()
                        } else {
                            hint = "所选节点未通过 HTTPS 检测，请换一个低延迟节点再试。"
                        }
                    }
                } finally {
                    checking = false
                }
            }
        }) { Text(if (checking) "正在应用节点并验证连接…" else "验证节点并进入") }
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
