package com.liar.jmcomicplus.ui.manwa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.wnacg.WnacgAccount
import com.liar.jmcomicplus.data.network.wnacg.WnacgAccountStatus
import com.liar.jmcomicplus.data.network.wnacg.WnacgApi
import com.liar.jmcomicplus.proxy.ProxyController
import kotlinx.coroutines.launch

@Composable
internal fun WnacgHome(onComicClick: (JmComic) -> Unit) {
    val proxy by ProxyController.state.collectAsStateWithLifecycle()
    val koreanCategory by WnacgApi.koreanCategory.collectAsStateWithLifecycle()

    if (!proxy.supported || !proxy.running) {
        Column(Modifier.fillMaxSize()) {
            WnacgCatalogBar("home", koreanCategory != null) { }
            Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("绅士漫画需使用内置代理", style = MaterialTheme.typography.titleMedium)
                    if (!proxy.supported) {
                        Text("当前平台暂不支持内置代理。")
                    } else if (proxy.enabled && (proxy.busy || proxy.error.isBlank())) {
                        Text("正在连接代理线路…")
                    } else {
                        if (proxy.error.isNotBlank()) Text(proxy.error, color = MaterialTheme.colorScheme.error)
                        Button(onClick = { ProxyController.setEnabled(true) }, enabled = !proxy.busy) {
                            Text(if (proxy.enabled) "重连代理" else "开启代理")
                        }
                    }
                }
            }
        }
        return
    }

    val scope = rememberCoroutineScope()
    var pendingTab by remember { mutableStateOf<(() -> Unit)?>(null) }
    var prompt by remember { mutableStateOf<KoreanPrompt?>(null) }
    var showLogin by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }

    fun openKoreanAfterVerification(status: WnacgAccountStatus) {
        if (WnacgApi.koreanCategory.value != null) {
            pendingTab?.invoke()
            pendingTab = null
        } else {
            prompt = if (status == WnacgAccountStatus.SignedIn) KoreanPrompt.NotAvailable else KoreanPrompt.Login
        }
    }

    ManwaHomeScreen(
        onComicClick = onComicClick,
        onOpenCategory = {},
        api = WnacgApi,
        tabs = wnacgCatalogTabs,
        catalogNavigation = { selected, select -> WnacgCatalogBar(selected, koreanCategory != null, select) },
        onTabSelect = { tab, select ->
            if (tab.tag != "korean" || koreanCategory != null) {
                pendingTab = null
                select()
            } else if (!checking) {
                pendingTab = select
                checking = true
                scope.launch {
                    try {
                        val status = WnacgAccount.refresh()
                        if (pendingTab != null) openKoreanAfterVerification(status)
                    } finally {
                        checking = false
                    }
                }
            }
        },
    )

    prompt?.let { activePrompt ->
        val dismiss = { prompt = null; pendingTab = null }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(if (activePrompt == KoreanPrompt.Login) "韩漫 · 登录后可见" else "当前账号未显示韩漫") },
            text = {
                Text(if (activePrompt == KoreanPrompt.Login) {
                    "请登录绅士漫画账号，并在官网手动完成验证。"
                } else {
                    "已确认官网登录，但网站没有为该会话显示韩漫分类。"
                })
            },
            confirmButton = {
                if (activePrompt == KoreanPrompt.Login) {
                    TextButton(onClick = { prompt = null; showLogin = true }) { Text("前往官网登录") }
                } else {
                    TextButton(onClick = dismiss) { Text("知道了") }
                }
            },
            dismissButton = {
                if (activePrompt == KoreanPrompt.Login) TextButton(onClick = dismiss) { Text("取消") }
            },
        )
    }

    if (showLogin) {
        WnacgAccountDialog(
            onDismissRequest = { showLogin = false; pendingTab = null },
            onSignedIn = {
                showLogin = false
                openKoreanAfterVerification(WnacgAccountStatus.SignedIn)
            },
        )
    }
}

private enum class KoreanPrompt { Login, NotAvailable }

internal enum class WnacgWebEntry { Login, Shelf }

@Composable
internal expect fun WnacgLoginPage(origin: String, proxyPort: Int, modifier: Modifier, entry: WnacgWebEntry = WnacgWebEntry.Login)
