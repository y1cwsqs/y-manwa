package com.liar.jmcomicplus.data.model

enum class SearchCategory(val apiValue: Int, val label: String) {
    General(0, "站內搜尋"),
    Work(1, "作品"),
    Author(2, "作者"),
    Tag(3, "標籤"),
    Character(4, "登場人物"),
}

enum class SearchType(val apiValue: String, val label: String) {
    Photos("photos", "成人A漫"),
    Videos("videos", "H動漫"),
    Movies("movies", "小電影"),
    Blogs("blogs", "紳夜食堂"),
}

enum class SearchOrder(val apiValue: String, val label: String) {
    Newest("mr", "最新"),
    MostCollected("mv", "最多收藏"),
    MostLiked("tf", "最多愛心"),
}

data class SearchDiscovery(
    val hotKeywords: List<String> = emptyList(),
    val categories: List<SearchCategory> = SearchCategory.entries,
    val types: List<SearchType> = SearchType.entries,
)
