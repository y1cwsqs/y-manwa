package com.liar.jmcomicplus.ui.nicecat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.nicecat.NiceCatApi
import com.liar.jmcomicplus.ui.manwa.ManwaHomeScreen
import com.liar.jmcomicplus.ui.manwa.ManwaTab
import com.liar.jmcomicplus.ui.manwa.ManwaTabBar

internal val niceCatTabs = listOf(
    ManwaTab(key = "home", label = "首页", sort = "-1", tag = "home"),
    ManwaTab(key = "comics", label = "漫画", sort = "-1", tag = "comics"),
    ManwaTab(key = "doujin", label = "同人志", sort = "-1", tag = "doujin"),
)

@Composable
internal fun NiceCatNativeHome(
    isTopmost: Boolean,
    accessConfirmed: Boolean,
    onConfirmAccess: () -> Unit,
    onComicClick: (JmComic) -> Unit,
) {
    if (!accessConfirmed) {
        NiceCatAgeNotice(onConfirm = onConfirmAccess, enabled = isTopmost)
        return
    }

    var showOfficial by rememberSaveable { mutableStateOf(false) }
    if (showOfficial) {
        OptionalOfficialSource(
            title = "NiceCat 官网",
            reason = "在官网使用账号、官网书架和历史。",
            isTopmost = isTopmost,
            initiallyOpen = true,
            onClose = { showOfficial = false },
        ) { NiceCatHome(isTopmost = isTopmost, requireConfirmation = false) }
    } else {
        ManwaHomeScreen(
            onComicClick = onComicClick,
            onOpenCategory = {},
            api = NiceCatApi,
            tabs = niceCatTabs,
            catalogNavigation = { selected, select ->
                Column {
                    ManwaTabBar(
                        labels = niceCatTabs.map { it.label },
                        selectedIndex = niceCatTabs.indexOfFirst { it.key == selected }.coerceAtLeast(0),
                        onSelect = { index -> niceCatTabs.getOrNull(index)?.let { select(it.key) } },
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "本地收藏 · 阅读仅在官网",
                            Modifier.weight(1f).padding(start = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { showOfficial = true }, enabled = isTopmost) { Text("官网账号与书架") }
                    }
                }
            },
            emptyMessageForTab = { "此分类暂时没有可显示的作品" },
        )
    }
}

@Composable
internal fun NiceCatAgeNotice(onConfirm: () -> Unit, enabled: Boolean = true) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text("NiceCat", style = MaterialTheme.typography.titleLarge)
        Text("仅限年满 18 岁且达到当地法定成年年龄的用户访问。")
        Button(onClick = onConfirm, enabled = enabled) { Text("我已成年，查看漫画") }
    }
}

/** A website opens only on explicit request; no WebView is composed on the source's landing page. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun OptionalOfficialSource(
    title: String,
    reason: String,
    isTopmost: Boolean,
    initiallyOpen: Boolean = false,
    onClose: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var showWeb by rememberSaveable { mutableStateOf(initiallyOpen) }
    val close = { showWeb = false; onClose?.invoke(); Unit }
    if (showWeb) {
        BackHandler(enabled = isTopmost, onBack = close)
        Column(Modifier.fillMaxSize()) {
            TextButton(enabled = isTopmost, onClick = close) { Text("关闭官网页面") }
            Box(Modifier.weight(1f)) { content() }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(reason)
            Button(enabled = isTopmost, onClick = { showWeb = true }) { Text("打开官网（网页模式）") }
        }
    }
}
