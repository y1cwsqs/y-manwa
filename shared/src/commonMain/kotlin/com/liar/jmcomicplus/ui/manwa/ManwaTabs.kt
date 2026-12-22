package com.liar.jmcomicplus.ui.manwa

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 漫蛙首页顶部分类 tab：更新 + 排行 + 标签。
 *
 * 仿 jasmine 浏览器的布局 —— 顶部横排可滚动的分类 tab，点哪个就加载哪个列表。
 */
data class ManwaTab(
    val key: String,
    val label: String,
    val sort: String,
    val tag: String,
)

/** 漫蛙标签选项（tag 值 to 显示名）。 */
val manwaTagOptions: List<Pair<String, String>> = listOf(
    "中文" to "中文",
    "巨乳" to "巨乳",
    "中出" to "中出",
    "口交" to "口交",
    "19R" to "19R",
    "透视" to "透视",
    "全彩" to "全彩",
    "日漫" to "日漫",
    "群交" to "群交",
    "恋爱" to "恋爱",
    "校园" to "校园",
    "奇幻" to "奇幻",
    "NTR" to "NTR",
)

/** 主 tab：更新、排行。 */
val manwaMainTabs: List<ManwaTab> = listOf(
    ManwaTab(key = "update", label = "更新", sort = "-1", tag = ""),
    ManwaTab(key = "rank", label = "排行", sort = "1", tag = ""),
)

/** 标签 tab。 */
val manwaTagTabs: List<ManwaTab> = manwaTagOptions.map { (tag, label) ->
    ManwaTab(key = "tag-$tag", label = label, sort = "-1", tag = tag)
}

/** MangaBall public API categories and tags. */
val mangaballTabs: List<ManwaTab> = listOf(
    ManwaTab(key = "home", label = "首页", sort = "-1", tag = "home"),
    ManwaTab(key = "popular", label = "热门", sort = "", tag = "popular"),
    ManwaTab(key = "hentai", label = "成人动漫", sort = "-1", tag = "hentai"),
    ManwaTab(key = "school-life", label = "校园", sort = "-1", tag = "school-life"),
    ManwaTab(key = "supernatural", label = "超自然", sort = "-1", tag = "supernatural"),
    ManwaTab(key = "magic", label = "魔法", sort = "-1", tag = "magic"),
    ManwaTab(key = "martial-arts", label = "武术", sort = "-1", tag = "martial-arts"),
    ManwaTab(key = "reincarnation", label = "转生", sort = "-1", tag = "reincarnation"),
    ManwaTab(key = "harem", label = "后宫", sort = "-1", tag = "harem"),
    ManwaTab(key = "romance", label = "恋爱", sort = "-1", tag = "romance"),
    ManwaTab(key = "comedy", label = "喜剧", sort = "-1", tag = "comedy"),
    ManwaTab(key = "drama", label = "剧情", sort = "-1", tag = "drama"),
    ManwaTab(key = "fantasy", label = "奇幻", sort = "-1", tag = "fantasy"),
    ManwaTab(key = "action", label = "动作", sort = "-1", tag = "action"),
    ManwaTab(key = "adventure", label = "冒险", sort = "-1", tag = "adventure"),
    ManwaTab(key = "isekai", label = "异世界", sort = "-1", tag = "isekai"),
    ManwaTab(key = "wuxia", label = "武侠", sort = "-1", tag = "wuxia"),
    ManwaTab(key = "sci-fi", label = "科幻", sort = "-1", tag = "sci-fi"),
    ManwaTab(key = "horror", label = "恐怖", sort = "-1", tag = "horror"),
    ManwaTab(key = "manhwa", label = "韩漫", sort = "-1", tag = "manhwa"),
    ManwaTab(key = "manhua", label = "国漫", sort = "-1", tag = "manhua"),
    ManwaTab(key = "manga", label = "日漫", sort = "-1", tag = "manga"),
    ManwaTab(key = "full-color", label = "全彩", sort = "-1", tag = "full-color"),
    ManwaTab(key = "3d", label = "3D", sort = "-1", tag = "3d"),
)

/** 禁漫天堂顶部导航：tag 用站点分类 slug，c=全部 即最新（o=mr）。 */
val jm18Tabs: List<ManwaTab> = listOf(
    ManwaTab(key = "latest", label = "最新", sort = "mr", tag = "latest"),
    ManwaTab(key = "doujin", label = "同人", sort = "mr", tag = "doujin"),
    ManwaTab(key = "single", label = "单本", sort = "mr", tag = "single"),
    ManwaTab(key = "short", label = "短篇", sort = "mr", tag = "short"),
    ManwaTab(key = "another", label = "其他类", sort = "mr", tag = "another"),
    ManwaTab(key = "hanman", label = "韩漫", sort = "mr", tag = "hanman"),
    ManwaTab(key = "meiman", label = "英文", sort = "mr", tag = "meiman"),
    ManwaTab(key = "3d", label = "3D", sort = "mr", tag = "3D"),
)

/** 全部 tab（主 tab + 标签），用于按 key 查找。 */
val allManwaTabs: List<ManwaTab> = manwaMainTabs + manwaTagTabs

/** Manga18FX 主入口；其余分类由网站目录加载。 */
val manga18fxTabs: List<ManwaTab> = listOf(
    ManwaTab(key = "home", label = "首页", sort = "-1", tag = "home"),
    ManwaTab(key = "today", label = "今日更新", sort = "-1", tag = "today"),
)

// Today is owned by the catalog home and its date-scoped pager, not the generic search screen.
internal val manga18fxSearchTabs = manga18fxTabs.filterNot { it.key == "today" }

internal val nhentaiTabs = listOf(
    ManwaTab(key = "latest", label = "最新", sort = "recent", tag = ""),
    ManwaTab(key = "popular", label = "热门", sort = "popular", tag = ""),
    ManwaTab(key = "chinese", label = "中文作品", sort = "recent", tag = "chinese"),
    ManwaTab(key = "japanese", label = "日文作品", sort = "recent", tag = "japanese"),
    ManwaTab(key = "english", label = "英文作品", sort = "recent", tag = "english"),
)

internal val baoziTabs = listOf(
    ManwaTab(key = "popular", label = "全部漫画", sort = "", tag = "popular"),
    ManwaTab(key = "latest", label = "最新上架", sort = "", tag = "latest"),
)

/** 嬉皮公开目录与排行。 */
val hipmhTabs: List<ManwaTab> = listOf(
    ManwaTab(key = "home", label = "推荐", sort = "", tag = "home"),
    ManwaTab(key = "weekly", label = "本周热门", sort = "", tag = "weekly"),
    ManwaTab(key = "popular", label = "人气排行", sort = "", tag = "popular"),
    ManwaTab(key = "latest", label = "最新上架", sort = "", tag = "latest"),
    ManwaTab(key = "cn", label = "国漫", sort = "", tag = "cn"),
    ManwaTab(key = "ko", label = "韩漫", sort = "", tag = "ko"),
    ManwaTab(key = "completed", label = "完结", sort = "", tag = "completed"),
)

/**
 * 横排可滚动的分类 tab 栏。
 *
 * 用 Material3 的 ScrollableTabRow，滚动与点击手势互不冲突（手写的 horizontalScroll + clickable
 * 在触屏上容易把点击吞成滚动，导致「点了没反应」）。
 *
 * @param labels 每个 tab 的显示名
 * @param selectedIndex 当前选中下标（-1 表示无选中）
 * @param onSelect 点击回调
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManwaTabBar(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val primary = MaterialTheme.colorScheme.primary
        val normal = MaterialTheme.colorScheme.onSurfaceVariant
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) primary.copy(alpha = 0.15f) else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = if (selected) primary else normal,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}
