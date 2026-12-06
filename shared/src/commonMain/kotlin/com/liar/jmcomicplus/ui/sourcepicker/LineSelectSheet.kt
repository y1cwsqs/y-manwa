package com.liar.jmcomicplus.ui.sourcepicker

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.di.AppContainer

/** 延迟分级阈值（ms）：按漫蛙海外站实测定（实测 400–800ms），<500 绿、500–1000 橙、>1000 红、无响应灰。 */
private const val DELAY_GREEN = 500
private const val DELAY_ORANGE = 1000

private val Green = Color(0xFF34C759)
private val Orange = Color(0xFFFF9500)
private val Red = Color(0xFFFF3B30)
private val Grey = Color(0xFF9E9E9E)

/**
 * 线路选择弹层：点漫蛙后弹出。
 * 三态：测速中（骨架屏） → 可选（延迟列表 + 颜色分级） → 自动优选（自动选最低延迟）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineSelectSheet(
    onDismiss: () -> Unit,
    onConfirmed: (String) -> Unit,
) {
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var delays by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var measuring by remember { mutableStateOf(true) }
    // 自动优选状态读自设置（持久化，跨启动生效）
    var autoSelect by remember { mutableStateOf(settings.manwaAutoSelect) }
    var selectedHost by remember { mutableStateOf(settings.manwaHost) }

    // 打开即测速一次
    LaunchedEffect(Unit) {
        measuring = true
        delays = ManwaApi.measureAllLines()
        measuring = false
    }

    // 首次测速完成后，默认选中延迟最低的可用线路（之后尊重用户手动选择）
    var initialPicked by remember { mutableStateOf(false) }
    LaunchedEffect(delays) {
        if (!initialPicked && delays.isNotEmpty()) {
            initialPicked = true
            val best = delays.filterValues { it > 0 }.minByOrNull { it.value }
            if (best != null) selectedHost = best.key
        }
    }

    // 自动优选：开关打开或延迟刷新后，自动选最低延迟线路
    LaunchedEffect(autoSelect, delays) {
        if (autoSelect && delays.isNotEmpty()) {
            val best = delays.filterValues { it > 0 }.minByOrNull { it.value }
            if (best != null) selectedHost = best.key
        }
    }

    // 排序：可用线路按延迟升序在前，超时/未测在后
    val orderedLines = remember(delays) {
        ManwaApi.lines.sortedWith(
            compareBy(
                { (delays[it.baseUrl] ?: Int.MAX_VALUE) < 0 },
                { delays[it.baseUrl] ?: Int.MAX_VALUE },
            ),
        )
    }
    val bestHost = delays.filterValues { it > 0 }.minByOrNull { it.value }?.key

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp)
                .padding(top = 16.dp, bottom = 24.dp),
        ) {
            // 顶部：来源信息
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("🐸", fontSize = 26.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "漫蛙",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "已接入 · 可用",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "关闭")
                }
            }

            Spacer(Modifier.height(14.dp))

            // 自动优选开关
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.FlashOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "自动优选线路",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "始终连接当前延迟最低的线路",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoSelect,
                        onCheckedChange = { on ->
                            autoSelect = on
                            AppContainer.repository.updateSettings { it.copy(manwaAutoSelect = on) }
                        },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // 标题行
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "选择线路",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "延迟越低越流畅",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))

            if (measuring) {
                MeasuringPlaceholder()
            } else {
                orderedLines.forEach { line ->
                    val delay = delays[line.baseUrl]
                    val selected = selectedHost == line.baseUrl
                    LineSheetRow(
                        label = line.label,
                        delay = delay,
                        selected = selected,
                        isBest = line.baseUrl == bestHost,
                        onClick = {
                            if (!autoSelect) selectedHost = line.baseUrl
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }

            Spacer(Modifier.height(12.dp))

            // 底部提示
            val usable = selectedHost.isNotBlank() &&
                (delays[selectedHost] ?: -1) >= 0 && !measuring
            Text(
                text = when {
                    measuring -> "正在测速，请稍候…"
                    autoSelect -> "已自动选择延迟最低的官方线路"
                    else -> "自动优选将默认选择延迟最低的线路"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))

            // 确认按钮
            val enabled = usable && !measuring
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (enabled) {
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary,
                                ),
                            )
                        } else {
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.surfaceVariant,
                                ),
                            )
                        },
                    )
                    .clickable(enabled = enabled) {
                        val target = selectedHost.ifBlank {
                            bestHost ?: ManwaApi.lines.first().baseUrl
                        }
                        AppContainer.repository.updateSettings {
                            it.copy(manwaHost = target, manwaUseProxy = false)
                        }
                        ManwaApi.configure(target, false)
                        onConfirmed(target)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (enabled) "确认使用该线路" else "测速完成后可选择线路",
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** 测速中：环形加载 + 骨架屏 5 条。 */
@Composable
private fun MeasuringPlaceholder() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier.size(72.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(72.dp),
                strokeWidth = 5.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                imageVector = Icons.Filled.Speed,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = "正在测速…",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "正在检测各线路延迟，请稍候",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        repeat(5) {
            SkeletonRow()
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SkeletonRow() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.28f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
    }
}

@Composable
private fun LineSheetRow(
    label: String,
    delay: Int?,
    selected: Boolean,
    isBest: Boolean,
    onClick: () -> Unit,
) {
    val isTimeout = delay != null && delay < 0
    val accent = delayColor(delay)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (label.contains("manwa.me")) Icons.Filled.CellTower else Icons.Filled.Dns,
                contentDescription = null,
                tint = if (isTimeout) Grey else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isTimeout) Grey else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = statusText(delay, isBest),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isTimeout) Grey else {
                        if (isBest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Text(
                text = delayText(delay),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier.size(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "已选择",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Transparent),
                    )
                }
            }
        }
    }
}

private fun delayText(delay: Int?): String = when {
    delay == null -> "…"
    delay < 0 -> "超时"
    else -> "${delay} ms"
}

private fun delayColor(delay: Int?): Color = when {
    delay == null -> Grey
    delay < 0 -> Grey
    delay < DELAY_GREEN -> Green
    delay <= DELAY_ORANGE -> Orange
    else -> Red
}

private fun statusText(delay: Int?, isBest: Boolean): String = when {
    delay == null -> "测速中"
    delay < 0 -> "连接失败"
    isBest -> "推荐 · 稳定"
    delay <= DELAY_ORANGE -> "已接入"
    else -> "波动较大"
}
