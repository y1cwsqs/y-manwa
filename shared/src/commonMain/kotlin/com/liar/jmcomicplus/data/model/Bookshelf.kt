package com.liar.jmcomicplus.data.model

data class BookshelfGroup(
    val id: Long,
    val name: String,
    val sortMode: BookshelfSortMode = BookshelfSortMode.UPDATED,
    val sortReversed: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

enum class BookshelfSortMode(val label: String) {
    NAME("名称"),
    UPDATED("更新时间"),
    RECENTLY_READ("最近阅读"),
}
