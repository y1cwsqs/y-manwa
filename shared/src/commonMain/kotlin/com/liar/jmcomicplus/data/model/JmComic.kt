package com.liar.jmcomicplus.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ComicChapter(
    val id: Long,
    val title: String,
    val pageCount: Int = 0,
    val sort: Int = 0,
)

@Serializable
data class JmComic(
    val id: Int,
    val name: String,
    val authorList: List<String> = emptyList(),
    val description: String = "",
    val readCount: Int = 0,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val tagList: List<String> = emptyList(),

    val roleList: List<String> = emptyList(),

    val workList: List<String> = emptyList(),
    val uploader: String = "",
    val relatedComics: List<RelatedComic> = emptyList(),
    val isFavorite: Boolean = false,
    val isLiked: Boolean = false,
    val coverUrl: String = "",

    val createdAt: Long = 0,

    val updateAt: Long = 0,

    val addedAt: Long = 0,

    val lastReadAt: Long = 0,
    val chapters: List<ComicChapter> = emptyList(),
)

@Serializable
data class RelatedComic(
    val id: Int,
    val name: String,
    val author: String = "",
    val coverUrl: String = "",
)

data class HomeCategory(
    val id: String,
    val title: String,
    val comics: List<JmComic>,
)

data class ScheduleDay(
    val weekday: String,
    val comics: List<JmComic>,
)
