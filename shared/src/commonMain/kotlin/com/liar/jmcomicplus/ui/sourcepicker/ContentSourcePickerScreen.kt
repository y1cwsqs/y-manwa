package com.liar.jmcomicplus.ui.sourcepicker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liar.jmcomicplus.ui.navigation.ContentSourceEntry
import com.liar.jmcomicplus.ui.navigation.contentSourceEntries
import com.liar.jmcomicplus.ui.navigation.contentSourceName

/**
 * 各内容源的品牌主色（用于彩色圆角图标与选中态点缀）。
 * 与动态主题无关，属于源的身份标识色，可被列表/抽屉/个人页等复用。
 */
fun sourceAccent(id: String): Color = when (id) {
    "manwa" -> Color(0xFF7C5CFC)     // 漫蛙 · 紫
    "manga18fx" -> Color(0xFF3B82F6) // Manga18FX · 蓝
    "mangaball" -> Color(0xFF8B5CF6) // MangaBall · 紫罗兰
    "jm18" -> Color(0xFFEF4444)      // 禁漫天堂 · 红
    "hipmh" -> Color(0xFF14B8A6)     // 嬉皮漫画 · 青
    else -> Color(0xFF7C5CFC)
}

/** 把累计使用秒数格式化为「累计 X」的可读文本。 */
fun formatUsageDuration(seconds: Long): String = when {
    seconds <= 0L -> "尚未使用"
    seconds < 60L -> "累计 ${seconds}秒"
    seconds < 3600L -> "累计 ${seconds / 60}分钟"
    seconds < 86400L -> "累计 ${seconds / 3600}小时${(seconds % 3600) / 60}分"
    else -> "累计 ${seconds / 86400}天${(seconds % 86400) / 3600}小时"
}

/** 内容源图标字符：漫蛙用青蛙 emoji，其余用名称首字。 */
fun sourceGlyph(id: String, name: String): String = if (id == "manwa") "🐸" else name.take(1)

/** 内容源彩色首字头像，可在任何展示源的场景复用（抽屉 / 列表 / 个人页）。 */
@Composable
fun SourceIcon(
    glyph: String,
    accent: Color,
    size: Dp = 44.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            color = accent,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.4f).sp,
        )
    }
}

/** 内容分组筛选：仅保留漫画分组（小说/动画已移除）。 */
private enum class SourceFilter(val label: String) {
    All("全部"), Comic("漫画");

    fun matches(entry: ContentSourceEntry): Boolean = when (this) {
        All -> true
        Comic -> entry.group == "漫画内容"
    }
}

/**
 * 「选择内容」全屏页：按分组（漫画内容 / 动画内容）列出当前项目已接入的内容源，
 * 单选一个源后点击「进入漫画」确认。视觉还原设计稿的卡片式分组、胶囊分段筛选、
 * 单选圆圈与底部渐变主按钮。
 *
 * @param currentSourceId 当前已选源 id（来自 AppSettings.activeSource），为空表示未选。
 * @param onConfirm 点击「进入漫画」时回传选中的源 id。
 * @param onDismiss 作为弹层/二级页打开时提供返回；为 null 则作为根页面不显示返回键。
 */
@Composable
fun ContentSourcePickerScreen(
    currentSourceId: String? = null,
    onConfirm: (String) -> Unit = {},
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    usage: Map<String, Long> = emptyMap(),
) {
    var selectedId by remember { mutableStateOf(currentSourceId) }
    var filter by remember { mutableStateOf(SourceFilter.All) }
    var sortByName by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showLineSheet by remember { mutableStateOf(false) }

    val entries = remember(filter, sortByName, searchQuery) {
        contentSourceEntries
            .filter { filter.matches(it) }
            .filter { it.name.contains(searchQuery, true) || it.domain.contains(searchQuery, true) }
            .let { if (sortByName) it.sortedBy { e -> e.name } else it }
    }
    val groups = entries.groupBy { it.group }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val isWide = maxWidth > 600.dp

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 600.dp)
                .fillMaxSize(),
        ) {
            PickerHeader(
                onDismiss = onDismiss,
                searchVisible = searchVisible,
                searchQuery = searchQuery,
                onSearchQuery = { searchQuery = it },
                onToggleSearch = {
                    searchVisible = !searchVisible
                    if (!searchVisible) searchQuery = ""
                },
                sortByName = sortByName,
                onToggleSort = { sortByName = !sortByName },
            )

            GroupFilterBar(filter = filter, onSelect = { filter = it })

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                groups.forEach { (groupName, list) ->
                    item(key = groupName) {
                        SourceGroupCard(
                            groupName = groupName,
                            entries = list,
                            selectedId = selectedId,
                            onSelect = { id ->
                                selectedId = id
                                // 点漫蛙：先弹线路选择层，确认线路后再进入
                                if (id == "manwa") showLineSheet = true
                            },
                            usage = usage,
                        )
                    }
                }
            }

            ConfirmBar(
                selectedName = selectedId?.let(::contentSourceName),
                onConfirm = {
                    // 漫蛙必须先确认线路；其他源直接进入
                    if (selectedId == "manwa") {
                        showLineSheet = true
                    } else {
                        selectedId?.let(onConfirm)
                    }
                },
            )
        }
    }

    if (showLineSheet) {
        LineSelectSheet(
            onDismiss = { showLineSheet = false },
            onConfirmed = {
                showLineSheet = false
                onConfirm("manwa")
            },
        )
    }
}

@Composable
private fun PickerHeader(
    onDismiss: (() -> Unit)?,
    searchVisible: Boolean,
    searchQuery: String,
    onSearchQuery: (String) -> Unit,
    onToggleSearch: () -> Unit,
    sortByName: Boolean,
    onToggleSort: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onDismiss != null) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "选择内容",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Y生漫画 · 内容源",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "🍃 Y生漫画",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleSmall,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionChip(
                icon = Icons.Outlined.Sort,
                label = if (sortByName) "名称排序" else "排序",
                active = sortByName,
                onClick = onToggleSort,
            )
            Spacer(Modifier.width(8.dp))
            ActionChip(
                icon = Icons.Outlined.Search,
                label = "搜索",
                active = searchVisible,
                onClick = onToggleSearch,
            )
        }

        AnimatedVisibility(visible = searchVisible) {
            TextField(
                value = searchQuery,
                onValueChange = onSearchQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("搜索内容源…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
            )
        }
    }
}

@Composable
private fun ActionChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = contentColor)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = contentColor)
        }
    }
}

@Composable
private fun GroupFilterBar(
    filter: SourceFilter,
    onSelect: (SourceFilter) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(SourceFilter.All, SourceFilter.Comic).forEach { f ->
                val selected = f == filter
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(f) },
                ) {
                    Text(
                        text = f.label,
                        textAlign = TextAlign.Center,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SourceGroupCard(
    groupName: String,
    entries: List<ContentSourceEntry>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    usage: Map<String, Long> = emptyMap(),
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = groupName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "共 ${entries.size} 个源",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.Filled.FilterList,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
            entries.forEachIndexed { index, entry ->
                SourceRow(
                    entry = entry,
                    selected = entry.id == selectedId,
                    onClick = { onSelect(entry.id) },
                    usageSeconds = usage[entry.id] ?: 0L,
                )
                if (index != entries.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = 76.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SourceRow(
    entry: ContentSourceEntry,
    selected: Boolean,
    onClick: () -> Unit,
    usageSeconds: Long = 0L,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                } else {
                    Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceIcon(glyph = sourceGlyph(entry.id, entry.name), accent = sourceAccent(entry.id))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (entry.available) "已接入 · 可用" else "即将上线",
                style = MaterialTheme.typography.bodySmall,
                color = if (entry.available) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        Text(
            text = formatUsageDuration(usageSeconds),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = if (selected) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (selected) "已选择" else "未选择",
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun ConfirmBar(
    selectedName: String?,
    onConfirm: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = selectedName?.let { "已选择：$it" } ?: "请选择内容源",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary,
                            ),
                        ),
                    )
                    .clickable(enabled = selectedName != null, onClick = onConfirm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "进入",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
