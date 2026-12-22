package com.liar.jmcomicplus.data.network.wnacg

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

internal val wnacgMirrors = listOf(
    "https://www.wnadult.shop",
    "https://www.wnbooks.shop",
    "https://www.wnacghub.shop",
)
internal const val WNACG_ID_OFFSET = 100_000_000
internal const val WNACG_MAX_ALBUM_ID = 9_999_999

internal data class WnacgAlbum(val aid: Int, val title: String, val cover: String)
internal data class WnacgDetails(val title: String, val cover: String, val tags: List<String>)

private const val tagAttributes = """([^"'<>]*(?:(?:"[^"]*"|'[^']*')[^"'<>]*)*)"""
private val htmlTextOptions = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
private val anchor = Regex("""<a(?=[\s>])$tagAttributes>(.*?)</a\s*>""", htmlTextOptions)
private val img = Regex("""<img(?=[\s/>])$tagAttributes>""", RegexOption.IGNORE_CASE)
private val headline = Regex("""<h2(?=[\s>])$tagAttributes>(.*?)</h2\s*>""", htmlTextOptions)
private val divTag = Regex("""<(/?)div(?=[\s>])$tagAttributes>""", RegexOption.IGNORE_CASE)
private val betweenSiblings = Regex("""\s*(?:<!--.*?-->\s*)*""", RegexOption.DOT_MATCHES_ALL)
private val attr = Regex("""(?:^|\s)([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""")
private val albumPath = Regex("""/photos-index-aid-(\d+)\.html""")
private val categoryPath = Regex("""/albums-index-cate-([1-9][0-9]{0,6})\.html""")
private val koreanCategoryLabel = Regex("""[韓韩](?:漫|[國国]漫[畫画])(?:[區区]|分[類类])?""")
// The detail cover is sometimes printed as ////host/path by the site.
private val cdnUrl = Regex("""(?:https?:)?/{2,}([a-z0-9-]+\.wnimg2\.cfd)(/[^\s<>"'\\]+)""", RegexOption.IGNORE_CASE)
private val whitespace = Regex("""\s+""")
private val markup = Regex("""<!--[\s\S]*?-->|<[a-zA-Z/!?]$tagAttributes>""")
private val entity = Regex("""&(#(?:[xX][0-9a-fA-F]+|\d+)|amp|quot|apos|lt|gt|nbsp);""")
private val readerStart = Regex("""\bmReader\s*\.\s*initData\s*\(\s*\{\s*["']?page_url["']?\s*:\s*\[""")
private val trailingComma = Regex(""",\s*$""")

internal fun wnacgAlbumId(encoded: Long): Int? =
    if (encoded in -(WNACG_ID_OFFSET.toLong() + WNACG_MAX_ALBUM_ID)..-(WNACG_ID_OFFSET.toLong() + 1)) {
        (-encoded - WNACG_ID_OFFSET).toInt()
    } else null

internal fun wnacgImageUrl(value: String): String? {
    val match = cdnUrl.matchEntire(value.trim()) ?: return null
    // The site's reader index still contains http URLs. Its image CDN also serves HTTPS.
    return "https://${match.groupValues[1].lowercase()}${match.groupValues[2]}"
}

internal fun parseWnacgAlbums(html: String): List<WnacgAlbum> = anchor.findAll(html).mapNotNull { link ->
    val fields = attributes(link.groupValues[1])
    val href = fields["href"] ?: return@mapNotNull null
    val path = wnacgMirrors.firstOrNull { href.startsWith("$it/") }?.let(href::removePrefix) ?: href
    val aid = albumPath.matchEntire(path)?.groupValues?.get(1)?.toIntOrNull()
        ?.takeIf { it in 1..WNACG_MAX_ALBUM_ID } ?: return@mapNotNull null
    val image = img.find(link.groupValues[2]) ?: return@mapNotNull null
    val imageFields = attributes(image.groupValues[1])
    val cover = imageFrom(imageFields) ?: return@mapNotNull null
    val title = sequenceOf(fields["title"], imageFields["alt"], imageFields["title"])
        .filterNotNull().map(::normalizeText).firstOrNull { it.isNotBlank() }
        ?: if (hasClass(fields, "ImgA")) {
            // The mobile search template overlays its title inside the cover link. In the
            // mobile catalogue the title is the immediately following link with no href.
            textOnly(link.groupValues[2]).takeIf { it.isNotBlank() } ?: mobileCardTitle(html, link.range.last + 1)
        } else null
    if (title.isNullOrBlank()) return@mapNotNull null
    WnacgAlbum(aid, title, cover)
}.distinctBy { it.aid }.toList()

private fun mobileCardTitle(html: String, afterCoverLink: Int): String? {
    val gap = betweenSiblings.matchAt(html, afterCoverLink) ?: return null
    val link = anchor.matchAt(html, gap.range.last + 1) ?: return null
    val fields = attributes(link.groupValues[1])
    if (!hasClass(fields, "txtA") || !fields["href"].isNullOrBlank()) return null
    return textOnly(link.groupValues[2]).takeIf { it.isNotBlank() }
}

internal data class WnacgShelfGroup(val id: Int, val name: String)
internal data class WnacgShelfPage(val albums: List<WnacgAlbum>, val groups: List<WnacgShelfGroup>, val hasNext: Boolean)

internal const val WNACG_SHELF_PATH = "/users-users_fav.html"

internal fun wnacgShelfPath(groupId: Int, page: Int): String {
    require(groupId in 0..999_999_999 && page in 1..9999)
    return "/users-users_fav-page-$page-c-$groupId.html"
}

private val shelfGroupPath = Regex("""/users-users_fav-c-(\d{1,9})\.html""")
private val shelfPagePath = Regex("""/users-users_fav-page-(\d{1,4})-c-(\d{1,9})\.html""")
private val shelfInertMarkup = Regex(
    """<!--.*?(?:-->|$)|<(script|style|template|noscript|textarea)\b[^>]*>.*?(?:</\1\s*>|$)""", htmlTextOptions,
)
private val shelfRejectedMarkup = Regex("""<base\b|\bid\s*=\s*['"]?login_form\b""", RegexOption.IGNORE_CASE)
private val shelfDenied = Regex("""[沒没]有[權权]限\s*[，,]?\s*需要登[錄录入]""")
private val shelfEmpty = Regex("""(?:暫無|暂无|還沒有|还没有|尚無|尚无|沒有|没有)(?:任何)?(?:收藏(?:作品|漫[畫画])?|作品|漫[畫画])[。！!]?""")
private val shelfStatusMessage = Regex("""<(div|p|span)(?=[\s>])$tagAttributes>([^<]{1,80})</\1\s*>""", htmlTextOptions)
private val shelfPageMarker = Regex("""<(span|strong|a)(?=[\s>])$tagAttributes>([^<]+)</\1\s*>""", htmlTextOptions)
internal const val WNACG_MAX_SHELF_HTML = 2_000_000

internal fun isWnacgShelfSignedOut(html: String, origin: String): Boolean =
    shelfDenied.containsMatchIn(textOnly(shelfInertMarkup.replace(html, ""))) ||
        parseWnacgAccountMarkers(html, origin) == WnacgAccountMarkers.SIGNED_OUT

/** Parse only the account's actual shelf template, not the public rankings or recommendations. */
internal fun parseWnacgShelf(html: String, origin: String, groupId: Int, page: Int): WnacgShelfPage? {
    if (html.length > WNACG_MAX_SHELF_HTML) return null
    val markup = shelfInertMarkup.replace(html, "")
    if (shelfRejectedMarkup.containsMatchIn(markup) || isWnacgShelfSignedOut(markup, origin)) return null
    fun localPath(href: String?): String? {
        val value = href?.trim() ?: return null
        return when {
            value.startsWith("$origin/") -> value.removePrefix(origin)
            value.startsWith('/') && !value.startsWith("//") -> value
            else -> null
        }
    }
    val nav = divContents(markup) { hasClass(it, "nav_list") } ?: return null
    val tabs = anchor.findAll(nav).mapNotNull { link ->
        val fields = attributes(link.groupValues[1])
        val path = localPath(fields["href"])
        val id = when (path) {
            WNACG_SHELF_PATH -> 0
            else -> path?.let(shelfGroupPath::matchEntire)?.groupValues?.get(1)?.toIntOrNull()
        } ?: return@mapNotNull null
        val label = textOnly(link.groupValues[2]).take(96)
        if (label.isBlank()) null else WnacgShelfGroup(id, label) to hasClass(fields, "cur")
    }.toList()
    if (tabs.singleOrNull { it.second }?.first?.id != groupId) return null
    val groups = tabs.map { it.first }.distinctBy { it.id }

    val pagination = divContents(markup) { hasClass(it, "paginator") }.orEmpty()
    val currentPage = shelfPageMarker.findAll(pagination).firstOrNull {
        hasClass(attributes(it.groupValues[2]), "thispage")
    }?.groupValues?.get(3)?.trim()?.toIntOrNull()
    if (currentPage != null && currentPage != page || page > 1 && currentPage == null) return null
    val hasNext = anchor.findAll(pagination).any { link ->
        val href = localPath(attributes(link.groupValues[1])["href"]) ?: return@any false
        val target = shelfPagePath.matchEntire(href) ?: return@any false
        target.groupValues[1].toIntOrNull() == page + 1 && target.groupValues[2].toIntOrNull() == groupId
    }

    val cards = divBlocks(markup) { hasClass(it, "asTB") }.toList()
    val albums = cards.map { card ->
        val thumbnail = divContents(card) { hasClass(it, "thumb") } ?: card
        val cover = img.findAll(thumbnail).firstNotNullOfOrNull { imageFrom(attributes(it.groupValues[1])) }.orEmpty()
        val labelBlock = divContents(card) { hasClass(it, "l_title") } ?: card
        anchor.findAll(labelBlock).firstNotNullOfOrNull { link ->
            val href = localPath(attributes(link.groupValues[1])["href"]) ?: return@firstNotNullOfOrNull null
            val aid = albumPath.matchEntire(href)?.groupValues?.get(1)?.toIntOrNull()
                ?.takeIf { it in 1..WNACG_MAX_ALBUM_ID } ?: return@firstNotNullOfOrNull null
            val title = textOnly(link.groupValues[2]).take(512)
            title.takeIf(String::isNotBlank)?.let { WnacgAlbum(aid, it, cover) }
        } ?: return null // A changed row is not evidence of an empty or complete shelf.
    }.distinctBy { it.aid }
    if (albums.isEmpty() && (hasNext || shelfStatusMessage.findAll(markup).none { shelfEmpty.matches(textOnly(it.groupValues[3])) })) return null
    return WnacgShelfPage(albums, groups, hasNext)
}

internal fun parseWnacgDetails(html: String): WnacgDetails? {
    val desktopCover = divContents(html) { hasClass(it, "uwthumb") }
    val mobileCover = if (desktopCover == null) divContents(html) { it["id"] == "Cover" && hasClass(it, "pic") } else null
    val coverBlock = desktopCover ?: mobileCover ?: return null
    val imageFields = img.find(coverBlock)?.let { attributes(it.groupValues[1]) }.orEmpty()
    val heading = if (desktopCover != null) headline.find(html)?.groupValues?.get(2)
        else divContents(html) { it["id"] == "comicName" }
    val title = heading?.let(::textOnly)?.takeIf { it.isNotBlank() }
        ?: sequenceOf(imageFields["title"], imageFields["alt"]).filterNotNull()
            .map(::normalizeText).firstOrNull { it.isNotBlank() }
        ?: return null
    val tags = anchor.findAll(html).mapNotNull { link ->
        val fields = attributes(link.groupValues[1])
        if (!hasClass(fields, if (desktopCover != null) "tagshow" else "dv-tag")) return@mapNotNull null
        textOnly(link.groupValues[2]).takeIf { it.isNotBlank() }
    }.distinct().toList()
    return WnacgDetails(title, imageFrom(imageFields).orEmpty(), tags)
}

/** Scope cover and title lookup to the selected div, never to a later recommendation. */
private fun divContents(html: String, matches: (Map<String, String>) -> Boolean): String? = divBlocks(html, matches).firstOrNull()

private fun divBlocks(html: String, matches: (Map<String, String>) -> Boolean): Sequence<String> = sequence {
    var start = -1
    var depth = 0
    for (tag in divTag.findAll(html)) {
        val closing = tag.groupValues[1].isNotEmpty()
        if (start < 0) {
            if (!closing && matches(attributes(tag.groupValues[2]))) {
                start = tag.range.last + 1
                depth = 1
            }
        } else {
            depth += if (closing) -1 else 1
            if (depth == 0) {
                yield(html.substring(start, tag.range.first))
                start = -1
            }
        }
    }
}

internal fun wnacgHasNextPage(html: String, page: Int, rank: Boolean = false, search: Boolean = false): Boolean {
    val next = page + 1
    return anchor.findAll(html).any { link ->
        val href = attributes(link.groupValues[1])["href"].orEmpty()
        when {
            search -> href.substringBefore('?') in setOf("/search/", "/search/index.php") &&
                "p=$next" in href.substringAfter('?', "").split('&')
            rank -> href == "/albums-favorite_ranking-page-$next-type-week.html"
            else -> href == "/albums-index-page-$next.html"
        }
    }
}

/** Use the signed-in site's own menu, not a guessed category ID or tag search. */
internal fun parseWnacgKoreanCategory(html: String, origin: String): Int? = anchor.findAll(html)
    .firstNotNullOfOrNull { link ->
        val fields = attributes(link.groupValues[1])
        val label = textOnly(link.groupValues[2]).replace(whitespace, "")
        val titled = fields["title"].orEmpty().replace(whitespace, "")
        if (!koreanCategoryLabel.matches(label) && !koreanCategoryLabel.matches(titled)) return@firstNotNullOfOrNull null
        val href = fields["href"]?.removePrefix(origin) ?: return@firstNotNullOfOrNull null
        categoryPath.matchEntire(href)?.groupValues?.get(1)?.toIntOrNull()
    }

internal fun wnacgCategoryPage(category: Int, page: Int): String =
    if (page <= 1) "/albums-index-cate-$category.html" else "/albums-index-page-$page-cate-$category.html"

internal fun wnacgCategoryHasNext(html: String, origin: String, category: Int, page: Int): Boolean =
    wnacgHasCatalogLink(html, wnacgCategoryPage(category, page + 1), listOf(origin))

internal fun wnacgHasCatalogLink(html: String, path: String, origins: List<String> = wnacgMirrors): Boolean =
    anchor.findAll(html).any { link ->
        val href = attributes(link.groupValues[1])["href"].orEmpty()
        href == path || origins.any { href == "$it$path" }
    }

/** Parse only the public reader's page_url JSON array, never execute the script. */
internal fun parseWnacgReaderIndex(script: String): List<String> {
    val start = readerStart.find(script)?.range?.last ?: return emptyList()
    var quoted = false
    var escaped = false
    for (index in start + 1 until script.length) {
        val c = script[index]
        if (quoted) {
            when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == '"' -> quoted = false
            }
        } else if (c == '"') {
            quoted = true
        } else if (c == ']') {
            val literal = script.substring(start, index).replace(trailingComma, "") + ']'
            val array = try {
                Json.parseToJsonElement(literal) as? JsonArray
            } catch (_: SerializationException) {
                null
            } ?: return emptyList()
            // Preserve exact page order (including repeats) and don't silently drop a bad page.
            return array.map { item ->
                (item as? JsonPrimitive)?.takeIf { it.isString }?.content?.let(::wnacgImageUrl)
                    ?: return emptyList()
            }
        }
    }
    return emptyList()
}

private fun imageFrom(fields: Map<String, String>): String? = sequenceOf("data-src", "data-original", "src")
    .mapNotNull { fields[it]?.let(::wnacgImageUrl) }.firstOrNull()

private fun attributes(tag: String): Map<String, String> = attr.findAll(tag).associate { m ->
    m.groupValues[1].lowercase() to decodeEntities((m.groups[2] ?: m.groups[3] ?: m.groups[4])!!.value)
}

private fun hasClass(fields: Map<String, String>, name: String): Boolean = name in fields["class"].orEmpty().split(whitespace)

private fun normalizeText(value: String): String = value.replace(whitespace, " ").trim()

private fun textOnly(value: String): String = normalizeText(decodeEntities(value.replace(markup, "")))

private fun decodeEntities(value: String): String = entity.replace(value) { match ->
    when (val name = match.groupValues[1]) {
        "amp" -> "&"
        "quot" -> "\""
        "apos" -> "'"
        "lt" -> "<"
        "gt" -> ">"
        "nbsp" -> " "
        else -> {
            val digits = name.drop(1)
            val number = (if (digits.startsWith('x', ignoreCase = true)) digits.drop(1).toIntOrNull(16)
                else digits.toIntOrNull()) ?: return@replace match.value
            when (number) {
                in 1..0xD7FF, in 0xE000..0xFFFF -> number.toChar().toString()
                in 0x10000..0x10FFFF -> {
                    val x = number - 0x10000
                    "${(0xD800 + (x shr 10)).toChar()}${(0xDC00 + (x and 0x3FF)).toChar()}"
                }
                else -> match.value
            }
        }
    }
}
