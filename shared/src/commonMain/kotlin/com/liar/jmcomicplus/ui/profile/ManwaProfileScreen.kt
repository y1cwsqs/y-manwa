package com.liar.jmcomicplus.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.AppMeta
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.update.UpdateChecker
import com.liar.jmcomicplus.data.update.UpdateInfo
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceItem
import kotlinx.coroutines.launch

/**
 * 「我的」页：按当前内容源显示。
 * - 漫蛙：仅应用级入口（设置 / 关于）。
 * - 禁漫：额外提供账号体系（登录 / 收藏 / 观看历史 / 每日签到）。
 */
@Composable
fun ManwaProfileScreen(
    onNavigateToSettings: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    onNavigateToDailyCheck: () -> Unit = {},
) {
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val isJm = settings.activeSource == ComicSources.JM

    var checking by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var showLatestDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isJm) {
            PreferenceItem(
                title = if (settings.isLoggedIn) {
                    settings.username.ifBlank { "已登录的禁漫账号" }
                } else {
                    "登录禁漫账号"
                },
                subtitle = if (settings.isLoggedIn) {
                    "已登录 · 收藏与历史可同步"
                } else {
                    "登录后可使用收藏、历史、签到"
                },
                startIcon = Icons.Outlined.AccountCircle,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = onNavigateToLogin,
            )
            PreferenceItem(
                title = "我的收藏",
                startIcon = Icons.Outlined.FavoriteBorder,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = onNavigateToFavorites,
            )
            PreferenceItem(
                title = "观看历史",
                startIcon = Icons.Outlined.History,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = onNavigateToHistory,
            )
            PreferenceItem(
                title = "每日签到",
                startIcon = Icons.Outlined.CheckCircle,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = onNavigateToDailyCheck,
            )
        }

        PreferenceItem(
            title = if (checking) "检查更新中…" else "检查更新",
            subtitle = "当前版本 ${AppMeta.APP_VERSION}",
            startIcon = Icons.Outlined.Refresh,
            shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            onClick = {
                if (!checking) {
                    checking = true
                    scope.launch {
                        val info = UpdateChecker.check(AppMeta.APP_VERSION)
                        checking = false
                        if (info != null) updateInfo = info else showLatestDialog = true
                    }
                }
            },
        )
        PreferenceItem(
            title = "设置",
            startIcon = Icons.Outlined.Settings,
            shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            onClick = onNavigateToSettings,
        )
        PreferenceItem(
            title = "关于",
            startIcon = Icons.Outlined.Info,
            shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            onClick = onNavigateToAbout,
        )
    }

    updateInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { updateInfo = null },
            title = { Text("发现新版本 ${info.version}") },
            text = { Text(info.changelog.ifBlank { "点击下载安装最新版本" }) },
            confirmButton = {
                TextButton(
                    onClick = {
                        runCatching { uriHandler.openUri(info.downloadUrl) }
                        updateInfo = null
                    },
                ) { Text("下载") }
            },
            dismissButton = {
                TextButton(onClick = { updateInfo = null }) { Text("稍后") }
            },
        )
    }
    if (showLatestDialog) {
        AlertDialog(
            onDismissRequest = { showLatestDialog = false },
            title = { Text("已是最新版本") },
            text = { Text("当前 ${AppMeta.APP_VERSION} 已是最新。") },
            confirmButton = {
                TextButton(onClick = { showLatestDialog = false }) { Text("好") }
            },
        )
    }
}
