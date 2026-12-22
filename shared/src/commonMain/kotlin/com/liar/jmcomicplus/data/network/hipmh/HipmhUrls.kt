package com.liar.jmcomicplus.data.network.hipmh

import io.ktor.http.Url
import io.ktor.http.URLProtocol
import io.ktor.http.encodeURLParameter

internal const val HIPMH_SITE = "https://m.hipmh.com"
private const val HIPMH_DATA = "https://hipapi1.s3file.top"
internal const val HIPMH_COVER = "https://cover.s3imgs.top"
internal const val HIPMH_MAX_LIST_PAGE = 100
internal const val HIPMH_CHAPTER_PAGE_SIZE = 50
internal const val HIPMH_MAX_CHAPTER_PAGES = 100

private val midPattern = Regex("bTo[A-Za-z0-9_]{1,29}")
private val workPattern = Regex("(bTo[A-Za-z0-9_]{1,29})(?:-[A-Za-z0-9][A-Za-z0-9_-]{0,219})?")
private val hidPattern = Regex("[A-Za-z0-9][A-Za-z0-9_-]{1,179}")
private val coverPath = Regex("""/[a-zA-Z0-9_-]{1,40}/(?:horizontal|vertical)/[a-zA-Z0-9_-]{1,1000}\.(?:webp|jpe?g|png|avif|gif)""", RegexOption.IGNORE_CASE)
private val allowedPath = Regex("""/[a-zA-Z0-9_./-]*""")

internal fun isHipmhMid(key: String): Boolean = midPattern.matches(key)

/** Public work URLs and API card IDs may append different slugs to the same opaque work key. */
internal fun hipmhWorkKey(value: String): String? = workPattern.matchEntire(value)?.groupValues?.get(1)

/** The scoped public catalogue supplies this opaque reference. No reader URL is derived from it. */
internal data class HipmhChapterRef(val workKey: String, val hid: String) {
    init {
        require(isHipmhMid(workKey) && hidPattern.matches(hid))
    }

    companion object {
        fun parse(workKey: String, hid: String): HipmhChapterRef? =
            runCatching { HipmhChapterRef(workKey, hid) }.getOrNull()
    }
}

internal enum class HipmhListFormat { HTML, SEARCH, CATALOG }
internal data class HipmhListRequest(val url: Url, val format: HipmhListFormat)

internal fun hipmhBrowse(tag: String, sort: String, page: Int): HipmhListRequest? {
    if (page !in 1..HIPMH_MAX_LIST_PAGE) return null
    val rankPath = when (tag) {
        "weekly" -> "/weekly"
        "popular", "popularity" -> "/popularity"
        else -> null
    }
    if (rankPath != null) return HipmhListRequest(Url("$HIPMH_SITE$rankPath?page=$page"), HipmhListFormat.HTML)
    if (tag in setOf("", "home", "featured")) {
        return if (page == 1) HipmhListRequest(Url("$HIPMH_SITE/"), HipmhListFormat.HTML) else null
    }

    val (key, value) = when (tag) {
        "cn" -> "category" to "2"
        "ko" -> "category" to "1"
        "wu-xia" -> "genre" to "39"
        "xi-tong" -> "genre" to "67"
        "mao-xian" -> "genre" to "38"
        "yi-neng" -> "genre" to "51"
        "ju-qing" -> "genre" to "3"
        "gong-dou" -> "genre" to "44"
        "ni-xi" -> "genre" to "32"
        "gao-fen-han-man" -> "tag" to "69"
        "completed" -> "status" to "completed"
        "latest", "all", "updated", "explore" -> "" to ""
        else -> error("不支持的嬉皮漫画分类")
    }
    val category = if (key.isEmpty()) "" else "$key=$value&"
    val order = when {
        tag == "latest" -> "latest"
        sort in setOf("popular", "latest", "updated") -> sort
        else -> "updated"
    }
    return HipmhListRequest(
        Url("$HIPMH_DATA/v1/mangas?${category}sort=$order&page=$page&per_page=18"),
        HipmhListFormat.CATALOG,
    )
}

internal fun hipmhSearch(query: String, page: Int): HipmhListRequest = HipmhListRequest(
    Url("$HIPMH_DATA/v1/search?q=${query.encodeURLParameter()}&page=$page&page_size=20"),
    HipmhListFormat.SEARCH,
)

internal fun hipmhDetail(workKey: String): Url {
    require(isHipmhMid(workKey))
    return Url("$HIPMH_SITE/works/$workKey")
}

internal fun hipmhChapterCatalog(workKey: String, page: Int): Url {
    require(isHipmhMid(workKey) && page in 1..HIPMH_MAX_CHAPTER_PAGES)
    return Url("$HIPMH_DATA/v1/manga/chapters?mid=$workKey&page=$page&per_page=$HIPMH_CHAPTER_PAGE_SIZE&order=asc")
}

internal fun hipmhCover(value: String): Url? {
    val address = when {
        value.startsWith('/') && !value.startsWith("//") -> "$HIPMH_COVER$value"
        value.startsWith("https://", ignoreCase = true) -> value
        else -> return null
    }
    return hipmhResolve(address, Url(HIPMH_COVER))?.takeIf {
        it.host.equals("cover.s3imgs.top", ignoreCase = true) && coverPath.matches(it.encodedPath) &&
            it.parameters.isEmpty() && !it.trailingQuery
    }
}

internal fun hipmhPageWorkKey(value: String, address: Url): String? = hipmhResolve(value, address)?.let {
    if (it.host != "m.hipmh.com" || !it.encodedPath.startsWith("/works/") || !it.parameters.isEmpty() || it.trailingQuery) null
    else hipmhWorkKey(it.encodedPath.removePrefix("/works/"))
}

internal fun hipmhSameResource(initial: Url, next: Url): Boolean {
    if (next.host != initial.host || next.trailingQuery || next.parameters.names() != initial.parameters.names() ||
        initial.parameters.names().any { initial.parameters.getAll(it) != next.parameters.getAll(it) }
    ) return false
    val work = hipmhPageWorkKey(initial.toString(), initial)
    return if (work != null) hipmhPageWorkKey(next.toString(), initial) == work
    else initial.encodedPath.ifEmpty { "/" } == next.encodedPath.ifEmpty { "/" }
}

internal fun hipmhResolve(value: String, base: Url): Url? {
    if (value.isEmpty() || value.length > 3072 || value.any { it <= ' ' || it == '\u007f' || it in "\\#" }) return null
    val address = when {
        value.startsWith("https://", ignoreCase = true) -> value
        value.startsWith("//") -> "https:$value"
        value.startsWith('/') -> "https://${base.host}$value"
        value.startsWith('?') -> "https://${base.host}${base.encodedPath.ifEmpty { "/" }}$value"
        else -> return null
    }
    val rawPath = address.substringAfter("://").substringBefore('?').substringAfter('/', "").let { "/$it" }
    if (!allowedPath.matches(rawPath) || rawPath.split('/').any { it == "." || it == ".." }) return null
    val url = runCatching { Url(address) }.getOrNull() ?: return null
    return url.takeIf { it.protocol == URLProtocol.HTTPS && it.port == 443 && it.user == null && it.password == null }
}
