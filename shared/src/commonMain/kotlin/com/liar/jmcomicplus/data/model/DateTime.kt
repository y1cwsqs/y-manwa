package com.liar.jmcomicplus.data.model

import com.liar.jmcomicplus.data.network.currentEpochSeconds

fun currentLocalDate(): String = formatEpochDate(currentEpochSeconds())

fun formatEpochDate(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    val z = epochSeconds / 86_400L + 719_468L
    val era = (if (z >= 0) z else z - 146_096L) / 146_097L
    val doe = z - era * 146_097L
    val yoe = (doe - doe / 1_460L + doe / 36_524L - doe / 146_096L) / 365L
    val year = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
    val monthIndex = (5L * doy + 2L) / 153L
    val day = doy - (153L * monthIndex + 2L) / 5L + 1L
    val month = if (monthIndex < 10L) monthIndex + 3L else monthIndex - 9L
    val actualYear = if (month <= 2L) year + 1L else year
    return "${actualYear.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
}
