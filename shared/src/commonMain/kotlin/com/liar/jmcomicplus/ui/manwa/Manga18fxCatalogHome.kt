package com.liar.jmcomicplus.ui.manwa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import com.liar.jmcomicplus.data.network.localUtcOffsetSeconds
import com.liar.jmcomicplus.data.network.manga18fx.Manga18fxApi
import kotlinx.coroutines.delay

private fun manga18fxLocalSeconds(): Long = currentEpochSeconds().let { it + localUtcOffsetSeconds(it) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Manga18fxCatalogHome(onComicClick: (JmComic) -> Unit) {
    val homeViewModel: ManwaHomeViewModel = viewModel(key = "home-${Manga18fxApi.title}") {
        ManwaHomeViewModel(Manga18fxApi, manga18fxTabs) { tab ->
            if (tab.key == "today") manga18fxLocalSeconds().floorDiv(86_400L) else null
        }
    }
    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
    var showCategories by rememberSaveable { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var categoryTabs by remember { mutableStateOf(emptyList<ManwaTab>()) }
    var failure by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(homeState.selectedKey) {
        if (homeState.selectedKey != "today") return@LaunchedEffect
        while (true) {
            val local = manga18fxLocalSeconds()
            val day = local.floorDiv(86_400L)
            homeViewModel.refreshIfCalendarDayChanged()
            delay(((day + 1) * 86_400L - local).coerceIn(1L, 60L) * 1000)
        }
    }

    LaunchedEffect(showCategories, attempt) {
        if (!showCategories) return@LaunchedEffect
        failure = null
        when (val result = Manga18fxApi.loadCategories()) {
            is ApiResult.Success -> {
                categoryTabs = result.data.map { category ->
                    ManwaTab(category.key, manga18fxCategoryLabel(category.key, category.title), "-1", category.key)
                }
                if (categoryTabs.isEmpty()) failure = "网站未返回分类目录"
            }
            is ApiResult.Error -> if (categoryTabs.isEmpty()) failure = result.message
        }
    }

    ManwaHomeScreen(
        onComicClick = onComicClick,
        onOpenCategory = { showCategories = true },
        api = Manga18fxApi,
        tabs = manga18fxTabs + categoryTabs,
        viewModel = homeViewModel,
        onTabSelect = { tab, select ->
            if (tab.key == "today" && homeState.selectedKey == "today") homeViewModel.retry() else select()
        },
        emptyMessageForTab = { selected ->
            if (selected == "today") "今天暂无已确认更新的漫画" else "该分类暂时没有漫画"
        },
        catalogNavigation = { selected, select ->
            val mainIndex = manga18fxTabs.indexOfFirst { it.key == selected }
            Column(Modifier.fillMaxWidth()) {
                ManwaTabBar(
                    labels = manga18fxTabs.map { it.label } + "全部分类",
                    selectedIndex = if (mainIndex >= 0) mainIndex else manga18fxTabs.size,
                    onSelect = { index ->
                        if (index == manga18fxTabs.size) showCategories = true
                        else manga18fxTabs.getOrNull(index)?.let { select(it.key) }
                    },
                )
                val context = when {
                    mainIndex < 0 -> "当前分类：${homeState.selectedLabel}"
                    selected == "today" -> "按设备本地日期，以 Manga18FX 官网作品更新时间为准"
                    else -> null
                }
                if (context != null) Text(context, Modifier.padding(start = 6.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (showCategories) {
                ModalBottomSheet(onDismissRequest = { showCategories = false }) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 20.dp)) {
                        Text("Manga18FX 全部分类", style = MaterialTheme.typography.titleMedium)
                        when {
                            failure != null -> {
                                Text(failure.orEmpty(), Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = { attempt++ }) { Text("重试") }
                            }
                            categoryTabs.isEmpty() -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
                            else -> LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 118.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(max = 490.dp),
                                contentPadding = PaddingValues(vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(categoryTabs, key = { it.key }) { tab ->
                                    FilterChip(
                                        selected = selected == tab.key,
                                        onClick = { select(tab.key); showCategories = false },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

private val manga18fxLabels = mapOf(
    "raw" to "韩漫生肉", "popular" to "热门排行",
    "genre:manhwa" to "韩漫", "genre:manhua" to "国漫", "genre:manga" to "日漫",
    "genre:uncensored-manhwa" to "无码韩漫", "genre:drama" to "剧情", "genre:action" to "动作",
    "genre:romance" to "恋爱", "genre:harem" to "后宫", "genre:seinen" to "青年向",
    "genre:school-life" to "校园", "genre:mature" to "成人向", "genre:psychological" to "心理",
    "genre:tragedy" to "悲剧", "genre:ecchi" to "擦边", "genre:comedy" to "喜剧",
    "genre:smut" to "成人情色",
    "genre:fantasy" to "奇幻", "genre:supernatural" to "超自然", "genre:isekai" to "异世界",
    "genre:shoujo" to "少女向", "genre:adventure" to "冒险", "genre:shounen" to "少年向",
    "genre:mystery" to "悬疑", "genre:thriller" to "惊悚", "genre:reincarnation" to "转生",
    "genre:horror" to "恐怖", "genre:sci-fi" to "科幻", "genre:historical" to "历史",
    "genre:sports" to "体育", "genre:slice-of-life" to "日常", "genre:martial-arts" to "武术",
)

internal fun manga18fxCategoryLabel(key: String, original: String): String = manga18fxLabels[key] ?: original
