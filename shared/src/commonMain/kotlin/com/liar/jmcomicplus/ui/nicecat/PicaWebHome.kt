package com.liar.jmcomicplus.ui.nicecat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun PicaWebHome(isTopmost: Boolean, modifier: Modifier = Modifier) {
    var entryName by rememberSaveable { mutableStateOf<String?>(null) }
    val entry = PicaWebEntry.entries.firstOrNull { it.name == entryName }

    if (entry == null) {
        Column(
            modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("哔咔漫画 · 网页源", style = MaterialTheme.typography.titleLarge)
            Text("只使用 App 内置代理。网页打开后，先选分流线路，再从网页点「继续登录」。")
            Text("品牌网站列出的是 ${PicaWebEntry.Linked.site.host}。两个域名不同，登录建议使用这个入口。")
            Button(onClick = { entryName = PicaWebEntry.Linked.name }, enabled = isTopmost) {
                Text("打开 ${PicaWebEntry.Linked.site.host}")
            }
            Text("你提供的 ${PicaWebEntry.Requested.site.host} 可以打开，但尚无法核实与品牌站的关系。不建议在该地址输入账号密码。")
            OutlinedButton(onClick = { entryName = PicaWebEntry.Requested.name }, enabled = isTopmost) {
                Text("打开指定的 ${PicaWebEntry.Requested.site.host}")
            }
        }
        return
    }

    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(entry.site.host, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { entryName = null }, enabled = isTopmost) { Text("更换网页入口") }
        }
        if (entry == PicaWebEntry.Requested) {
            Text(
                "域名身份未核实，不建议输入账号密码。",
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider()
        key(entry.site) {
            OfficialWebContent(entry.page, requestVersion = 0, isTopmost, Modifier.fillMaxWidth().weight(1f))
        }
    }
}
