package com.liar.jmcomicplus.data.network.nicecat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

internal const val NICECAT_ORIGIN = "https://web.nicecat.cc"

private val webIdPattern = Regex("[A-Za-z0-9_-]{1,128}")
private val comicLink = Regex("""<a\b[^>]*?\shref\s*=\s*["'](?:https://web\.nicecat\.cc)?/comic/info/id\.([A-Za-z0-9_-]{1,128})["'][^>]*>""")
private val nuxtData = Regex("""<script\b[^>]*?\sid\s*=\s*["']__NUXT_DATA__["'][^>]*>([\s\S]*?)</script\s*>""")
private val posterUrl = Regex("""https://file\.ik34\.lol/{1,2}comic-posters/[0-9]+/[A-Za-z0-9_-]+(?:\.[A-Za-z0-9]+)?""")

internal fun isNiceCatId(id: Long): Boolean = id in -399_999_999L..-300_000_001L

internal fun niceCatCatalogPath(page: Int, tag: String): String? = if (page != 1) {
    null
} else when (tag) {
    "", "home" -> "/"
    "comics" -> "/comic/category/list/2"
    "doujin" -> "/comic/category/list/1"
    else -> null
}

internal fun niceCatDetailPath(webId: String): String? =
    webId.takeIf(webIdPattern::matches)?.let { "/comic/info/id.$it" }

internal fun niceCatReaderPath(webId: String): String? =
    webId.takeIf(webIdPattern::matches)?.let { "/comic/book/reader/id.$it" }

internal fun niceCatPosterUrl(url: String): String? = url.takeIf(posterUrl::matches)

/** Recognize WebP in a bounded binary response; arbitrary octet streams are not posters. */
internal fun niceCatHasWebpHeader(bytes: ByteArray): Boolean {
    if (bytes.size < 20 || bytes.decodeToString(0, 4) != "RIFF" || bytes.decodeToString(8, 12) != "WEBP") return false
    return when (bytes.decodeToString(12, 16)) {
        "VP8 ", "VP8L", "VP8X" -> true
        else -> false
    }
}

internal data class NiceCatCard(val webId: String, val name: String, val poster: String)

internal data class NiceCatDetail(
    val card: NiceCatCard,
    val alternateName: String,
    val artists: List<String>,
    val tags: List<String>,
    val characters: List<String>,
    val works: List<String>,
    val uploader: String,
    val related: List<NiceCatCard>,
)

/** Public HTML places each rendered card's title and poster in its SSR hydration data. */
internal fun parseNiceCatCatalog(html: String): List<NiceCatCard>? {
    val payload = NiceCatPayload.parse(html) ?: return null
    val cards = payload.nodes.asSequence()
        .mapNotNull { payload.card(it as? JsonObject) }
        .associateBy { it.webId }
    return niceCatLinkedIds(html).mapNotNull(cards::get)
}

/** The site's "all" search also includes tags and users; keep only rendered comic links. */
internal fun parseNiceCatSearch(html: String, keyword: String): List<NiceCatCard>? {
    val payload = NiceCatPayload.parse(html) ?: return null
    val results = payload.data("search.all.$keyword") as? JsonArray ?: return null
    val ids = niceCatLinkedIds(html)
    val comics = results.mapNotNull { payload.card(payload.resolve(it) as? JsonObject) }.associateBy { it.webId }
    // Distinguish a verified empty search from a page whose comic records no longer match its markup.
    if (ids.toSet() != comics.keys) return null
    return ids.mapNotNull(comics::get)
}

internal fun parseNiceCatDetail(html: String, webId: String): NiceCatDetail? {
    val payload = NiceCatPayload.parse(html) ?: return null
    val entry = payload.data("ComicInfo.info.$webId") as? JsonObject ?: return null
    val detail = payload.resolve(entry["comicData"]) as? JsonObject ?: return null
    val card = payload.card(detail)?.takeIf { it.webId == webId } ?: return null
    val tagData = payload.resolve(detail["tagData"]) as? JsonObject
    fun tags(key: String): List<String> = payload.objects(tagData?.get(key))
        .mapNotNull { payload.text(it, "name") }.distinct()
    val uploader = payload.resolve(detail["uploader"]) as? JsonObject
    return NiceCatDetail(
        card = card,
        alternateName = payload.text(detail, "name_two")?.takeUnless { it == card.name }.orEmpty(),
        artists = tags("artist"),
        tags = listOf("female", "male", "group", "mixed", "other", "language").flatMap(::tags).distinct(),
        characters = tags("character"),
        works = tags("parody"),
        uploader = payload.text(uploader, "name").orEmpty(),
        related = payload.objects(detail["recommendComic"]).mapNotNull(payload::card)
            .filterNot { it.webId == webId }.distinctBy { it.webId },
    )
}

private fun niceCatLinkedIds(html: String): List<String> =
    comicLink.findAll(html).map { it.groupValues[1] }.distinct().toList()

/** Resolve ordinary index references in Nuxt's public, flattened JSON without executing scripts. */
private class NiceCatPayload(val nodes: JsonArray) {
    fun resolve(ref: JsonElement?): JsonElement? {
        val number = (ref as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull ?: return null
        return nodes.getOrNull(number)
    }

    private fun unwrap(value: JsonElement?): JsonElement? {
        val array = value as? JsonArray ?: return value
        val type = array.firstOrNull() as? JsonPrimitive ?: return array
        return if (array.size == 2 && type.isString && type.content == "ShallowReactive") {
            resolve(array[1])
        } else array
    }

    fun data(key: String): JsonElement? {
        val root = unwrap(nodes.firstOrNull()) as? JsonObject ?: return null
        val data = unwrap(resolve(root["data"])) as? JsonObject ?: return null
        return unwrap(resolve(data[key]))
    }

    fun text(node: JsonObject?, vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
        (resolve(node?.get(key)) as? JsonPrimitive)?.takeIf { it.isString }
            ?.content?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun objects(ref: JsonElement?): List<JsonObject> =
        (resolve(ref) as? JsonArray)?.mapNotNull { resolve(it) as? JsonObject }.orEmpty()

    fun card(node: JsonObject?): NiceCatCard? {
        val id = text(node, "uid")?.takeIf(webIdPattern::matches) ?: return null
        val name = text(node, "name_one", "name", "en_name", "jp_name", "name_two") ?: return null
        // Do not mistake an unrelated user/tag for a comic, even if the poster itself is unavailable.
        if (node?.containsKey("image") != true) return null
        val poster = text(node, "image")?.let(::niceCatPosterUrl).orEmpty()
        return NiceCatCard(id, name, poster)
    }

    companion object {
        fun parse(html: String): NiceCatPayload? {
            val data = nuxtData.find(html)?.groupValues?.get(1) ?: return null
            return try {
                (Json.parseToJsonElement(data) as? JsonArray)?.let(::NiceCatPayload)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}
