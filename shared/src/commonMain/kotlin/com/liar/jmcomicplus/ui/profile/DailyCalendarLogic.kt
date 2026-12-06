package com.liar.jmcomicplus.ui.profile

import com.liar.jmcomicplus.data.model.CheckInRecord
import com.liar.jmcomicplus.data.model.DailyCheckInfo

data class DailyCalendarCell(
    val day: Int?,
    val signed: Boolean = false,
    val bonus: Boolean = false,
    val today: Boolean = false,
)

data class DailyCalendarMonth(
    val year: Int,
    val month: Int,
    val cells: List<DailyCalendarCell>,
)

fun dailyRewardCycleProgress(streak: Int): Int {
    if (streak <= 0) return 0
    return (streak - 1) % 7 + 1
}

fun cleanDailyEventName(eventName: String?, month: Int): String? {
    val normalized = eventName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return normalized
        .replace(Regex("""^${month}月[\s·._-]*"""), "")
        .trim()
        .takeIf { it.isNotEmpty() }
}

fun currentDailyStreak(
    info: DailyCheckInfo,
    nowEpochSeconds: Long,
): Int {
    val signedDates = info.records
        .asSequence()
        .filter { it.signed }
        .mapNotNull { record -> normalizeRecordDate(record, nowEpochSeconds) }
        .toSet()
    if (signedDates.isEmpty()) return 0

    var cursor = if (nowEpochSeconds / 86_400L in signedDates) {
        nowEpochSeconds / 86_400L
    } else {
        nowEpochSeconds / 86_400L - 1
    }
    var streak = 0
    while (cursor in signedDates) {
        streak++
        cursor--
    }
    return streak
}

fun currentMonthCalendar(
    info: DailyCheckInfo,
    nowEpochSeconds: Long,
): DailyCalendarMonth {
    val todayEpochDay = nowEpochSeconds / 86_400L
    val (year, month, _) = civilFromEpochDay(todayEpochDay)
    val firstEpochDay = epochDayFromCivil(year, month, 1)

    val leading = ((firstEpochDay % 7) + 3 + 7) % 7
    val days = daysInMonth(year, month)

    val records = info.records.mapNotNull { record ->
        val day = record.date.substringAfterLast('-').toIntOrNull() ?: return@mapNotNull null
        day to record
    }.toMap()

    val cells = buildList {
        repeat(leading.toInt()) { add(DailyCalendarCell(null)) }
        for (day in 1..days) {
            val record = records[day]
            add(
                DailyCalendarCell(
                    day = day,
                    signed = record?.signed == true,
                    bonus = record?.bonus == true,
                    today = firstEpochDay + day - 1 == todayEpochDay,
                ),
            )
        }
        while (size % 7 != 0 || size < 42) add(DailyCalendarCell(null))
    }
    return DailyCalendarMonth(year, month, cells)
}

private fun normalizeRecordDate(record: CheckInRecord, nowEpochSeconds: Long): Long? {
    val date = record.date.trim()
    if (date.isBlank()) return null
    val parts = date.take(10).split('-')
    return when {
        parts.size == 3 -> {
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            epochDayFromCivil(y, m, d)
        }
        else -> {

            val (year, month, _) = civilFromEpochDay(nowEpochSeconds / 86_400L)
            date.toIntOrNull()
                ?.takeIf { it in 1..31 }
                ?.let { day -> epochDayFromCivil(year, month, day) }
        }
    }
}

private fun civilFromEpochDay(epochDay: Long): Triple<Int, Int, Int> {
    val z = epochDay + 719_468L
    val era = (if (z >= 0) z else z - 146_096L) / 146_097L
    val doe = z - era * 146_097L
    val yoe = (doe - doe / 1_460L + doe / 36_524L - doe / 146_096L) / 365L
    val y = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
    val mp = (5L * doy + 2L) / 153L
    val d = doy - (153L * mp + 2L) / 5L + 1L
    val m = if (mp < 10L) mp + 3L else mp - 9L
    val year = (if (m <= 2L) y + 1L else y).toInt()
    return Triple(year, m.toInt(), d.toInt())
}

private fun epochDayFromCivil(year: Int, month: Int, day: Int): Long {
    var y = year.toLong()
    val m = month.toLong()
    if (m <= 2L) y -= 1L
    val era = (if (y >= 0) y else y - 399L) / 400L
    val yoe = y - era * 400L
    val mp = if (m > 2L) m - 3L else m + 9L
    val doy = (153L * mp + 2L) / 5L + day - 1L
    val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
    return era * 146_097L + doe - 719_468L
}

private fun isLeapYear(year: Int): Boolean =
    year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

private fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeapYear(year)) 29 else 28
    else -> 30
}
