package com.liar.jmcomicplus.ui.sourcepicker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.ui.navigation.ContentSourceEntry
import com.liar.jmcomicplus.ui.navigation.contentSourceEntries
import com.liar.jmcomicplus.ui.navigation.contentSourceName
import com.liar.jmcomicplus.ui.navigation.PICA_WEB_SOURCE
import com.liar.jmcomicplus.ui.navigation.BAOZI_MANGA_SOURCE
import com.liar.jmcomicplus.ui.navigation.isOfficialWebSource
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor

/**
 * 各内容源的品牌主色（用于彩色圆角图标与选中态点缀）。
 * 与动态主题无关，属于源的身份标识色，可被列表/抽屉/个人页等复用。
 */
fun sourceAccent(id: String): Color = when (id) {
    "manwa" -> Color(0xFF7C5CFC)     // 漫蛙 · 紫
    "manga18fx" -> Color(0xFF3B82F6) // Manga18FX · 蓝
    ComicSources.WNACG -> Color(0xFFDD7421) // 绅士漫画 · 橙
    ComicSources.NHENTAI -> Color(0xFFE43875)
    ComicSources.NICECAT -> Color(0xFF2B8EBB)
    ComicSources.NOYMANGA -> Color(0xFFAF621F)
    PICA_WEB_SOURCE -> Color(0xFFCC5D97)
    BAOZI_MANGA_SOURCE -> Color(0xFFB6652F)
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

/**
 * 双列内容源选择器。默认按自定义顺序显示；名称排序与搜索不改写该顺序。
 *
 * @param currentSourceId 当前已选源 id（来自 AppSettings.activeSource），为空表示未选。
 * @param onConfirm 点击「进入漫画」时回传选中的源 id。
 * @param onDismiss 作为弹层/二级页打开时提供返回；为 null 则作为根页面不显示返回键。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ContentSourcePickerScreen(
    currentSourceId: String? = null,
    onConfirm: (String) -> Unit = {},
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    usage: Map<String, Long> = emptyMap(),
    onChooseProxyNode: (() -> Unit)? = null,
    sourceOrder: List<String> = emptyList(),
    onSourceOrderChange: (List<String>) -> Unit = {},
) {
    var selectedId by remember { mutableStateOf(currentSourceId) }
    var sortByName by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showLineSheet by remember { mutableStateOf(false) }

    // Let the Manwa sheet handle Back first. Otherwise use the same destination as the header arrow.
    BackHandler(enabled = !showLineSheet && onDismiss != null) { onDismiss?.invoke() }

    fun confirmSource(id: String) {
        if (contentSourceEntries.none { it.id == id && it.available }) return
        if (id == ComicSources.WNACG) {
            val proxy = ProxyController.state.value
            if (proxy.supported && !proxy.enabled && !proxy.busy) ProxyController.setEnabled(true)
        }
        onConfirm(id)
    }

    val order = remember(sourceOrder) { restoreSourceOrder(contentSourceEntries.map { it.id }, sourceOrder) }
    val entries = remember(order, sortByName, searchQuery) {
        val byId = contentSourceEntries.associateBy { it.id }
        order.mapNotNull(byId::get)
            .filter { it.name.contains(searchQuery.trim(), true) || it.domain.contains(searchQuery.trim(), true) }
            .let { if (sortByName) it.sortedBy { e -> e.name } else it }
    }
    val canReorder = !sortByName && searchQuery.isBlank() && !showLineSheet

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(wallpaperPageColor(MaterialTheme.colorScheme.background))
            .safeDrawingPadding(),
    ) {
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

            SourceGrid(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                entries = entries,
                selectedId = selectedId,
                usage = usage,
                canReorder = canReorder,
                onMove = { from, to ->
                    val next = moveSource(order, from, to)
                    if (next != order) onSourceOrderChange(next)
                },
                onSelect = { id ->
                    selectedId = id
                    if (id == ComicSources.MANWA) showLineSheet = true
                    else if (isOfficialWebSource(id) || id in setOf(ComicSources.MANGA18FX, ComicSources.WNACG,
                            ComicSources.NHENTAI, ComicSources.NICECAT, ComicSources.NOYMANGA)) confirmSource(id)
                },
            )

            ConfirmBar(
                selectedName = selectedId?.let(::contentSourceName),
                onConfirm = {
                    when (selectedId) {
                        "manwa" -> showLineSheet = true
                        else -> selectedId?.let(::confirmSource)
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
            onChooseProxyNode = onChooseProxyNode,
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
                label = if (sortByName) "名称排序" else "自定义排序",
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

private data class SourceDrag(val source: String, val position: Offset, val target: String?)

private fun LazyGridLayoutInfo.sourceAt(position: Offset): String? {
    if (position.x < 0 || position.x >= viewportSize.width || position.y < 0 || position.y >= viewportSize.height) return null
    return visibleItemsInfo.firstOrNull { item ->
        position.x >= item.offset.x && position.x < item.offset.x + item.size.width &&
            position.y >= item.offset.y && position.y < item.offset.y + item.size.height
    }?.key as? String
}

@Composable
private fun SourceGrid(
    entries: List<ContentSourceEntry>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    usage: Map<String, Long>,
    canReorder: Boolean,
    onMove: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val grid = rememberLazyGridState()
    var drag by remember(canReorder) { mutableStateOf<SourceDrag?>(null) }
    val latestMove by rememberUpdatedState(onMove)
    val haptics = LocalHapticFeedback.current
    val edge = with(LocalDensity.current) { 44.dp.toPx() }
    val maxStep = with(LocalDensity.current) { 11.dp.toPx() }

    // Keep destinations below the fold reachable without releasing the long-press drag.
    LaunchedEffect(drag?.source, grid) {
        while (drag != null) {
            withFrameNanos { }
            val current = drag ?: break
            val viewport = grid.layoutInfo.viewportSize
            if (viewport.height == 0 || current.position.x !in 0f..viewport.width.toFloat()) continue
            val distance = when {
                current.position.y < edge -> current.position.y - edge
                current.position.y > viewport.height - edge -> current.position.y - (viewport.height - edge)
                else -> 0f
            }
            val step = (distance / edge).coerceIn(-1f, 1f) * maxStep
            if (step != 0f && grid.scrollBy(step) != 0f) {
                val latest = drag ?: break
                drag = latest.copy(target = grid.layoutInfo.sourceAt(latest.position))
            }
        }
    }

    Column(modifier) {
        val movingName = drag?.let { contentSourceName(it.source) }
        Text(
            text = when {
                movingName != null -> "移动 $movingName，松手放置"
                canReorder -> "${entries.size} 个漫画源 · 长按卡片拖动排序"
                else -> "${entries.size} 个漫画源 · 自定义排序下可拖动"
            },
            modifier = Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (entries.isEmpty()) Text("没有匹配的漫画源", style = MaterialTheme.typography.bodyMedium)
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = grid,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().then(if (!canReorder) Modifier else Modifier.pointerInput(grid, haptics) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { point ->
                        grid.layoutInfo.sourceAt(point)?.let { id ->
                            drag = SourceDrag(id, point, id)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onDrag = { change, _ ->
                        drag?.let { current ->
                            change.consume()
                            drag = current.copy(position = change.position, target = grid.layoutInfo.sourceAt(change.position))
                        }
                    },
                    onDragEnd = {
                        val completed = drag
                        drag = null
                        completed?.target?.let { latestMove(completed.source, it) }
                    },
                    onDragCancel = { drag = null },
                )
            }),
        ) {
            itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                val actions = if (!canReorder) emptyList() else buildList {
                    entries.getOrNull(index - 1)?.let { previous ->
                        add(CustomAccessibilityAction("前移一位") { latestMove(entry.id, previous.id); true })
                    }
                    entries.getOrNull(index + 1)?.let { next ->
                        add(CustomAccessibilityAction("后移一位") { latestMove(entry.id, next.id); true })
                    }
                }
                SourceTile(
                    entry = entry,
                    selected = entry.id == selectedId,
                    dragging = drag?.source == entry.id,
                    target = drag?.target == entry.id,
                    usageSeconds = usage[entry.id] ?: 0L,
                    onClick = { onSelect(entry.id) },
                    modifier = Modifier.animateItem().semantics { customActions = actions },
                )
            }
        }
    }
}

@Composable
private fun SourceTile(
    entry: ContentSourceEntry,
    selected: Boolean,
    dragging: Boolean,
    target: Boolean,
    usageSeconds: Long,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().clickable(enabled = entry.available, role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (target) 2.dp else 1.dp,
            if (target || dragging || selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        color = if (target || selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = 108.dp).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SourceIcon(glyph = sourceGlyph(entry.id, entry.name), accent = sourceAccent(entry.id), size = 28.dp)
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selected) Icon(Icons.Filled.Check, contentDescription = "已选择", modifier = Modifier.size(14.dp))
            }
            Text(
                text = when {
                    entry.id == ComicSources.NICECAT -> "原生目录 · 官网阅读"
                    entry.id == BAOZI_MANGA_SOURCE -> "官网阅读 · 直连"
                    entry.webOnly -> "官网阅读"
                    entry.available -> "可用"
                    else -> "即将上线"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (entry.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatUsageDuration(usageSeconds),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
