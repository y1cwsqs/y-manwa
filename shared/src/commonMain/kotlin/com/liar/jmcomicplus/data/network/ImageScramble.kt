package com.liar.jmcomicplus.data.network

import com.liar.jmcomicplus.data.network.crypto.md5Hex

object ImageScramble {

    const val SCRAMBLE_220980 = 220980
    const val SCRAMBLE_268850 = 268850
    const val SCRAMBLE_421926 = 421926

    private val photoIdRegex = Regex("""/(?:photos?|albums?)/(\d+)""")

    fun photoId(url: String): Int? =
        photoIdRegex.find(url)?.groupValues?.getOrNull(1)?.toIntOrNull()

    suspend fun segmentCount(photoId: Int, scrambleId: Int, filename: String): Int = when {
        photoId <= 0 -> 0
        photoId < scrambleId -> 0
        photoId < SCRAMBLE_268850 -> 10
        else -> {
            val modulo = if (photoId < SCRAMBLE_421926) 10 else 8
            val charCode = md5Hex("$photoId$filename").last().code
            charCode % modulo * 2 + 2
        }
    }

    suspend fun segmentCountByUrl(scrambleId: Int, url: String): Int {
        val id = photoId(url) ?: return 0
        return segmentCount(id, scrambleId, imageFilename(url))
    }

    fun imageFilename(url: String): String {
        val lastSegment = lastPathSegment(url)
        return lastSegment.substringBeforeLast('.', lastSegment)
    }

    fun isGif(url: String): Boolean =
        lastPathSegment(url).substringAfterLast('.', "").lowercase() == "gif"

    private fun lastPathSegment(url: String): String =
        url.substringBefore('?').substringBefore('#').substringAfterLast('/')
}
