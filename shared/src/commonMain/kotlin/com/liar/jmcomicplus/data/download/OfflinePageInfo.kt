package com.liar.jmcomicplus.data.download

import com.liar.jmcomicplus.data.network.ChapterImages
import com.liar.jmcomicplus.data.network.ImageScramble
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Arguments for the existing online decoder, without storing webpage data or image URLs. */
@Serializable
data class PageDecodeOptions(val photoId: Int, val scrambleId: Int, val needsUnscramble: Boolean) {
    companion object {
        fun online(chapterId: Long, images: ChapterImages): PageDecodeOptions {
            val photoId = ImageScramble.photoId(images.urls.firstOrNull().orEmpty()) ?: 0
            return PageDecodeOptions(
                photoId.takeIf { it > 0 } ?: chapterId.toInt(),
                images.scrambleId,
                chapterId > 0 && images.needsUnscramble(photoId),
            )
        }

        fun legacy(chapterId: Long): PageDecodeOptions {
            val photoId = chapterId.toInt()
            val scrambleId = ImageScramble.SCRAMBLE_220980
            return PageDecodeOptions(photoId, scrambleId, photoId > scrambleId)
        }
    }
}

@Serializable
internal data class OfflinePageInfo(
    val version: Int,
    val chapterId: Long,
    val decode: PageDecodeOptions,
    val sourceNames: List<String>,
) {
    val pageCount: Int get() = sourceNames.size
}

internal const val OFFLINE_INFO_VERSION = 1
internal const val OFFLINE_INFO_ENTRY = "_ycomic_pages.json"
internal const val OFFLINE_INFO_MAX_BYTES = 512 * 1024
internal val offlineImageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "bmp", "heic", "heif")
private val infoJson = Json { ignoreUnknownKeys = true }

internal fun offlinePartName(pageName: String) = "v$OFFLINE_INFO_VERSION-$pageName"

internal fun originalPageName(url: String): String = url.substringBefore('?').substringBefore('#').substringAfterLast('/')

internal fun OfflinePageInfo.toArchiveBytes(): ByteArray = infoJson.encodeToString(this).encodeToByteArray().also {
    check(it.size in 1..OFFLINE_INFO_MAX_BYTES) { "章节图片信息超出归档大小限制" }
}

internal fun parseOfflinePageInfo(raw: ByteArray, expectedPageCount: Int): OfflinePageInfo? {
    if (raw.size !in 1..OFFLINE_INFO_MAX_BYTES) return null
    return runCatching { infoJson.decodeFromString<OfflinePageInfo>(raw.decodeToString()) }.getOrNull()
        ?.takeIf {
            it.version == OFFLINE_INFO_VERSION && it.pageCount == expectedPageCount && it.pageCount > 0 &&
                it.sourceNames.all { name -> name == originalPageName(name) && '\\' !in name }
        }
}
