package com.liar.jmcomicplus.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.common_go_login
import com.liar.jmcomicplus.generated.resources.common_retry
import com.liar.jmcomicplus.generated.resources.daily_bonus_hint
import com.liar.jmcomicplus.generated.resources.daily_checked
import com.liar.jmcomicplus.generated.resources.daily_checked_today
import com.liar.jmcomicplus.generated.resources.daily_check_in
import com.liar.jmcomicplus.generated.resources.daily_checking
import com.liar.jmcomicplus.generated.resources.daily_cycle_hint
import com.liar.jmcomicplus.generated.resources.daily_cycle_title
import com.liar.jmcomicplus.generated.resources.daily_need_login
import com.liar.jmcomicplus.generated.resources.daily_reward_format
import com.liar.jmcomicplus.generated.resources.daily_signed_day
import com.liar.jmcomicplus.generated.resources.daily_streak_days
import com.liar.jmcomicplus.generated.resources.daily_streak_days_short
import com.liar.jmcomicplus.generated.resources.daily_weekday_labels
import com.liar.jmcomicplus.ui.components.ContainedLoading
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
@Composable
fun DailyCheckScreen(
    onNavigateToLogin: () -> Unit,
    viewModel: DailyCheckViewModel = viewModel { DailyCheckViewModel(AppContainer.repository) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    when {
        !uiState.isLoggedIn -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.daily_need_login))
                Button(onClick = onNavigateToLogin) { Text(stringResource(Res.string.common_go_login)) }
            }
        }
        uiState.isLoading && uiState.info == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ContainedLoading()
        }
        uiState.isError && uiState.info == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(uiState.errorMessage)
                Button(onClick = viewModel::load) { Text(stringResource(Res.string.common_retry)) }
            }
        }
        else -> DailyCheckContent(
            info = uiState.info ?: com.liar.jmcomicplus.data.model.DailyCheckInfo(),
            isCheckingIn = uiState.isCheckingIn,
            actionMessage = uiState.actionMessage,
            onCheckIn = viewModel::checkIn,
        )
    }
}

@Composable
private fun DailyCheckContent(
    info: com.liar.jmcomicplus.data.model.DailyCheckInfo,
    isCheckingIn: Boolean,
    actionMessage: String,
    onCheckIn: () -> Unit,
) {
    val now = currentEpochSeconds()
    val month = currentMonthCalendar(info, now)
    val streak = currentDailyStreak(info, now)
    val cycleProgress = dailyRewardCycleProgress(streak)
    val todaySigned = month.cells.any { it.today && it.signed }
    val listState = rememberLazyListState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .mouseDragScroll(Orientation.Vertical, listState),
        state = listState,
        contentPadding = PaddingValues(start = 18.dp, top = 18.dp, end = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item(key = "daily-title") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = buildString {
                        append("${month.month}月")
                        cleanDailyEventName(info.eventName, month.month)?.let {
                            append(" · ")
                            append(it)
                        }
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(Res.string.daily_streak_days, streak),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "daily-calendar") {
            DailyCalendar(month)
        }
        item(key = "daily-progress") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(Res.string.daily_cycle_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "$cycleProgress/7",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.size(10.dp))
                    LinearProgressIndicator(
                        progress = { cycleProgress / 7f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.size(16.dp))
                    DailyRewardMilestone(
                        day = 3,
                        coin = info.threeDaysCoin,
                        experience = info.threeDaysExperience,
                        achieved = cycleProgress >= 3,
                    )
                    Spacer(modifier = Modifier.size(12.dp))
                    DailyRewardMilestone(
                        day = 7,
                        coin = info.sevenDaysCoin,
                        experience = info.sevenDaysExperience,
                        achieved = cycleProgress >= 7,
                    )
                    Spacer(modifier = Modifier.size(12.dp))
                    Text(
                        text = stringResource(Res.string.daily_cycle_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item(key = "daily-action") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onCheckIn,
                    enabled = !isCheckingIn && !todaySigned,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            isCheckingIn -> stringResource(Res.string.daily_checking)
                            todaySigned -> stringResource(Res.string.daily_checked_today)
                            else -> stringResource(Res.string.daily_check_in)
                        },
                    )
                }
                if (actionMessage.isNotBlank()) {
                    Text(
                        text = actionMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyRewardMilestone(
    day: Int,
    coin: Int,
    experience: Int,
    achieved: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (achieved) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (achieved) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = stringResource(Res.string.daily_signed_day, day),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            } else {
                Text(
                    text = day.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.daily_streak_days_short, day),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(Res.string.daily_reward_format, coin, experience),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DailyCalendar(month: DailyCalendarMonth) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            stringResource(Res.string.daily_weekday_labels).forEach { label ->
                Text(
                    text = label.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        month.cells.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    day.today -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    day.signed -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    else -> MaterialTheme.colorScheme.surface
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        day.day?.let {
                            Text(
                                text = it.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (day.signed) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = stringResource(Res.string.daily_checked),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .size(12.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (day.bonus) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = stringResource(Res.string.daily_bonus_hint),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .size(11.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
