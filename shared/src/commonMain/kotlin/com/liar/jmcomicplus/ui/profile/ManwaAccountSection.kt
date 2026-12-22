package com.liar.jmcomicplus.ui.profile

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
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceItem

internal const val MANWA_ACCOUNT_URL = "${ManwaApi.OFFICIAL_ORIGIN}/ucenter"

internal enum class ManwaAccountStatus {
    Unchecked,
    Guest,
    SignedIn,
    Unconfirmed,
    ExternalBrowser,
}

/** 漫蛙源专用。官网会话不参与 App 内容请求或其他源的账号流程。 */
@Composable
fun ManwaAccountSection() {
    var showAccount by remember { mutableStateOf(false) }
    var lastStatus by remember { mutableStateOf(ManwaAccountStatus.Unchecked) }

    PreferenceItem(
        title = "漫蛙官网账号",
        subtitle = when (lastStatus) {
            ManwaAccountStatus.Unchecked -> "打开官网登录或查看会员中心"
            ManwaAccountStatus.Guest -> "官网上次检查：未登录"
            ManwaAccountStatus.SignedIn -> "官网上次检查：已登录（仅官网）"
            ManwaAccountStatus.Unconfirmed -> "暂未确认官网登录状态"
            ManwaAccountStatus.ExternalBrowser -> "登录状态以系统浏览器中的官网为准"
        },
        startIcon = Icons.Outlined.AccountCircle,
        shape = RoundedCornerShape(12.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = { showAccount = true },
    )

    if (showAccount) {
        ManwaAccountBrowser(
            onDismiss = { showAccount = false },
            onStatus = { lastStatus = it },
        )
    }
}

@Composable
internal expect fun ManwaAccountBrowser(onDismiss: () -> Unit, onStatus: (ManwaAccountStatus) -> Unit)

@Composable
internal fun ManwaAccountExternalDialog(onDismiss: () -> Unit, onStatus: (ManwaAccountStatus) -> Unit) {
    val browser = LocalUriHandler.current
    var openFailed by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("在浏览器中打开漫蛙官网") },
        text = {
            Text(
                if (openFailed) "无法打开系统浏览器。请在浏览器手动打开 $MANWA_ACCOUNT_URL。"
                else "在 ${ManwaApi.OFFICIAL_ORIGIN} 手动登录和完成验证。登录状态以浏览器中的官网为准，App 不读取账号或同步收藏、历史。",
            )
        },
        confirmButton = {
            TextButton(onClick = {
                openFailed = runCatching { browser.openUri(MANWA_ACCOUNT_URL) }.isFailure
                if (!openFailed) {
                    onStatus(ManwaAccountStatus.ExternalBrowser)
                    onDismiss()
                }
            }) { Text("打开浏览器") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
