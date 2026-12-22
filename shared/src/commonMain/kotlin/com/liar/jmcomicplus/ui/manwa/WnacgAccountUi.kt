package com.liar.jmcomicplus.ui.manwa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.data.network.wnacg.WnacgAccount
import com.liar.jmcomicplus.data.network.wnacg.WnacgAccountStatus
import com.liar.jmcomicplus.data.network.wnacg.WnacgApi
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceItem
import kotlinx.coroutines.launch

/** Independent Wnacg account row for the profile page. It does not read or change the JM account. */
@Composable
internal fun WnacgAccountEntry(modifier: Modifier = Modifier.fillMaxWidth()) {
    val proxy by ProxyController.state.collectAsStateWithLifecycle()
    val account by WnacgAccount.state.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }
    val ready = proxy.supported && proxy.running && proxy.port in 1..65535

    LaunchedEffect(ready) {
        if (ready && !showDialog) WnacgAccount.refresh()
    }

    val subtitle = when {
        !proxy.supported -> "当前平台暂不支持登录"
        account == WnacgAccountStatus.SignedIn -> if (ready) "已登录 · 与禁漫账号独立" else "上次验证已登录 · 内置代理未连接"
        !ready -> "需要内置代理 · 与禁漫账号独立"
        account == WnacgAccountStatus.SignedOut -> "未登录 · 前往官网登录"
        account == WnacgAccountStatus.Checking -> "正在验证官网账号状态…"
        else -> "账号状态未验证 · 点击查看"
    }
    PreferenceItem(
        title = "绅士漫画账号",
        subtitle = subtitle,
        startIcon = Icons.Outlined.AccountCircle,
        shape = RoundedCornerShape(12.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
        onClick = { showDialog = true },
    )
    if (showDialog) WnacgAccountDialog(onDismissRequest = { showDialog = false })
}

/** [onSignedIn] runs after a manual check, once the category and account state are both updated. */
@Composable
internal fun WnacgAccountDialog(
    onDismissRequest: () -> Unit,
    onSignedIn: () -> Unit = onDismissRequest,
) {
    val proxy by ProxyController.state.collectAsStateWithLifecycle()
    val account by WnacgAccount.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val currentOnSignedIn by rememberUpdatedState(onSignedIn)
    var showOfficial by remember { mutableStateOf(account != WnacgAccountStatus.SignedIn) }
    var manualCheck by remember { mutableStateOf(false) }
    val ready = proxy.supported && proxy.running && proxy.port in 1..65535
    val checking = manualCheck || account == WnacgAccountStatus.Checking

    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("绅士漫画账号", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (ready) {
                        TextButton(enabled = !checking, onClick = {
                            manualCheck = true
                            scope.launch {
                                try {
                                    when (WnacgAccount.refresh()) {
                                        WnacgAccountStatus.SignedIn -> {
                                            showOfficial = false
                                            currentOnSignedIn()
                                        }
                                        WnacgAccountStatus.SignedOut, is WnacgAccountStatus.Unverified -> showOfficial = true
                                        else -> Unit
                                    }
                                } finally {
                                    manualCheck = false
                                }
                            }
                        }) { Text(if (checking) "验证中…" else if (showOfficial) "验证登录" else "刷新状态") }
                    }
                    TextButton(onClick = onDismissRequest) { Text("关闭") }
                }

                if (!ready) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        when {
                            !proxy.supported -> Text("当前平台暂不支持绅士漫画官网登录。")
                            proxy.enabled && (proxy.busy || proxy.error.isBlank()) -> Text("正在连接内置代理…")
                            else -> {
                                Text("绅士漫画账号验证需要内置代理。")
                                if (proxy.error.isNotBlank()) Text(proxy.error, color = MaterialTheme.colorScheme.error)
                                Button(enabled = !proxy.busy, onClick = { ProxyController.setEnabled(true) }) {
                                    Text(if (proxy.enabled) "重连代理" else "开启内置代理")
                                }
                            }
                        }
                    }
                } else {
                    val statusText = when (val status = account) {
                        WnacgAccountStatus.SignedIn -> "官网账号已登录。韩漫是否可用，以网站对当前账号开放的分类为准。"
                        WnacgAccountStatus.SignedOut -> "官网账号未登录。请完成官网登录和人工验证，再点「验证登录」。"
                        WnacgAccountStatus.Checking -> "正在验证官网账号状态…"
                        WnacgAccountStatus.Unknown -> "请在官网使用自己的账号手动登录并完成验证，再点「验证登录」。"
                        is WnacgAccountStatus.Unverified -> status.message
                    }
                    Text(
                        statusText,
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = if (account is WnacgAccountStatus.Unverified) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    if (showOfficial) {
                        WnacgLoginPage(WnacgApi.loginOrigin, proxy.port, Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}
