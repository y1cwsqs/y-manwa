package com.liar.jmcomicplus.data.network.baozi

import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import io.ktor.http.takeFrom

internal const val BAOZI_BASE = "https://www.baozimh.com"
private val pageHosts = setOf("www.baozimh.com", "baozimh.com", "cn.bzmgcn.com")
private val mediaHost = Regex("""(?:static(?:-[a-z0-9-]+)?|s[1-9][0-9]*(?:-[a-z0-9-]+)?)\.(?:baozimh|baozicdn|bzmgcn)\.com""")
private const val SLUG = "[a-zA-Z0-9][a-zA-Z0-9_.-]{0,179}"
private val comicSlug = Regex(SLUG)
private val comicPath = Regex("/comic/($SLUG)/?")
private val chapterPath = Regex("""/comic/chapter/($SLUG)/(\d{1,9})_(\d{1,9})(?:[_-]\d{1,9})?\.html""")
private val chapterKey = Regex("""($SLUG)/(\d{1,9})_(\d{1,9})""")
private val rasterSuffix = Regex("""\.(?:jpe?g|png|webp|avif|gif)$""", RegexOption.IGNORE_CASE)

internal fun isBaoziSlug(slug: String): Boolean = comicSlug.matches(slug)

internal data class BaoziChapterRef(val slug: String, val section: Int, val slot: Int) {
    init {
        require(isBaoziSlug(slug) && section in 0..999_999_999 && slot in 0..999_999_999)
    }

    val key: String get() = "$slug/${section}_$slot"

    companion object {
        fun fromKey(key: String): BaoziChapterRef? = chapterKey.matchEntire(key)?.toChapter()
    }
}

private fun MatchResult.toChapter() = BaoziChapterRef(groupValues[1], groupValues[2].toInt(), groupValues[3].toInt())

internal val Url.baoziPath: String get() = encodedPath.ifEmpty { "/" }.let { path ->
    (if (path.startsWith("/amp/")) path.removePrefix("/amp") else path).trimEnd('/').ifEmpty { "/" }
}

internal fun Url.baoziComicSlug(): String? = comicPath.matchEntire(baoziPath)?.groupValues?.get(1)

internal fun Url.baoziChapterRef(): BaoziChapterRef? {
    // Validate the chapter's public identity. Do not reconstruct or change opaque query values.
    val identityKeys = setOf("comic_id", "section_slot", "chapter_slot")
    if (identityKeys.any { (parameters.getAll(it)?.size ?: 0) > 1 }) return null
    chapterPath.matchEntire(baoziPath)?.let { match ->
        val chapter = match.toChapter()
        return chapter.takeIf {
            (parameters["comic_id"]?.let { it == chapter.slug } ?: true) &&
                (parameters["section_slot"]?.let { it.toSlot() == chapter.section } ?: true) &&
                (parameters["chapter_slot"]?.let { it.toSlot() == chapter.slot } ?: true)
        }
    }
    if (baoziPath != "/user/page_direct") return null
    val slug = parameters["comic_id"]?.takeIf(::isBaoziSlug) ?: return null
    val section = parameters["section_slot"].toSlot() ?: return null
    val slot = parameters["chapter_slot"].toSlot() ?: return null
    return BaoziChapterRef(slug, section, slot)
}

private fun String?.toSlot(): Int? = this?.takeIf { it.length in 1..9 && it.all { digit -> digit in '0'..'9' } }?.toIntOrNull()

internal fun baoziBrowseUrl(tag: String, page: Int): Url? = when {
    page < 1 -> null
    tag == "featured" && page == 1 -> Url("$BAOZI_BASE/")
    tag == "latest" && page == 1 -> Url("$BAOZI_BASE/list/new")
    tag == "featured" || tag == "latest" -> null
    else -> Url("$BAOZI_BASE/classify?page=$page")
}

internal fun baoziSearchUrl(keyword: String): Url = Url("$BAOZI_BASE/search?q=${keyword.encodeURLParameter()}")

internal fun baoziPageUrl(value: String, base: Url? = null): Url? =
    resolveHttps(value, base)?.takeIf { it.host.lowercase() in pageHosts }

internal fun baoziImageUrl(value: String, base: Url? = null, chapter: Boolean = false): Url? =
    resolveHttps(value, base)?.takeIf { url ->
        val host = url.host.lowercase()
        val path = url.encodedPath
        val segments = runCatching { url.segments }.getOrNull() ?: return@takeIf false
        (host in pageHosts || mediaHost.matches(host)) && rasterSuffix.containsMatchIn(path) &&
            (path.startsWith("/scomic/") || (!chapter && path.startsWith("/cover/"))) &&
            segments.none { it == "." || it == ".." || '/' in it || '\\' in it || it.any(Char::isISOControl) }
    }

/** No DNS/mirror substitution, authentication, HTTP downgrade, special port or lookalike host. */
private fun resolveHttps(value: String, base: Url?): Url? {
    val address = value.trim().substringBefore('#')
    if (address.isEmpty() || address.any { it <= ' ' || it == '\u007f' || it == '\\' }) return null
    if (base == null && !address.startsWith("https://", ignoreCase = true)) return null
    val url = try {
        if (base == null) Url(address) else URLBuilder(base).apply {
            encodedParameters.clear()
            trailingQuery = false
            takeFrom(if (address.startsWith('?')) base.encodedPath.ifEmpty { "/" } + address else address)
        }.build()
    } catch (_: Exception) {
        return null
    }
    return url.takeIf { it.protocol == URLProtocol.HTTPS && it.port == 443 && it.user == null && it.password == null }
}
