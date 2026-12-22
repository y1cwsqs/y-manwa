package com.liar.jmcomicplus.data.model

data class WatchHistoryPage(
    val comics: List<JmComic> = emptyList(),
    val total: Int = 0,
)

data class FavoritePage(
    val comics: List<JmComic> = emptyList(),
    val total: Int = 0,
    val reportedTotal: Int? = total,
    val completeRows: Boolean = true,
)

data class CheckInRecord(
    val date: String,
    val signed: Boolean,
    val bonus: Boolean,
)

data class DailyCheckInfo(
    val dailyId: Int = 0,
    val eventName: String = "",
    val threeDaysCoin: Int = 0,
    val threeDaysExperience: Int = 0,
    val sevenDaysCoin: Int = 0,
    val sevenDaysExperience: Int = 0,
    val currentProgress: Int = 0,
    val records: List<CheckInRecord> = emptyList(),
)
