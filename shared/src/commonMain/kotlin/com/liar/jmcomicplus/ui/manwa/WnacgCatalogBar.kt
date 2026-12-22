package com.liar.jmcomicplus.ui.manwa

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.data.network.wnacg.wnacgDoujinCategories
import com.liar.jmcomicplus.data.network.wnacg.wnacgRankPeriods
import com.liar.jmcomicplus.data.network.wnacg.wnacgShortCategories
import com.liar.jmcomicplus.data.network.wnacg.wnacgVolumeCategories

private val categoryGroups = listOf(wnacgDoujinCategories, wnacgVolumeCategories, wnacgShortCategories)
private val titles = mapOf(
    5 to "同人誌", 6 to "单行本", 7 to "杂志&短篇",
    1 to "汉化", 9 to "汉化", 10 to "汉化",
    12 to "日语", 13 to "日语", 14 to "日语",
    16 to "English", 17 to "English", 18 to "English",
    2 to "CG画集", 37 to "AI图集", 22 to "3D漫画", 23 to "3D·汉化", 24 to "3D·其他", 3 to "Cosplay",
)
private val periodLabels = listOf("今日", "本周", "本月", "今年")
private fun catKey(id: Int) = "category-$id"
private fun rankKey(period: String, id: Int?) = "rank-$period-${id ?: 0}"

internal val wnacgCatalogTabs = buildList {
    add(ManwaTab("home", "首页", "latest", "home"))
    add(ManwaTab("latest", "更新", "latest", ""))
    categoryGroups.flatten().forEach { id -> add(ManwaTab(catKey(id), titles.getValue(id), "latest", "$id")) }
    add(ManwaTab("korean", "韩漫", "latest", "korean"))
    for (period in wnacgRankPeriods) {
        add(ManwaTab(rankKey(period, null), "排行", "rank-$period", ""))
        categoryGroups.flatten().forEach { id ->
            add(ManwaTab(rankKey(period, id), titles.getValue(id), "rank-$period", "$id"))
        }
    }
}

@Composable
internal fun WnacgCatalogBar(selectedKey: String, koreanAvailable: Boolean, onSelect: (String) -> Unit) {
    val categoryId = selectedKey.removePrefix("category-").toIntOrNull()
    val group = categoryGroups.firstOrNull { categoryId in it }
    val ranking = selectedKey.startsWith("rank-")
    val rankFields = selectedKey.split('-')
    val rankCategory = if (ranking) rankFields.getOrNull(2)?.toIntOrNull()?.takeIf { it in titles } else null
    val rankPeriod = rankFields.getOrNull(1)?.takeIf { it in wnacgRankPeriods } ?: "week"
    val parentKey = when {
        ranking -> rankKey("week", null)
        group != null -> catKey(group.first())
        else -> selectedKey
    }
    val keys = listOf("home", "latest", catKey(5), catKey(6), catKey(7), "korean", rankKey("week", null))
    val labels = listOf("首页", "更新", "同人誌", "单行本", "杂志&短篇", if (koreanAvailable) "韩漫" else "韩漫 🔒", "排行")

    Column(Modifier.fillMaxWidth().padding(start = 6.dp)) {
        ManwaTabBar(labels, keys.indexOf(parentKey), { onSelect(keys[it]) })
        if (group != null) {
            key(group.first()) {
                WnacgChoiceRow(group.mapIndexed { index, id -> if (index == 0) "全部" else titles.getValue(id) }, group.indexOf(categoryId)) {
                    onSelect(catKey(group[it]))
                }
            }
        }
        if (ranking) {
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) {
                    WnacgChoiceRow(periodLabels, wnacgRankPeriods.indexOf(rankPeriod)) {
                        onSelect(rankKey(wnacgRankPeriods[it], rankCategory))
                    }
                }
                RankCategoryMenu(rankCategory) { onSelect(rankKey(rankPeriod, it)) }
            }
        }
    }
}

@Composable
private fun WnacgChoiceRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        ManwaTabBar(labels = labels, selectedIndex = selected, onSelect = onSelect)
    }
}

@Composable
private fun RankCategoryMenu(selected: Int?, onSelect: (Int?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    fun label(id: Int): String {
        val group = categoryGroups.first { id in it }
        val name = titles.getValue(id)
        return if (id == group.first() || id in setOf(2, 3, 22, 23, 24, 37)) name
        else "${titles.getValue(group.first())} · $name"
    }

    Box {
        TextButton(onClick = { expanded = true }) { Text(selected?.let(::label) ?: "全部分类 ▾") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 380.dp)) {
            DropdownMenuItem(text = { Text("全部分类") }, onClick = { expanded = false; onSelect(null) })
            categoryGroups.flatten().forEach { id ->
                DropdownMenuItem(text = { Text(label(id)) }, onClick = { expanded = false; onSelect(id) })
            }
        }
    }
}
