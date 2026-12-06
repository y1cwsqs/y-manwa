package com.liar.jmcomicplus.ui.startup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.proxy.ProxyDefaults
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 策略组（自动选择/故障转移等）的延迟标记：非真实服务器，不参与测速。 */
private const val GROUP_MARKER = -2

/**
 * 启动第二步「选择访问线路」：直连线路与内置代理分开两组，互不重复。
 * - 直连线路：7 条镜像域名，可直接选中并显示延迟；
 * - 内置代理：一行开关控制启用；启用后才展开代理节点列表，节点标题旁是「展示节点信息」开关。
 * 底部显示当前选择并「进入漫画」。
 */
@Composable
fun StartupLineScreen(
    onEnter: () -> Unit,
    sourceName: String = "",
) {
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val proxyState by ProxyController.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    val isDefaultSubscription = proxyState.subscriptionUrl.isBlank() ||
        proxyState.subscriptionUrl.trim() == ProxyDefaults.SUBSCRIPTION_URL
    var showSubscriptionDialog by remember { mutableStateOf(false) }
    var subscriptionDraft by remember { mutableStateOf("") }

    var directDelays by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var measuring by remember { mutableStateOf(false) }
    var entryHint by remember { mutableStateOf("") }

    suspend fun measureAll() {
        if (measuring) return
        measuring = true
        directDelays = ManwaApi.measureAllLines()
        if (proxyState.running) ProxyController.measureDelays()
        measuring = false
    }

    LaunchedEffect(Unit) {
        ManwaApi.configure(settings.manwaHost.ifBlank { null }, settings.manwaUseProxy)
        // 首帧渲染完成后再测速；之后停留在本页期间每 5 秒自动刷新一次延迟。
        delay(300)
        while (true) {
            measureAll()
            delay(5_000)
        }
    }

    // 默认线路：第一次进入线路页时自动选中「台湾家宽2-直连」并走代理，只执行一次。
    LaunchedEffect(proxyState.running, proxyState.nodes) {
        if (settings.proxyDefaultApplied) return@LaunchedEffect
        if (!proxyState.running || proxyState.nodes.isEmpty()) return@LaunchedEffect
        val preferred = proxyState.nodes.firstOrNull { it.name.contains("家宽2") } ?: return@LaunchedEffect
        ProxyController.selectNode(preferred.name)
        AppContainer.repository.updateSettings {
            it.copy(
                proxyEnabled = true,
                manwaUseProxy = true,
                proxySelectedNode = preferred.name,
                proxyDefaultApplied = true,
            )
        }
        ManwaApi.configure(null, true)
    }

    val hostLabel = ManwaApi.lines.firstOrNull { it.baseUrl == settings.manwaHost }?.label
    val activeNode = proxyState.selectedNode.ifBlank { settings.proxySelectedNode }
    val currentLabel = if (settings.manwaUseProxy) {
        "代理 · " + activeNode.ifBlank { "未选节点" } + if (!proxyState.running) "（未连接）" else ""
    } else {
        "直连 · " + (hostLabel ?: "自动轮换")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(horizontal = 16.dp),
    ) {
        // 顶部标题 + 重新测速
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "选择访问线路",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (sourceName.isNotBlank()) {
                    Text(
                        text = sourceName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(
                onClick = { scope.launch { measureAll() } },
                enabled = !measuring && !proxyState.measuring,
            ) {
                Text(if (measuring || proxyState.measuring) "测速中…" else "重新测速")
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(6.dp))

            // 直连线路：两列紧凑卡片网格（域名在上、延迟在下）
            Text(
                text = "直连线路",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            ManwaApi.lines.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { line ->
                        val index = ManwaApi.lines.indexOf(line)
                        // 直连线路的勾选记忆与代理选择互不影响：点代理节点不会清掉这里的勾选。
                        val selected = settings.manwaHost == line.baseUrl ||
                            (settings.manwaHost.isBlank() && index == 0)
                        val active = selected && !settings.manwaUseProxy
                        DirectLineCard(
                            label = line.label,
                            delay = directDelays[line.baseUrl],
                            selected = selected,
                            active = active,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                AppContainer.repository.updateSettings {
                                    it.copy(manwaHost = line.baseUrl, manwaUseProxy = false)
                                }
                                ManwaApi.configure(line.baseUrl, false)
                            },
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Spacer(Modifier.height(10.dp))

            // 内置代理：一行开关
            Text(
                text = "内置代理",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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

            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "订阅链接",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = if (isDefaultSubscription) {
                                "默认订阅（已隐藏）"
                            } else {
                                "已切换：" + shortenSubscription(proxyState.subscriptionUrl)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        onClick = {
                            subscriptionDraft =
                                if (isDefaultSubscription) "" else proxyState.subscriptionUrl
                            showSubscriptionDialog = true
                        },
                    ) {
                        Text("切换")
                    }
                    TextButton(
                        onClick = {
                            ProxyController.resetSubscription()
                            entryHint = "已恢复默认订阅，代理重启生效"
                        },
                        enabled = !isDefaultSubscription,
                    ) {
                        Text("重置")
                    }
                }
            }

            // 代理运行中即展示节点列表；选择直连不会影响代理开关
            if (proxyState.running && proxyState.nodes.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "代理节点",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "展示节点信息",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = settings.visualDelayEffect,
                        onCheckedChange = { on ->
                            AppContainer.repository.updateSettings {
                                it.copy(visualDelayEffect = on)
                            }
                        },
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    proxyState.nodes.forEach { node ->
                        val selectedNodeName = proxyState.selectedNode.ifBlank { settings.proxySelectedNode }
                        val selected = selectedNodeName == node.name
                        val active = selected && settings.manwaUseProxy
                        ProxyNodeRow(
                            title = node.name,
                            delay = if (node.isGroup) {
                                GROUP_MARKER
                            } else {
                                proxyState.delays[node.name]
                            },
                            showDelay = settings.visualDelayEffect,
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

            if (proxyState.error.isNotBlank()) {
                Text(
                    text = "代理启动失败：${proxyState.error}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        // 底部：当前选择 + 进入漫画
        Text(
            text = "当前：$currentLabel",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (entryHint.isNotBlank()) {
            Text(
                text = entryHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Button(
            onClick = {
                // 当前线路必须是可用的：代理未就绪或延迟超时都不放行，避免进去白屏打不开。
                val blocked = when {
                    settings.manwaUseProxy && !proxyState.running ->
                        "内置代理还没连上，等它启动完再进"
                    settings.manwaUseProxy && proxyState.delays[activeNode] == -1 &&
                        activeNode.isNotBlank() &&
                        !activeNode.contains("自动") && !activeNode.contains("故障") ->
                        "当前节点测速超时（红色），换一个节点再进"
                    !settings.manwaUseProxy && settings.manwaHost.isNotBlank() &&
                        directDelays[settings.manwaHost] == -1 ->
                        "这条直连线路超时（红色），换一条再进"
                    else -> ""
                }
                if (blocked.isNotBlank()) {
                    entryHint = blocked
                } else {
                    entryHint = ""
                    onEnter()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            Text("进入漫画")
        }
    }

    if (showSubscriptionDialog) {
        AlertDialog(
            onDismissRequest = { showSubscriptionDialog = false },
            title = { Text("切换订阅链接") },
            text = {
                Column {
                    OutlinedTextField(
                        value = subscriptionDraft,
                        onValueChange = { subscriptionDraft = it },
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
                        showSubscriptionDialog = false
                        val url = subscriptionDraft.trim()
                        if (url.isEmpty()) return@TextButton
                        if (url == ProxyDefaults.SUBSCRIPTION_URL) {
                            ProxyController.resetSubscription()
                            entryHint = "已是默认订阅，代理重启生效"
                        } else {
                            ProxyController.setSubscriptionUrl(url)
                            ProxyController.refreshSubscription(url)
                            entryHint = "订阅已切换，代理重启生效"
                        }
                    },
                ) {
                    Text("保存并重启")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubscriptionDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

private fun shortenSubscription(url: String): String {
    val trimmed = url.trim()
    return if (trimmed.length <= 32) trimmed else trimmed.take(32) + "…"
}

@Composable
private fun DirectLineCard(
    label: String,
    delay: Int?,
    selected: Boolean,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = if (active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = delayText(delay),
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    delayColor(delay)
                },
            )
        }
    }
}

@Composable
private fun ProxyNodeRow(
    title: String,
    delay: Int?,
    showDelay: Boolean,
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
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectDot(selected = selected)
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (showDelay) {
                Spacer(Modifier.width(8.dp))
                DelayBadge(delay)
            }
        }
    }
}

@Composable
private fun SelectDot(selected: Boolean) {
    val color = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }
    Box(
        modifier = Modifier.size(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val radius = size.minDimension / 2f
            drawCircle(
                color = color,
                radius = radius * 0.88f,
                style = Stroke(width = radius * 0.32f),
            )
            if (selected) {
                drawCircle(color = color, radius = radius * 0.46f)
            }
        }
    }
}

private fun delayText(delay: Int?): String = when {
    delay == null -> "测速中"
    delay == GROUP_MARKER -> "自动"
    delay < 0 -> "超时"
    else -> "${delay}ms"
}

@Composable
private fun delayColor(delay: Int?): Color = when {
    delay == null -> MaterialTheme.colorScheme.onSurfaceVariant
    delay == GROUP_MARKER -> MaterialTheme.colorScheme.onSurfaceVariant
    delay < 0 -> Color(0xFFF44336)
    delay <= 200 -> Color(0xFF4CAF50)
    delay <= 1500 -> Color(0xFFFFB300)
    else -> Color(0xFFF44336)
}

@Composable
private fun DelayBadge(delay: Int?) {
    Text(
        text = delayText(delay),
        style = MaterialTheme.typography.labelLarge,
        color = delayColor(delay),
    )
}

