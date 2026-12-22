package com.liar.jmcomicplus.ui.sourcepicker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController

/** Test the real Manwa catalogue over the node the user already selected. Never switch it here. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineSelectSheet(
    onDismiss: () -> Unit,
    onConfirmed: (String) -> Unit,
    onChooseProxyNode: (() -> Unit)? = null,
) {
    val proxy = ProxyController.state.collectAsStateWithLifecycle().value
    val official = ManwaApi.lines.first()
    val useProxy = proxy.supported
    val ready = !useProxy || proxy.hasActiveRoute
    var attempt by remember { mutableStateOf(0) }
    var latency by remember(ready, proxy.coreGeneration, proxy.selectionRevision, attempt) { mutableStateOf<Int?>(null) }
    LaunchedEffect(ready, proxy.coreGeneration, proxy.selectionRevision, attempt) {
        if (ready) {
            val measured = ManwaApi.measureLine(official.baseUrl, useProxy = useProxy)
            if (!useProxy || ProxyController.state.value.hasSameRoute(proxy)) latency = measured
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("漫蛙线路", style = MaterialTheme.typography.titleLarge)
            Text(
                if (useProxy) "代理节点：${proxy.selectedNode.ifBlank { "尚未连接" }}" else "此平台没有内置代理，使用直连",
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
            )
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(official.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(when {
                        !ready -> "代理未就绪"
                        latency == null -> "正在检查漫画列表…"
                        (latency ?: -1) > 0 -> "${latency} ms"
                        else -> "列表暂不可用"
                    }, style = MaterialTheme.typography.bodySmall)
                }
            }
            val healthy = ready && (latency ?: 0) > 0
            Text(
                when {
                    !ready && proxy.busy -> "正在启动内置代理。"
                    !ready -> "请先连接代理节点。"
                    latency == null -> "正在通过当前线路读取官网列表，不会自动切换节点。"
                    healthy -> "已收到官网漫画列表。"
                    useProxy -> "当前节点未能读取官网列表。请重试，或返回换一个代理节点。"
                    else -> "直连无法读取官网列表，请检查系统网络后重试。"
                },
                color = if (latency != null && !healthy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Row(Modifier.fillMaxWidth()) {
                if (onChooseProxyNode != null) TextButton(onClick = onChooseProxyNode) { Text("返回选节点") }
                else if (!ready && !proxy.busy) TextButton(onClick = { ProxyController.setEnabled(true) }) { Text("连接内置代理") }
                TextButton(onClick = { attempt++ }, enabled = ready && latency != null) { Text("重新检查") }
            }
            Button(modifier = Modifier.fillMaxWidth(), enabled = healthy, onClick = {
                val current = ProxyController.state.value
                if (useProxy && !current.hasSameActiveRoute(proxy)) {
                    attempt++
                    return@Button
                }
                AppContainer.repository.updateSettings { it.copy(manwaHost = official.baseUrl, manwaUseProxy = useProxy) }
                ManwaApi.configure(official.baseUrl, useProxy)
                onConfirmed(official.baseUrl)
            }) { Text("进入漫蛙") }
        }
    }
}
