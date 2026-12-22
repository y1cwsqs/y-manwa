package com.liar.jmcomicplus.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceItem

internal const val NHENTAI_ACCOUNT_HOST = "nhentai.net"
internal const val NHENTAI_ACCOUNT_HOME = "https://$NHENTAI_ACCOUNT_HOST/"

internal enum class NhentaiAccountAction(
    val title: String,
    val subtitle: String,
    val url: String,
    val guide: String,
) {
    Login(
        "登录 nHentai 官网",
        "在官网填写账号并手动完成验证",
        "${NHENTAI_ACCOUNT_HOME}login/",
        "Username / Email：用户名 / 邮箱；Password：密码；Log in：登录。",
    ),
    Register(
        "注册 nHentai 官网账号",
        "在官网创建账号，字段要求以官网为准",
        "${NHENTAI_ACCOUNT_HOME}register/",
        "Username：用户名；Email：邮箱；Password：密码；Confirm password：确认密码；Register / Sign up：注册。",
    ),
    Logout(
        "退出 nHentai 官网账号",
        "在已登录的官网页面手动退出",
        NHENTAI_ACCOUNT_HOME,
        "打开官网账户菜单，选择 Log out / Sign out（退出登录）。仅打开本页不会退出。",
    ),
}

/** 只打开官网；官网账号不用于本地漫画请求或收藏、历史同步。 */
@Composable
fun NhentaiAccountSection() {
    var action by remember { mutableStateOf<NhentaiAccountAction?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NhentaiAccountAction.entries.forEach { entry ->
            PreferenceItem(
                title = entry.title,
                subtitle = entry.subtitle,
                startIcon = Icons.Outlined.AccountCircle,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = { action = entry },
            )
        }
    }
    action?.let { NhentaiAccountBrowser(it, onDismiss = { action = null }) }
}

@Composable
internal expect fun NhentaiAccountBrowser(action: NhentaiAccountAction, onDismiss: () -> Unit)

@Composable
internal fun NhentaiAccountExternalDialog(
    action: NhentaiAccountAction,
    onDismiss: () -> Unit,
    onOpened: () -> Unit = onDismiss,
    reason: String? = null,
) {
    val browser = LocalUriHandler.current
    var openFailed by remember(action) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(action.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                reason?.let { Text(it) }
                Text(action.url)
                Text(action.guide)
                if (action != NhentaiAccountAction.Logout) {
                    Text("如页面已更改，请打开 $NHENTAI_ACCOUNT_HOME 并从官网菜单进入。站点验证请在官网手动完成。")
                }
                Text("系统浏览器使用自己的会话和网络设置，不使用 App 内置代理。登录状态以官网显示为准，App 不读取账号或同步收藏、历史。")
                if (openFailed) Text("无法打开系统浏览器，请手动输入上方官网地址。")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                openFailed = runCatching { browser.openUri(action.url) }.isFailure
                if (!openFailed) onOpened()
            }) { Text("打开系统浏览器") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
