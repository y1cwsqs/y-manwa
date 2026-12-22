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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.AppMeta
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.update.UpdateState
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.manwa.WnacgAccountEntry
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceItem
import com.liar.jmcomicplus.ui.nicecat.NoyMangaAccountEntry
import com.liar.jmcomicplus.ui.navigation.PICA_WEB_SOURCE
import com.liar.jmcomicplus.ui.navigation.contentSourceName
import com.liar.jmcomicplus.ui.navigation.isOfficialWebSource

/**
 * 「我的」页：按当前内容源显示。
 * 按源提供独立账号与收藏入口；禁漫另外保留历史和签到。
 */
@Composable
fun ManwaProfileScreen(
    onCheckUpdate: () -> Unit,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    onNavigateToDailyCheck: () -> Unit = {},
) {
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val isJm = settings.activeSource == ComicSources.JM

    val updateState by AppContainer.updateRepository.state.collectAsStateWithLifecycle()
    var showJmLogout by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (settings.activeSource) {
            ComicSources.MANWA -> ManwaAccountSection()
            ComicSources.WNACG -> WnacgAccountEntry()
            ComicSources.NHENTAI -> NhentaiAccountSection()
            ComicSources.NICECAT -> Text(
                "NiceCat 在 App 内的收藏保存到本地书架。官网账号、书架和阅读历史与本地独立。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ComicSources.NOYMANGA -> NoyMangaAccountEntry()
            ComicSources.BAOZI -> Text(
                "App 通过内置代理访问包子漫画，收藏与阅读历史保存在本地书架。官网账号与本地书架独立。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ComicSources.HIPMH -> Text(
                "嬉皮漫画可浏览作品和章节目录，暂不支持原生章节阅读。收藏保存在本地书架，收藏与阅读历史均不与官网同步。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ComicSources.MANGABALL -> Text(
                "MangaBall 在 App 内的收藏与阅读历史保存在本地书架，不与官网账号同步。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PICA_WEB_SOURCE -> Text(
                "在首页通过 App 内置代理打开网页，确认分流线路后再使用网页登录页。账号与书架不在 App 中同步。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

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
                    "登录后可使用收藏和历史"
                },
                startIcon = Icons.Outlined.AccountCircle,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = { if (settings.isLoggedIn) showJmLogout = true else onNavigateToLogin() },
            )
        }
        if (!isOfficialWebSource(settings.activeSource)) {
            PreferenceItem(
                title = "我的收藏",
                subtitle = "只显示${contentSourceName(settings.activeSource)}的收藏",
                startIcon = Icons.Outlined.FavoriteBorder,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = onNavigateToFavorites,
            )
        }
        if (isJm) {
            PreferenceItem(
                title = "观看历史",
                startIcon = Icons.Outlined.History,
                shape = RoundedCornerShape(12.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = onNavigateToHistory,
            )
            if (!settings.autoCheckIn) {
                PreferenceItem(
                    title = "每日签到",
                    startIcon = Icons.Outlined.CheckCircle,
                    shape = RoundedCornerShape(12.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    onClick = onNavigateToDailyCheck,
                )
            }
        }

        PreferenceItem(
            title = "检查更新",
            subtitle = when (val state = updateState) {
                is UpdateState.Available -> "发现新版本 ${state.release.tag} · 当前 ${AppMeta.APP_VERSION}"
                UpdateState.Checking -> "检查更新中…"
                else -> "当前版本 ${AppMeta.APP_VERSION}"
            },
            startIcon = Icons.Outlined.Refresh,
            shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            onClick = onCheckUpdate,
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

    if (isJm && showJmLogout) {
        AlertDialog(
            onDismissRequest = { showJmLogout = false },
            title = { Text("退出禁漫账号？") },
            text = { Text("只退出禁漫账号，不影响其他漫画源和本地书架。") },
            confirmButton = {
                TextButton(onClick = {
                    AppContainer.repository.logout()
                    showJmLogout = false
                }) { Text("退出禁漫") }
            },
            dismissButton = { TextButton(onClick = { showJmLogout = false }) { Text("取消") } },
        )
    }
}
