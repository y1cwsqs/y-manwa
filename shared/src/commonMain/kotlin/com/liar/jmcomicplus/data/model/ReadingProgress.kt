package com.liar.jmcomicplus.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ReadingProgress(
    val comicId: Int,
    val chapterId: Long,
    val pageIndex: Int,
    val updatedAt: Long = 0,
)
