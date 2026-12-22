package com.liar.jmcomicplus.ui.nicecat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

@Composable
internal fun NiceCatHome(isTopmost: Boolean, modifier: Modifier = Modifier, requireConfirmation: Boolean = true) {
    var accessConfirmed by rememberSaveable { mutableStateOf(false) }

    if (requireConfirmation && !accessConfirmed) {
        Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Text("NiceCat 官网网页源", style = MaterialTheme.typography.titleLarge)
            Text("官网仅限达到当地法定成年年龄且年满 18 岁的用户访问。")
            Text("阅读、搜索和网站账号均由官网提供；官网书架、历史和下载不与本地书架同步。")
            Button(onClick = { accessConfirmed = true }, enabled = isTopmost) { Text("我已成年，打开官网") }
        }
        return
    }

    OfficialWebHome(NiceCatSection.entries.map { it.page }, isTopmost, modifier)
}

@Composable
internal fun NoyMangaHome(isTopmost: Boolean, modifier: Modifier = Modifier) {
    OfficialWebHome(
        NoyMangaSection.entries.map { it.page }, isTopmost, modifier,
        accountActions = listOf(NoyMangaSection.Login.page, NoyMangaSection.Register.page),
    )
}

@Composable
internal fun BaoziMangaHome(isTopmost: Boolean, modifier: Modifier = Modifier) {
    var requestVersion by rememberSaveable { mutableIntStateOf(0) }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(enabled = isTopmost, onClick = { requestVersion++ }) { Text("官网首页") }
            Text("直连 · 不使用内置代理", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider()
        OfficialWebContent(baoziMangaPage, requestVersion, isTopmost, Modifier.fillMaxWidth().weight(1f))
    }
}

@Composable
private fun OfficialWebHome(
    sections: List<OfficialWebPage>,
    isTopmost: Boolean,
    modifier: Modifier,
    accountActions: List<OfficialWebPage> = emptyList(),
) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    var requestVersion by rememberSaveable { mutableIntStateOf(0) }
    val open: (OfficialWebPage) -> Unit = { item ->
        section = sections.indexOf(item).coerceAtLeast(0)
        requestVersion++
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                sections.filterNot { it in accountActions }.forEach { item ->
                    TextButton(enabled = isTopmost, onClick = { open(item) }) { Text(item.label, maxLines = 1) }
                }
            }
            accountActions.forEach { item ->
                TextButton(enabled = isTopmost, onClick = { open(item) }) { Text(item.label, maxLines = 1) }
            }
        }
        HorizontalDivider()
        OfficialWebContent(sections.getOrElse(section) { sections.first() }, requestVersion, isTopmost, Modifier.fillMaxWidth().weight(1f))
    }
}

@Composable
internal fun OfficialWebExternalView(request: OfficialWebPage, modifier: Modifier, message: String) {
    val browser = LocalUriHandler.current
    var failed by rememberSaveable(request) { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.titleMedium)
        if (!request.site.allowsExternalBrowser) {
            Text("此来源仅允许使用 App 内置代理，不会直连或转到系统浏览器。")
            return@Column
        }
        Text("系统浏览器使用自己的会话和网络设置，不会沿用 App 的内置代理。")
        if (failed) Text("无法打开系统浏览器，请手动访问 ${request.url}", color = MaterialTheme.colorScheme.error)
        Button(onClick = { failed = runCatching { browser.openUri(request.url) }.isFailure }) {
            Text("在浏览器打开${request.label}")
        }
    }
}
