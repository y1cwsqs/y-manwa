package com.liar.jmcomicplus.data.network.noymanga

import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val ID_OFFSET = 400_000_000L
private val bookIds = 1L..99_999_999L
internal const val NOY_MANGA_MAX_SEARCH_PAGE = 5_000
private const val SEARCH_PAGE_SIZE = 20
internal const val NOY_MANGA_MAX_JSON_BYTES = 2L * 1024 * 1024
private const val COVER_ORIGIN = "https://img.noymanga.com"
private val coverPattern = Regex("https://img\\.noymanga\\.com/([1-9][0-9]{0,7})/m1\\.webp")
private val homeTags = setOf("favDay", "readDay", "fs", "proportion")
private val spaces = Regex("\\s+")

internal fun noyMangaBookId(id: Long): Int? {
    // Validate before arithmetic to avoid overflow for arbitrary Long inputs.
    if (id !in -499_999_999L..-400_000_001L) return null
    return (-id - ID_OFFSET).toInt()
}

internal fun noyMangaComicId(bookId: Long): Int? =
    bookId.takeIf { it in bookIds }?.let { -(ID_OFFSET + it).toInt() }

internal fun noyMangaCoverUrl(url: String): String? =
    url.takeIf { it.length <= 64 && coverPattern.matches(it) }

internal fun isNoyMangaHomeTag(tag: String): Boolean = tag in homeTags

internal fun noyMangaMimeMatches(header: String?, expected: String): Boolean =
    header?.substringBefore(';')?.trim()?.equals(expected, ignoreCase = true) == true

internal enum class NoyMangaStatus { OK, LOGIN, REJECTED, UNKNOWN }

internal enum class NoyMangaPayloadIssue { MALFORMED, LOGIN_REQUIRED, REJECTED, UNAVAILABLE }

internal class NoyMangaPayloadException(val issue: NoyMangaPayloadIssue) : IllegalStateException()

internal fun parseNoyMangaResponse(text: String): JsonObject {
    if (text.length.toLong() > NOY_MANGA_MAX_JSON_BYTES || !withinJsonDepthLimit(text)) malformed()
    return try {
        Json.parseToJsonElement(text) as? JsonObject ?: malformed()
    } catch (_: SerializationException) {
        malformed()
    }
}

/** Bound recursive JSON parsing independently of the streaming byte limit. */
private fun withinJsonDepthLimit(text: String): Boolean {
    var depth = 0
    var insideString = false
    var escaped = false
    for (c in text) {
        if (insideString) {
            when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == '"' -> insideString = false
            }
        } else {
            when (c) {
                '"' -> insideString = true
                '{', '[' -> if (++depth > 64) return false
                '}', ']' -> if (--depth < 0) return false
            }
        }
    }
    return !insideString && depth == 0
}

internal fun noyMangaStatus(payload: JsonObject): NoyMangaStatus = when (payload.string("status")) {
    "ok" -> NoyMangaStatus.OK
    "login" -> NoyMangaStatus.LOGIN
    "error", "danger" -> NoyMangaStatus.REJECTED
    else -> NoyMangaStatus.UNKNOWN
}

internal fun parseNoyMangaHome(payload: JsonObject, tag: String): ManwaListPage {
    requireOk(payload)
    if (!isNoyMangaHomeTag(tag)) malformed()
    val entries = payload[tag] as? JsonArray ?: malformed()
    if (entries.size > 100) malformed()
    return ManwaListPage(entries.mapNotNull { (it as? JsonObject)?.homeBook() }.distinctBy { it.id }, hasMore = false)
}

internal fun parseNoyMangaSearch(payload: JsonObject, page: Int): ManwaListPage {
    requireOk(payload)
    if (page !in 1..NOY_MANGA_MAX_SEARCH_PAGE) malformed()
    val count = payload.integer("count")?.takeIf { it >= 0 } ?: malformed()
    val entries = payload["data"] as? JsonArray ?: malformed()
    val offset = (page - 1L) * SEARCH_PAGE_SIZE
    if (entries.size > SEARCH_PAGE_SIZE || (entries.isNotEmpty() && offset + entries.size > count)) malformed()
    val comics = entries.mapNotNull { (it as? JsonObject)?.searchBook() }.distinctBy { it.id }
    // A contradictory empty/gated page must not trigger an unbounded scan for a displayable result.
    val hasMore = comics.isNotEmpty() && page < NOY_MANGA_MAX_SEARCH_PAGE && count > offset + SEARCH_PAGE_SIZE
    return ManwaListPage(comics, hasMore)
}

internal fun parseNoyMangaDetail(payload: JsonObject, expectedBookId: Int): JmComic {
    requireOk(payload)
    val book = payload["book"] as? JsonObject ?: malformed()
    val info = book["info"] as? JsonObject ?: malformed()
    // Fail closed on identity mismatches or missing, nonnumeric, or nonzero Adult.
    if (info.integer("Bid") != expectedBookId.toLong() || info.integer("Adult") != 0L) {
        throw NoyMangaPayloadException(NoyMangaPayloadIssue.UNAVAILABLE)
    }
    // The response also contains comments, account details, recommendations without a verified
    // Adult field, and chapters. None of that is necessary for the native metadata view.
    return info.homeBook() ?: malformed()
}

private fun requireOk(payload: JsonObject) {
    when (noyMangaStatus(payload)) {
        NoyMangaStatus.OK -> Unit
        NoyMangaStatus.LOGIN -> throw NoyMangaPayloadException(NoyMangaPayloadIssue.LOGIN_REQUIRED)
        NoyMangaStatus.REJECTED -> throw NoyMangaPayloadException(NoyMangaPayloadIssue.REJECTED)
        NoyMangaStatus.UNKNOWN -> malformed()
    }
}

private fun JsonObject.homeBook(): JmComic? {
    if (integer("Adult") != 0L) return null
    val bookId = integer("Bid") ?: return null
    val comicId = noyMangaComicId(bookId) ?: return null
    return JmComic(
        id = comicId,
        name = text("Bookname", 250) ?: return null,
        authorList = listOfNotNull(text("Author", 160)),
        description = text("Description", 4_000).orEmpty(),
        readCount = counter("Views"),
        likeCount = counter("Favorites"),
        tagList = text("Ptag", 1_000)?.split(spaces)?.asSequence()?.filter { it.isNotBlank() }
            ?.map { it.take(80) }?.distinct()?.take(30)?.toList().orEmpty(),
        coverUrl = "$COVER_ORIGIN/$bookId/m1.webp",
        updateAt = timestamp("Time"),
        chapters = emptyList(),
    )
}

private fun JsonObject.searchBook(): JmComic? {
    if (string("source") != "book" || integer("adult") != 0L) return null
    val bookId = integer("id") ?: return null
    val comicId = noyMangaComicId(bookId) ?: return null
    return JmComic(
        id = comicId,
        name = text("name", 250) ?: return null,
        authorList = listOfNotNull(text("author", 160)),
        description = text("description", 4_000).orEmpty(),
        readCount = counter("views"),
        likeCount = counter("favorites"),
        tagList = (this["tags"] as? JsonArray)?.asSequence()?.take(100)?.mapNotNull {
            (it as? JsonPrimitive)?.takeIf { item -> item.isString }?.content?.displayText(80)
        }?.distinct()?.take(30)?.toList().orEmpty(),
        coverUrl = "$COVER_ORIGIN/$bookId/m1.webp",
        updateAt = timestamp("time"),
        chapters = emptyList(),
    )
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.integer(key: String): Long? {
    val token = (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.content ?: return null
    if (token.length > 20) return null
    return token.toLongOrNull()?.takeIf { it.toString() == token }
}

private fun JsonObject.text(key: String, limit: Int): String? = string(key)?.displayText(limit)

private fun String.displayText(limit: Int): String? =
    take(limit).filter { !it.isISOControl() || it == '\n' }.trim().takeIf { it.isNotEmpty() }

private fun JsonObject.counter(key: String): Int =
    integer(key)?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt() ?: 0

private fun JsonObject.timestamp(key: String): Long =
    integer(key)?.takeIf { it in 1L..253_402_300_799L } ?: 0L

private fun malformed(): Nothing = throw NoyMangaPayloadException(NoyMangaPayloadIssue.MALFORMED)
