package com.liar.jmcomicplus.data.model

data class ComicCategory(
    val id: String,
    val name: String,
    val slug: String,
    val totalAlbums: String = "",
    val type: String = "",
    val subCategories: List<ComicCategory> = emptyList(),
)

data class ComicCategories(
    val categories: List<ComicCategory> = emptyList(),
    val tagList: List<String> = emptyList(),
)

enum class CategoryOrder(val apiValue: String, val label: String) {
    Newest("", "最新"),
    MostLiked("tf", "最多爱心"),
    Rank("mv", "总排行"),
    MonthRank("mv_m", "月排行"),
    WeekRank("mv_w", "周排行"),
    DayRank("mv_t", "日排行"),
}
