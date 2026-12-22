package com.liar.jmcomicplus.data.repository

import com.liar.jmcomicplus.data.model.DailyCheckInfo
import com.liar.jmcomicplus.data.network.ApiResult

private val fullDate = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})(?=$|[T\s])""")

private fun normalizedDate(date: String): String? {
    val fields = fullDate.find(date.trim())?.groupValues ?: return null
    return "${fields[1]}-${fields[2].padStart(2, '0')}-${fields[3].padStart(2, '0')}"
}

/** The automatic path does not publish UI events. Check the calendar before issuing a write. */
internal suspend fun runJmAutomaticCheckIn(
    enabled: Boolean,
    today: String,
    lastDate: String,
    canContinue: () -> Boolean,
    loadInfo: suspend () -> ApiResult<DailyCheckInfo>,
    recordExisting: () -> Boolean,
    submit: suspend (Int) -> ApiResult<String>,
): Boolean {
    if (!enabled || lastDate == today || !canContinue()) return false
    val info = (loadInfo() as? ApiResult.Success)?.data ?: return false
    if (!canContinue()) return false
    if (info.records.any { it.signed && normalizedDate(it.date) == today }) return recordExisting()
    return info.dailyId > 0 && submit(info.dailyId) is ApiResult.Success
}
