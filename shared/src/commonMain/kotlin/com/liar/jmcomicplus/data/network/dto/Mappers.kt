package com.liar.jmcomicplus.data.network.dto

import com.liar.jmcomicplus.data.model.ComicCategories
import com.liar.jmcomicplus.data.model.ComicCategory
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.Comment
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.RelatedComic

fun buildCoverUrl(imageHost: String, comicId: String, image: String = ""): String {
    if (imageHost.isBlank()) return ""
    val host = imageHost.trimEnd('/')
    val rawImage = image.trim()
    if (rawImage.startsWith("http://") || rawImage.startsWith("https://")) return rawImage
    val imagePath = rawImage.trimStart('/')
    if (imagePath.startsWith("media/")) return "$host/$imagePath"
    val fileName = imagePath.ifBlank { "${comicId}_3x4.jpg" }
    return "$host/media/albums/$fileName"
}

fun ComicItemDto.toJmComic(imageHost: String): JmComic = JmComic(
    id = id.toIntOrNull() ?: 0,
    name = name,
    authorList = listOf(author).filter { it.isNotBlank() },
    description = description.orEmpty(),
    isFavorite = is_favorite,
    isLiked = liked,
    updateAt = update_at,
    coverUrl = buildCoverUrl(imageHost, id, image),
)

fun ComicDetailDto.toJmComic(imageHost: String): JmComic = JmComic(
    id = id,
    name = name,
    authorList = author.filter { it.isNotBlank() },
    description = description,
    readCount = total_views,
    likeCount = likes,
    commentCount = comment_total,
    tagList = tags.filter { it.isNotBlank() },
    roleList = actors.filter { it.isNotBlank() },
    workList = works.filter { it.isNotBlank() },
    uploader = uploader.trim(),
    relatedComics = related_list.mapNotNull { related ->
        related.id.toIntOrNull()?.let { relatedId ->
            RelatedComic(
                id = relatedId,
                name = related.name,
                author = related.author,
                coverUrl = buildCoverUrl(imageHost, related.id),
            )
        }
    },
    isFavorite = is_favorite,
    isLiked = liked,
    createdAt = created_at,
    updateAt = update_at,
    coverUrl = buildCoverUrl(imageHost, id.toString()),

    chapters = series
        .mapIndexed { index, chapter ->
            ComicChapter(
                id = chapter.id.toLongOrNull() ?: 0L,
                title = chapter.displayName(index),
                sort = chapter.sort.takeIf { it.isNotBlank() }?.toIntOrNull()
                    ?: chapter.displayOrder.takeIf { it.isNotBlank() }?.toIntOrNull()
                    ?: 0,
            )
        }
        .distinctBy { it.id to it.title }
        .sortedWith(
            compareBy<ComicChapter> { it.sort.takeIf { sort -> sort > 0 } ?: Int.MAX_VALUE }
                .thenBy { it.id },
        )
        .ifEmpty {
            // 单话作品没有 series，章节 id 就是相册 id；补一条，让详情也能直接开始阅读。
            if (total_photos > 0) {
                listOf(
                    ComicChapter(
                        id = id.toLong(),
                        title = "第1话",
                        pageCount = total_photos,
                        sort = 1,
                    ),
                )
            } else {
                emptyList()
            }
        },
)

private fun SeriesItemDto.displayName(index: Int): String {
    name?.decodeHtml()?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
    title?.decodeHtml()?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
    val order = sort.takeIf { it.isNotBlank() } ?: displayOrder.takeIf { it.isNotBlank() }
    order?.trim()?.let { return "第${it}话" }
    return "第${index + 1}话"
}

fun String.decodeHtml(): String = buildString(length) {
    var i = 0
    while (i < this@decodeHtml.length) {
        val amp = this@decodeHtml.indexOf('&', i)
        if (amp < 0 || amp + 1 >= this@decodeHtml.length) {
            append(this@decodeHtml, i, this@decodeHtml.length)
            break
        }
        val semicolon = this@decodeHtml.indexOf(';', amp)
        if (semicolon < 0 || semicolon - amp > 12) {
            append(this@decodeHtml, i, amp + 1)
            i = amp + 1
            continue
        }
        val entity = this@decodeHtml.substring(amp + 1, semicolon)
        val decoded = when {
            entity == "amp" -> "&"
            entity == "lt" -> "<"
            entity == "gt" -> ">"
            entity == "quot" -> "\""
            entity == "apos" -> "'"
            entity == "nbsp" -> " "
            entity.startsWith("#x", ignoreCase = true) ->
                entity.substring(2).toIntOrNull(16)?.let(::codePointToString)
            entity.startsWith("#") ->
                entity.substring(1).toIntOrNull()?.let(::codePointToString)
            else -> null
        }
        if (decoded != null) {
            append(decoded)
            i = semicolon + 1
        } else {
            append(this@decodeHtml, i, amp + 1)
            i = amp + 1
        }
    }
}

fun CategoryListDto.toComicCategories(): ComicCategories = ComicCategories(
    categories = categories.map { it.toComicCategory() },
    tagList = blocks.flatMap { it.content }.filter { it.isNotBlank() },
)

private fun CategoryItemDto.toComicCategory(): ComicCategory = ComicCategory(
    id = id,
    name = name.ifBlank { slug },
    slug = slug,
    totalAlbums = total_albums,
    type = type,
    subCategories = subCategories.map { it.toComicCategory() },
)

fun CommentDto.toComment(imageHost: String): Comment = Comment(
    id = cid.toIntOrNull() ?: 0,
    userId = uid.toIntOrNull() ?: 0,
    username = username,
    nickname = nickname.ifBlank { username },
    avatar = if (photo.isBlank()) {
        ""
    } else {
        "${imageHost.trimEnd('/')}/media/users/$photo"
    },
    content = content.stripHtmlTags(),
    time = addtime,
    likeCount = likes.toIntOrNull() ?: 0,
    spoiler = spoiler == "1",
    replys = replys.map { it.toComment(imageHost) },
)

private fun String.stripHtmlTags(): String = replace(HTML_TAG_REGEX, "").trim()

private fun codePointToString(codePoint: Int): String? =
    if (codePoint in 0..0x10FFFF && codePoint !in 0xD800..0xDFFF) {
        if (codePoint <= Char.MAX_VALUE.code) {
            codePoint.toChar().toString()
        } else {
            val adjusted = codePoint - 0x10000
            val high = (adjusted / 0x400 + 0xD800).toChar()
            val low = (adjusted % 0x400 + 0xDC00).toChar()
            "$high$low"
        }
    } else {
        null
    }

private val HTML_TAG_REGEX = Regex("<[^>]*>")
