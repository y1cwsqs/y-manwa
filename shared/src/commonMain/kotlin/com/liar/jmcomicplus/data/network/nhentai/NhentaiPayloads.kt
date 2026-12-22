package com.liar.jmcomicplus.data.network.nhentai

import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.manwa.ManwaListPage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val ID_OFFSET = 200_000_000L
private const val MAX_GALLERY_ID = 99_999_999L

/** Both comic and chapter IDs can be reversed without any session data. */
internal fun nhentaiGalleryId(id: Long): Int? =
    if (id in -(ID_OFFSET + MAX_GALLERY_ID)..-(ID_OFFSET + 1)) (-id - ID_OFFSET).toInt() else null

internal fun nhentaiComicId(galleryId: Long): Int? =
    if (galleryId in 1..MAX_GALLERY_ID) -(ID_OFFSET + galleryId).toInt() else null

// Only the official image/thumbnail hosts, their gallery paths and recognized raster extensions.
// Validate the full raw string before any URL parser can normalize its authority or path.
private const val IMAGE_FILE = "[A-Za-z0-9_-][A-Za-z0-9._-]*\\.(?:jpg|jpeg|png|webp|gif|avif)"
private const val IMAGE_PATH = "galleries/[0-9]+/$IMAGE_FILE"
private val cdnUrl = Regex("https://([it][1-4]?\\.nhentai\\.net)(?::443)?/($IMAGE_PATH)", RegexOption.IGNORE_CASE)
private val cdnPath = Regex(IMAGE_PATH, RegexOption.IGNORE_CASE)
private val cdnFile = Regex(IMAGE_FILE, RegexOption.IGNORE_CASE)
private val mediaIdPattern = Regex("[0-9]+")

internal fun nhentaiImageUrl(value: String): String? {
    val match = cdnUrl.matchEntire(value) ?: return null
    return "https://${match.groupValues[1].lowercase()}/${match.groupValues[2]}"
}

private fun imageFromPath(value: String?, mediaId: String?, thumbnail: Boolean): String? {
    if (value.isNullOrBlank()) return null
    nhentaiImageUrl(value)?.let { return it }
    val path = value.removePrefix("/")
    val galleryPath = when {
        cdnPath.matches(path) -> path
        mediaId != null && mediaIdPattern.matches(mediaId) && cdnFile.matches(path) -> "galleries/$mediaId/$path"
        else -> return null
    }
    val host = if (thumbnail) "t1.nhentai.net" else "i1.nhentai.net"
    return "https://$host/$galleryPath"
}

internal class NhentaiPayloadException(message: String) : IllegalStateException(message)

private val nhentaiJson = Json { ignoreUnknownKeys = true }

internal fun parseNhentaiList(body: String, page: Int, popular: Boolean = false): ManwaListPage {
    val payload = if (popular) {
        // The public /galleries/popular feed is not paginated.
        GalleryList(nhentaiJson.decodeFromString<List<GalleryCard>>(body), 1)
    } else {
        nhentaiJson.decodeFromString<GalleryList>(body)
    }
    val comics = payload.result.mapNotNull { card ->
        val id = nhentaiComicId(card.id) ?: return@mapNotNull null
        JmComic(
            id = id,
            name = firstTitle(card.japaneseTitle, card.englishTitle) ?: "#${card.id}",
            coverUrl = imageFromPath(card.thumbnail, card.mediaId, thumbnail = true).orEmpty(),
        )
    }.distinctBy(JmComic::id)
    if (payload.result.isNotEmpty() && comics.isEmpty()) {
        throw NhentaiPayloadException("列表中没有有效的漫画编号")
    }
    return ManwaListPage(comics = comics, hasMore = comics.isNotEmpty() && page < payload.numPages)
}

internal fun parseNhentaiGallery(body: String, galleryId: Int): JmComic {
    val gallery = decodeGallery(body, galleryId)
    val id = nhentaiComicId(gallery.id) ?: throw NhentaiPayloadException("无效的漫画编号")
    fun rawNames(type: String) = gallery.tags.filter { it.type == type }.mapNotNull { tag ->
        tag.name?.takeIf(String::isNotBlank)
    }.distinct()

    return JmComic(
        id = id,
        name = firstTitle(gallery.title?.japanese, gallery.title?.english, gallery.title?.pretty) ?: "#$galleryId",
        authorList = rawNames("artist"),
        roleList = rawNames("character"),
        workList = rawNames("parody"),
        // Keep original terms for search. Only potentially ambiguous language/category get namespaces.
        tagList = gallery.tags.mapNotNull { tag ->
            val name = tag.name?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            when (tag.type) {
                "tag" -> name
                "language", "category" -> "${tag.type}:$name"
                else -> null
            }
        }.distinct(),
        coverUrl = (imageFromPath(gallery.cover?.path, gallery.mediaId, thumbnail = true)
            ?: imageFromPath(gallery.thumbnail?.path, gallery.mediaId, thumbnail = true)).orEmpty(),
        createdAt = gallery.uploadDate ?: 0L,
        chapters = listOf(ComicChapter(
            id = id.toLong(),
            title = "全一篇",
            pageCount = gallery.numPages?.coerceAtLeast(0) ?: gallery.pages.size,
            sort = 1,
        )),
    )
}

internal fun parseNhentaiPages(body: String, galleryId: Int): List<String> {
    val gallery = decodeGallery(body, galleryId)
    if (gallery.pages.isEmpty()) throw NhentaiPayloadException("官网未返回正文图片")
    if (gallery.numPages != null && gallery.pages.size != gallery.numPages) {
        throw NhentaiPayloadException("官网返回的正文页数与声明不符")
    }
    val numbered = gallery.pages.mapIndexed { index, page -> (page.number ?: index + 1) to page }
        .sortedBy { it.first }
    return numbered.mapIndexed { index, (number, page) ->
        if (number != index + 1) throw NhentaiPayloadException("官网返回的正文页码不连续")
        imageFromPath(page.path, gallery.mediaId, thumbnail = false)
            ?: throw NhentaiPayloadException("官网未返回第 $number 页的有效图片地址")
    }
}

private fun decodeGallery(body: String, galleryId: Int): GalleryDetail {
    val gallery = nhentaiJson.decodeFromString<GalleryDetail>(body)
    if (gallery.id != galleryId.toLong() || nhentaiComicId(gallery.id) == null) {
        throw NhentaiPayloadException("官网返回的漫画编号不匹配")
    }
    return gallery
}

private fun firstTitle(vararg titles: String?): String? =
    titles.firstNotNullOfOrNull { title -> title?.trim()?.takeIf(String::isNotEmpty) }

@Serializable
private data class GalleryList(
    val result: List<GalleryCard>,
    @SerialName("num_pages") val numPages: Int,
)

@Serializable
private data class GalleryCard(
    val id: Long,
    @SerialName("media_id") val mediaId: String? = null,
    @SerialName("english_title") val englishTitle: String? = null,
    @SerialName("japanese_title") val japaneseTitle: String? = null,
    val thumbnail: String? = null,
)

@Serializable
private data class GalleryDetail(
    val id: Long,
    @SerialName("media_id") val mediaId: String? = null,
    val title: GalleryTitle? = null,
    val cover: GalleryImage? = null,
    val thumbnail: GalleryImage? = null,
    @SerialName("upload_date") val uploadDate: Long? = null,
    @SerialName("num_pages") val numPages: Int? = null,
    val tags: List<GalleryTag> = emptyList(),
    val pages: List<GalleryImage> = emptyList(),
)

@Serializable
private data class GalleryTitle(val japanese: String? = null, val english: String? = null, val pretty: String? = null)

@Serializable
private data class GalleryTag(val type: String? = null, val name: String? = null)

@Serializable
private data class GalleryImage(val path: String? = null, val number: Int? = null)
