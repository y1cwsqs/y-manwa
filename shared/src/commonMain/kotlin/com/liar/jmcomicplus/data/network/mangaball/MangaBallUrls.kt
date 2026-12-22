package com.liar.jmcomicplus.data.network.mangaball

import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url

internal const val MANGABALL_BASE = "https://mangaball.net"
internal const val MANGABALL_PAGE_SIZE = 24
private const val COVER_BASE = "https://bulbasaur.poke-black-and-white.net/covers/"

private val objectId = Regex("[0-9a-f]{24}")
private val segment = Regex("[a-zA-Z0-9._~-]+")
private val imageExtension = Regex("\\.(?:jpe?g|png|webp|avif|gif)$", RegexOption.IGNORE_CASE)
private val storageHosts = setOf("bulbasaur.poke-black-and-white.net", "chikorita.red-and-blue.net")
private val types = setOf("manga", "manhwa", "manhua")

// MangaBall's public tag IDs, as used by its maintained Keiyoushi source (December 2026).
private val tags = mapOf(
    "hentai" to "68bfceaf4dbc442a26519889",
    "school-life" to "685148d015e8b86aae68e4e7",
    "supernatural" to "685148db15e8b86aae68e528",
    "magic" to "685148d715e8b86aae68e509",
    "martial-arts" to "6851490615e8b86aae68e5c2",
    "reincarnation" to "685146c5f3ed681c80f257e1",
    "harem" to "685146c5f3ed681c80f257e8",
    "romance" to "685148cf15e8b86aae68e4db",
    "comedy" to "685146c5f3ed681c80f257e5",
    "drama" to "685148cf15e8b86aae68e4dd",
    "fantasy" to "685146c5f3ed681c80f257ea",
    "action" to "685146c5f3ed681c80f257e3",
    "adventure" to "685146c5f3ed681c80f257e6",
    "isekai" to "685146c5f3ed681c80f257e9",
    "wuxia" to "6851490715e8b86aae68e5c3",
    "sci-fi" to "685148cf15e8b86aae68e4da",
    "horror" to "685148da15e8b86aae68e520",
    "full-color" to "685148d615e8b86aae68e502",
    "3d" to "6a0026ba63a8d384c0a4be13",
)

internal fun isMangaBallRemoteId(id: String): Boolean = objectId.matches(id)

internal fun mangaBallListUrl(page: Int, tag: String = "", sort: String = "", keyword: String = ""): Url {
    require(page >= 1) { "无效的 MangaBall 页码" }
    require(tag in tags || tag in types || tag in setOf("", "home", "latest", "popular")) { "无效的 MangaBall 分类" }
    require(keyword.length <= 200) { "MangaBall 搜索关键词过长" }
    val order = when {
        tag == "popular" -> "views"
        sort in setOf("views", "lastupdate", "rating", "created_at") -> sort
        keyword.isBlank() -> "lastupdate"
        else -> null // Omitting sort lets the public API apply relevance to keyword results.
    }
    return URLBuilder("$MANGABALL_BASE/api/v1/title/search-advanced").apply {
        parameters.append("page", page.toString())
        parameters.append("limit", MANGABALL_PAGE_SIZE.toString())
        parameters.append("tag_mode", "AND")
        parameters.append("adult_mode", "all")
        if (order != null) {
            parameters.append("sort_by", order)
            parameters.append("sort_order", "desc")
        }
        if (keyword.isNotBlank()) parameters.append("keyword", keyword)
        if (tag in types) parameters.append("type", tag)
        tags[tag]?.let { parameters.append("included_tags", it) }
    }.build()
}

internal fun mangaBallDetailUrl(remoteId: String): Url {
    require(isMangaBallRemoteId(remoteId))
    return Url("$MANGABALL_BASE/api/v1/title/detail/$remoteId")
}

internal fun mangaBallChapterUrl(remoteId: String): Url {
    require(isMangaBallRemoteId(remoteId))
    return URLBuilder("$MANGABALL_BASE/api/v1/chapter-detail").apply {
        parameters.append("chapter_id", remoteId)
    }.build()
}

internal fun mangaBallOwnCover(value: String, titleId: String): Url? {
    val path = value.trim().replace('\\', '/')
    val url = mangaBallImageUrl(if (path.startsWith("https://", ignoreCase = true)) path else "$COVER_BASE$path")
    return url?.takeIf { it.host in storageHosts && it.encodedPath.startsWith("/covers/$titleId/") }
}

internal fun mangaBallFallbackCover(value: String, titleId: String): Url? =
    mangaBallImageUrl(value)?.takeIf { it.host !in storageHosts || it.encodedPath.startsWith("/covers/$titleId/") }

/** Accept only observed image origins and paths, never use a URL from JSON as a general proxy target. */
internal fun mangaBallImageUrl(value: String): Url? {
    if (value.length !in 1..2048 || !value.startsWith("https://", ignoreCase = true) ||
        value.any { it.isWhitespace() || it.isISOControl() || it == '\\' || it == '#' }
    ) return null
    val url = runCatching { Url(value) }.getOrNull() ?: return null
    if (url.protocol != URLProtocol.HTTPS || url.port != 443 || url.user != null || url.password != null) return null
    val path = url.encodedPath
    if (!imageExtension.containsMatchIn(path)) return null
    val parts = path.removePrefix("/").split('/')
    if (parts.size < 2 || parts.any { it == "." || it == ".." || !segment.matches(it) }) return null
    val allowed = when (url.host) {
        in storageHosts -> parts.size >= 3 && parts[0] in setOf("covers", "storage") && isMangaBallRemoteId(parts[1])
        "uploads.mangadex.org" -> parts[0] == "covers"
        "cdn.mangaupdates.com" -> parts[0] == "image"
        else -> false
    }
    return url.takeIf { allowed }
}

internal fun Url.isMangaBallChapterImage(titleId: String): Boolean =
    host in storageHosts && encodedPath.startsWith("/storage/$titleId/")
