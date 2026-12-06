package com.liar.jmcomicplus.data.model

data class WeekType(
    val id: String,
    val title: String,
)

data class WeekCategory(
    val id: String,
    val title: String,
)

data class WeekData(
    val types: List<WeekType> = emptyList(),
    val categories: List<WeekCategory> = emptyList(),
)

data class ComicPage(
    val comics: List<JmComic>,
    val total: Int,
)
