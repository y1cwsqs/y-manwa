package com.liar.jmcomicplus.data.network.manga18fx

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Instant

internal const val MANGA18FX_BASE = "https://manga18fx.com"

internal data class Manga18fxCard(val slug: String, val title: String, val cover: String)
internal data class Manga18fxCategory(val key: String, val title: String)

// A detail-page genre not present in the site's global menu. Its listing was verified on the site.
internal val manga18fxExtraCategories = listOf(Manga18fxCategory("genre:smut", "Smut"))

private val anchorTag = Regex("""<a\b([^>]*)>(.*?)</a\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val imageTag = Regex("""<img\b([^>]*)>""", RegexOption.IGNORE_CASE)
private val headingTag = Regex("""<h[23]\b[^>]*>(.*?)</h[23]\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val htmlTag = Regex("""<[^>]+>""")
private val attribute = Regex("""(?:^|\s)([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""")
private const val MANGA_SLUG_PATTERN = "[a-z0-9][a-z0-9_.%-]*"
private val mangaSlug = Regex(MANGA_SLUG_PATTERN, RegexOption.IGNORE_CASE)
private val mangaLink = Regex(
    """(?:(?:https?:)?//(?:www\.)?manga18fx\.com)?/manga/($MANGA_SLUG_PATTERN)/?(?:[?#]\S*)?""",
    RegexOption.IGNORE_CASE,
)
private val imageSuffix = Regex("""\.(?:jpe?g|png|webp|avif)(?:[?#]|$)""", RegexOption.IGNORE_CASE)
private val chapterImageDirectories = setOf("online", "chapters", "uploads")
private val genreSlug = Regex("[a-z0-9][a-z0-9-]{0,99}")
private val officialHref = Regex("""(?:(?:https?:)?//(?:www\.)?manga18fx\.com)?(/(?!/)[^\s\\]*)""", RegexOption.IGNORE_CASE)
private val markup = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
private val jsonScript = Regex("""<script\b([^>]*)>(.*?)</script\s*>""", markup)
private val seriesHeading = Regex("""<h1\b[^>]*>(.*?)</h1\s*>""", markup)
private val brandedTitle = Regex("""<title\b[^>]*>\s*(?:Read\s+)?([^<]+?)\s+-\s+Manga18FX\s*</title\s*>""", markup)

internal fun isManga18fxSlug(value: String): Boolean = mangaSlug.matches(value)

internal fun manga18fxBrowseUrl(tag: String, page: Int): String? {
    if (page < 1) return null
    return when (tag) {
        "", "home", "today" -> if (page == 1) "$MANGA18FX_BASE/" else "$MANGA18FX_BASE/page/$page"
        "raw" -> "$MANGA18FX_BASE/manhwa-raw" + if (page == 1) "" else "/$page"
        "popular" -> "$MANGA18FX_BASE/hot-manga" + if (page == 1) "" else "?page=$page"
        else -> {
            val slug = tag.removePrefix("genre:")
            if (slug == tag || !genreSlug.matches(slug)) return null
            "$MANGA18FX_BASE/manga-genre/$slug" + if (page == 1) "" else "/$page"
        }
    }
}

internal fun manga18fxSearchUrl(encodedKeyword: String, page: Int): String =
    "$MANGA18FX_BASE/search?q=$encodedKeyword" + if (page == 1) "" else "&page=$page"

internal fun parseManga18fxCategories(html: String): List<Manga18fxCategory> =
    parseCategoryLinks(html, includeSpecial = true)

internal fun parseManga18fxDetailCategories(html: String): List<Manga18fxCategory> =
    elementsWithClass(html, "div", "genres-content").flatMap { parseCategoryLinks(it.body, includeSpecial = false) }
        .distinctBy { it.key }.toList()

/** Prefer the visible series title; the document title adds SEO text and may contain hyphens in the name. */
internal fun parseManga18fxDetailTitle(html: String): String? =
    elementsWithClass(html, "div", "post-title").firstNotNullOfOrNull { element ->
        seriesHeading.find(element.body)?.groupValues?.get(1)?.let(::plainText)?.takeIf(String::isNotBlank)
    } ?: brandedTitle.find(html)?.groupValues?.get(1)?.let(::plainText)?.takeIf(String::isNotBlank)

private fun parseCategoryLinks(html: String, includeSpecial: Boolean): List<Manga18fxCategory> = anchorTag.findAll(html)
    .mapNotNull { anchor ->
        val attrs = attributes(anchor.groupValues[1])
        val path = officialPath(attrs["href"])?.trimEnd('/') ?: return@mapNotNull null
        val slug = path.removePrefix("/manga-genre/")
        val key = when {
            path != slug && genreSlug.matches(slug) -> "genre:$slug"
            includeSpecial && path == "/manhwa-raw" -> "raw"
            includeSpecial && path == "/hot-manga" -> "popular"
            else -> return@mapNotNull null
        }
        val title = plainText(anchor.groupValues[2]).ifBlank { attrs["title"]?.let(::unescapeManga18fxHtml).orEmpty() }
        if (title.isBlank()) null else Manga18fxCategory(key, title)
    }.distinctBy { it.key }.toList()

internal fun manga18fxHasNextPage(html: String, page: Int): Boolean = elementsWithClass(html, "div", "blog-pager")
    .flatMap { elementsWithClass(it.body, "li", "next") }
    .filter { "disabled" !in it.classes }
    .any { next ->
        anchorTag.findAll(next.body).any { anchor ->
            val attrs = attributes(anchor.groupValues[1])
            attrs["data-page"]?.toIntOrNull() == page && officialPath(attrs["href"]) != null
        }
    }

internal fun hasManga18fxListing(html: String): Boolean = latestListing(html) != null

private fun latestListing(html: String): Element? = elementsWithClass(html, "div", "listupd")
    .firstOrNull { "trending-block" !in it.classes }

internal fun parseManga18fxListing(html: String): List<Manga18fxCard> =
    latestListing(html)?.let { parseManga18fxCards(it.body) }.orEmpty()

internal fun parseManga18fxUpdateCandidates(html: String): List<Manga18fxCard> = latestListing(html)
    ?.let { listing ->
        elementsWithClass(listing.body, "div", "page-item")
            .flatMap { parseManga18fxCards(it.body).asSequence() }.distinctBy { it.slug }.toList()
    }.orEmpty()

internal fun manga18fxLocalDay(epochSeconds: Long, utcOffsetSeconds: Int): Long =
    (epochSeconds + utcOffsetSeconds).floorDiv(86_400L)

/** The site duplicates series metadata on chapter pages; read only the identified WebPage on the series URL. */
internal fun parseManga18fxSeriesUpdatedAt(html: String, slug: String): Instant? {
    val path = "/manga/$slug"
    for (match in jsonScript.findAll(html)) {
        val type = attributes(match.groupValues[1])["type"]
        if (!type.equals("application/ld+json", ignoreCase = true)) continue
        val node = runCatching { Json.parseToJsonElement(match.groupValues[2]) }.getOrNull() as? JsonObject ?: continue
        val entries = (node["@graph"] as? JsonArray)?.filterIsInstance<JsonObject>() ?: listOf(node)
        for (entry in entries) {
            if (entry.string("@type") != "WebPage") continue
            val page = officialPath(entry.string("@id"))?.removeSuffix("#webpage")?.trimEnd('/')
                ?: officialPath(entry.string("url"))?.trimEnd('/')
            if (page != path) continue
            entry.string("dateModified")?.let { runCatching { Instant.parse(it) }.getOrNull() }?.let { return it }
        }
    }
    return null
}

private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun officialPath(url: String?): String? = url?.let(::unescapeManga18fxHtml)
    ?.let { officialHref.matchEntire(it)?.groupValues?.get(1) }

private data class Element(val classes: List<String>, val body: String)

private fun elementsWithClass(html: String, tag: String, className: String): Sequence<Element> =
    elements(html, tag, className)

// These containers contain nested div/span elements; a non-greedy regex on the closing tag truncates them.
private fun elements(html: String, tag: String, className: String? = null): Sequence<Element> = sequence {
    val pattern = Regex("""<(/?)$tag\b([^>]*)>""", RegexOption.IGNORE_CASE)
    var start = pattern.find(html)
    while (start != null) {
        val opening = start
        val classes = attributes(opening.groupValues[2])["class"].orEmpty().split(Regex("\\s+"))
        if (opening.groupValues[1].isEmpty() && (className == null || className in classes)) {
            var depth = 1
            var cursor = opening.next()
            while (cursor != null && depth != 0) {
                if (cursor.groupValues[1].isEmpty()) depth++ else depth--
                if (depth == 0) {
                    yield(Element(classes, html.substring(opening.range.last + 1, cursor.range.first)))
                    start = cursor
                    break
                }
                cursor = cursor.next()
            }
        }
        start = start?.next()
    }
}

private fun plainText(html: String): String = unescapeManga18fxHtml(html.replace(htmlTag, " "))
    .replace(Regex("\\s+"), " ").trim()

internal fun parseManga18fxCards(html: String): List<Manga18fxCard> = anchorTag.findAll(html).mapNotNull { anchor ->
    val link = attributes(anchor.groupValues[1])
    val href = link["href"]?.let(::unescapeManga18fxHtml) ?: return@mapNotNull null
    val slug = mangaLink.matchEntire(href)?.groupValues?.get(1) ?: return@mapNotNull null

    val contents = anchor.groupValues[2]
    val (cover, alt) = imageTag.findAll(contents).firstNotNullOfOrNull { img ->
        val fields = attributes(img.groupValues[1])
        val url = sequenceOf("data-src", "data-lazy-src", "src")
            .mapNotNull { fields[it] }
            .map(::unescapeManga18fxHtml)
            .firstOrNull { imageSuffix.containsMatchIn(it) && !it.startsWith("data:", ignoreCase = true) }
        url?.let(::resolveImageUrl)?.let { it to fields["alt"] }
    } ?: return@mapNotNull null

    val heading = headingTag.find(contents)?.groupValues?.get(1)?.replace(htmlTag, "")
    val title = sequenceOf(link["title"], heading, alt)
        .filterNotNull().map(::unescapeManga18fxHtml).firstOrNull { it.isNotBlank() }
        ?: slug.replace('-', ' ')
    Manga18fxCard(slug, title, cover)
}.distinctBy { it.slug }.toList()

internal fun parseManga18fxChapterImages(html: String): List<String> = imageTag.findAll(html).mapNotNull { image ->
    val fields = attributes(image.groupValues[1])
    sequenceOf("data-src", "data-lazy-src", "data-original", "src")
        .mapNotNull { fields[it] }
        .map(::unescapeManga18fxHtml)
        .filter(String::isNotBlank)
        .mapNotNull(::resolveImageUrl)
        .firstOrNull { url ->
            // Match a directory in the URL path, never a value in the query string.
            val path = url.substringBefore('#').substringBefore('?').substringAfter("://").substringAfter('/', "")
            val directories = path.lowercase().split('/').dropLast(1)
            imageSuffix.containsMatchIn(path) && "webtoon" !in directories &&
                directories.any { it in chapterImageDirectories }
        }
}.distinct().toList()

private fun attributes(tag: String): Map<String, String> = attribute.findAll(tag).associate { match ->
    match.groupValues[1].lowercase() to (match.groups[2] ?: match.groups[3] ?: match.groups[4])!!.value
}

private fun resolveImageUrl(url: String): String? = when {
    url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true) -> url
    url.startsWith("//") -> "https:$url"
    url.startsWith("/") -> "$MANGA18FX_BASE$url"
    ':' !in url -> "$MANGA18FX_BASE/$url"
    else -> null
}

internal fun unescapeManga18fxHtml(value: String): String = value
    .replace("&quot;", "\"")
    .replace("&nbsp;", " ")
    .replace("&#039;", "'")
    .replace("&#39;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&amp;", "&")
    .trim()
