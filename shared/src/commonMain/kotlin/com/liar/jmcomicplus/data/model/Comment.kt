package com.liar.jmcomicplus.data.model

data class Comment(
    val id: Int,
    val userId: Int,
    val username: String,
    val nickname: String,

    val avatar: String,
    val content: String,
    val time: String,
    val likeCount: Int,
    val spoiler: Boolean,
    val replys: List<Comment> = emptyList(),
)

data class CommentPage(
    val comments: List<Comment>,
    val total: Int,
)
