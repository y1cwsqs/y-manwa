package com.liar.jmcomicplus.ui.bookshelf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.wnacg.WnacgApi
import com.liar.jmcomicplus.data.network.wnacg.WnacgOfficialShelfPage
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.ui.components.EmptyState
import com.liar.jmcomicplus.ui.manwa.WnacgAccountDialog
import com.liar.jmcomicplus.ui.manwa.WnacgLoginPage
import com.liar.jmcomicplus.ui.manwa.WnacgWebEntry

/** A live, read-only view. No official account data is written to the device's local favorites. */
@Composable
internal fun WnacgOfficialShelfDialog(onClose: () -> Unit, onComicClick: (JmComic) -> Unit) {
    val proxy by ProxyController.state.collectAsStateWithLifecycle()
    val ready = proxy.supported && proxy.enabled && proxy.running && proxy.port in 1..65535
    var groupId by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var refresh by remember { mutableIntStateOf(0) }
    var showAccount by remember { mutableStateOf(false) }
    var showWeb by remember { mutableStateOf(false) }
    var result by remember(groupId, page, refresh, showAccount, showWeb, ready, proxy.port) {
        mutableStateOf<ApiResult<WnacgOfficialShelfPage>?>(null)
    }

    LaunchedEffect(groupId, page, refresh, showAccount, showWeb, ready, proxy.port) {
        if (!showAccount && !showWeb) {
            result = if (ready) WnacgApi.loadOfficialShelf(groupId, page)
            else ApiResult.Error("内置代理未就绪。请连接代理后再读取绅士漫画官网收藏。")
        }
    }

    fun resetShelf() {
        groupId = 0
        page = 1
        refresh++
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("绅士漫画 · 官网收藏", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (showWeb) TextButton(onClick = { showWeb = false; resetShelf() }) { Text("返回列表") }
                    TextButton(onClick = onClose) { Text("关闭") }
                }
                if (showWeb) {
                    if (ready) WnacgLoginPage(WnacgApi.loginOrigin, proxy.port, Modifier.weight(1f).fillMaxWidth(), WnacgWebEntry.Shelf)
                    else Text("内置代理未就绪，未打开官网。", Modifier.padding(16.dp))
                } else {
                    Text("仅从官网读取，与本地收藏分开，不会修改官网书架。", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { refresh++ }, enabled = result != null) { Text("刷新") }
                        TextButton(onClick = { showAccount = true }) { Text("官网账号") }
                        TextButton(onClick = { showWeb = true }, enabled = ready) { Text("打开网页书架") }
                    }
                    HorizontalDivider()
                    when (val current = result) {
                        null -> if (!showAccount) LinearProgressIndicator(Modifier.fillMaxWidth())
                        is ApiResult.Error -> EmptyState(
                            Icons.Filled.Favorite,
                            "暂时无法读取官网收藏",
                            current.message,
                            action = if (page > 1 || groupId != 0) {
                                { TextButton(onClick = ::resetShelf) { Text("返回默认书架") } }
                            } else null,
                        )
                        is ApiResult.Success -> {
                            val data = current.data
                            if (data.groups.size > 1 || page > 1 || data.hasNext) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    var chooseGroup by remember { mutableStateOf(false) }
                                    Box(Modifier.weight(1f)) {
                                        TextButton(onClick = { chooseGroup = true }) {
                                            Text(data.groups.firstOrNull { it.id == groupId }?.name ?: "官网分组", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        DropdownMenu(expanded = chooseGroup, onDismissRequest = { chooseGroup = false }) {
                                            data.groups.forEach { group ->
                                                DropdownMenuItem(text = { Text(group.name) }, onClick = {
                                                    chooseGroup = false
                                                    if (groupId != group.id) { groupId = group.id; page = 1 }
                                                })
                                            }
                                        }
                                    }
                                    TextButton(onClick = { page-- }, enabled = page > 1) { Text("上一页") }
                                    Text("$page", style = MaterialTheme.typography.labelMedium)
                                    TextButton(onClick = { page++ }, enabled = data.hasNext) { Text("下一页") }
                                }
                            }
                            if (data.comics.isEmpty()) {
                                EmptyState(Icons.Filled.Favorite, "该官网分组暂无收藏", "可切换分组查看其他收藏。")
                            } else key(groupId, page) {
                                BookshelfGrid(
                                    comics = data.comics,
                                    showSource = false,
                                    editMode = false,
                                    selectedIds = emptySet(),
                                    onComicClick = { comic, _ -> onComicClick(comic) },
                                    onLongPress = null,
                                    copyTitleLabel = "复制标题",
                                    onCopyTitle = null,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (showAccount) WnacgAccountDialog(
        onDismissRequest = { showAccount = false; resetShelf() },
        onSignedIn = { showAccount = false; resetShelf() },
    )
}
