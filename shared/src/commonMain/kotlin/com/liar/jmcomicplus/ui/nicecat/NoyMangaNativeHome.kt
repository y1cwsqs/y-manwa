package com.liar.jmcomicplus.ui.nicecat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.noymanga.NoyMangaApi
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.ui.manwa.ManwaHomeScreen
import com.liar.jmcomicplus.ui.manwa.ManwaTab
import kotlinx.coroutines.launch

internal val noyMangaTabs = listOf(
    ManwaTab("readDay", "阅读榜", "", "readDay"),
    ManwaTab("favDay", "收藏榜", "", "favDay"),
    ManwaTab("fs", "推荐", "", "fs"),
    ManwaTab("proportion", "精选", "", "proportion"),
)

@Composable
internal fun NoyMangaNativeHome(isTopmost: Boolean, onComicClick: (JmComic) -> Unit) {
    val signedIn by NoyMangaApi.signedIn.collectAsStateWithLifecycle()
    var showWebsite by remember { mutableStateOf(false) }
    if (showWebsite) {
        OptionalOfficialSource("NoyAcg 官网", "注册、官网收藏以及正文由官网提供。", isTopmost, initiallyOpen = true,
            onClose = { showWebsite = false },
        ) { NoyMangaHome(isTopmost = isTopmost) }
        return
    }
    if (!signedIn) {
        NoyMangaSignInPane(enabled = isTopmost, onOpenWebsite = { showWebsite = true })
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("全年龄目录 · 本地收藏", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { showWebsite = true }, enabled = isTopmost) { Text("官网入口") }
        }
        Box(Modifier.weight(1f)) {
            NoyMangaSessionContent {
                ManwaHomeScreen(
                    onComicClick = onComicClick,
                    onOpenCategory = {},
                    api = NoyMangaApi,
                    tabs = noyMangaTabs,
                )
            }
        }
    }
}

/** Isolate catalog/detail models from other accounts and cancel work as soon as the view is removed. */
@Composable
internal fun NoyMangaSessionContent(content: @Composable () -> Unit) {
    val session by NoyMangaApi.sessionVersion.collectAsStateWithLifecycle()
    key(session) {
        val owner = remember { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
        DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
        CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
    }
}

/** Credentials are not saveable; native and website sessions remain independent. */
@Composable
internal fun NoyMangaSignInPane(enabled: Boolean = true, onOpenWebsite: (() -> Unit)? = null) {
    val proxy by ProxyController.state.collectAsStateWithLifecycle()
    val canConnect = proxy.enabled && proxy.running && proxy.port in 1..65535
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text("登录 NoyAcg", style = MaterialTheme.typography.titleLarge)
        Text("使用 NoyAcg 账号浏览全年龄目录。登录只在本次 App 运行中有效，不保存邮箱和密码。")
        OutlinedTextField(
            value = email, onValueChange = { if (it.length <= 320) email = it }, label = { Text("邮箱") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = enabled && !loading,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        )
        OutlinedTextField(
            value = password, onValueChange = { if (it.length <= 1024) password = it }, label = { Text("密码") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = enabled && !loading,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation(),
        )
        if (!canConnect) Text("请先连接 App 内置代理。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = enabled && canConnect && !loading && email.isNotBlank() && password.isNotEmpty(), onClick = {
            val address = email.trim()
            val secret = password
            password = ""
            message = null
            loading = true
            scope.launch {
                try {
                    when (val result = NoyMangaApi.login(address, secret)) {
                        is ApiResult.Success -> email = ""
                        is ApiResult.Error -> message = result.message
                    }
                } finally { loading = false }
            }
        }) { Text(if (loading) "登录中…" else "登录") }
        if (onOpenWebsite != null) TextButton(onClick = onOpenWebsite, enabled = enabled && !loading) {
            Text("前往官网注册或访问网页")
        }
    }
}

@Composable
internal fun NoyMangaAccountEntry() {
    val signedIn by NoyMangaApi.signedIn.collectAsStateWithLifecycle()
    var open by remember(signedIn) { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Text(if (signedIn) "NoyAcg · 已登录" else "NoyAcg · 未登录", style = MaterialTheme.typography.titleMedium)
        Text("原生会话与官网独立，收藏仅保存在本地。", style = MaterialTheme.typography.bodySmall)
        message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        TextButton(onClick = { open = true }) { Text(if (signedIn) "退出 NoyAcg 原生账号" else "登录 NoyAcg") }
    }
    if (open && !signedIn) AlertDialog(
        onDismissRequest = { open = false },
        text = { Box(Modifier.fillMaxWidth()) { NoyMangaSignInPane() } },
        confirmButton = {}, dismissButton = { TextButton(onClick = { open = false }) { Text("关闭") } },
    ) else if (open) AlertDialog(
        onDismissRequest = { open = false }, title = { Text("退出 NoyAcg？") },
        text = { Text("本地收藏和官网网页的登录状态不会改变。") },
        confirmButton = { TextButton(onClick = {
            open = false
            message = null
            scope.launch {
                message = when (NoyMangaApi.logout()) {
                    is ApiResult.Success -> null
                    is ApiResult.Error -> "App 已清除原生会话，但未能确认官网会话已注销。"
                }
            }
        }) { Text("退出") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text("取消") } },
    )
}
