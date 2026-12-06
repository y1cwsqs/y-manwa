package com.liar.jmcomicplus.data.model

data class SearchResult(
    val comics: List<JmComic>,
    val total: Int,
    val redirectComic: JmComic? = null,
)
