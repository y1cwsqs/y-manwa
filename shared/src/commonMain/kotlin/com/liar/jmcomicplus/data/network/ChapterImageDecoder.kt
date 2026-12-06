package com.liar.jmcomicplus.data.network

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

class ChapterImageDecoder(
    private val apiClient: JmApiClient,
) {

    suspend fun decode(
        url: String,
        photoId: Int,
        scrambleId: Int,
        needsUnscramble: Boolean,
    ): ApiResult<ImageBitmap> = try {
        val bytes = apiClient.downloadBytes(url)
        decodeFromBytes(bytes, photoId, scrambleId, url, needsUnscramble)
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: "图片下载失败")
    }

    suspend fun decodeFromBytes(
        bytes: ByteArray,
        photoId: Int,
        scrambleId: Int,
        url: String,
        needsUnscramble: Boolean,
    ): ApiResult<ImageBitmap> = try {
        val source = bytes.decodeToImageBitmap()
        val result = if (needsUnscramble && !ImageScramble.isGif(url)) {
            unscramble(
                source = source,
                segmentCount = ImageScramble.segmentCount(photoId, scrambleId, ImageScramble.imageFilename(url)),
            )
        } else {
            source
        }
        ApiResult.Success(result)
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: "图片加载失败")
    }

    private fun unscramble(source: ImageBitmap, segmentCount: Int): ImageBitmap {
        if (segmentCount <= 1 || source.width <= 0 || source.height <= 0) return source
        val width = source.width
        val height = source.height
        val remainder = height % segmentCount
        val decoded = ImageBitmap(width, height)
        val canvas = Canvas(decoded)
        val paint = Paint()
        for (i in 0 until segmentCount) {
            var stripHeight = height / segmentCount
            var dy = stripHeight * i
            val sy = height - stripHeight * (i + 1) - remainder
            if (i == 0) {
                stripHeight += remainder
            } else {
                dy += remainder
            }
            canvas.drawImageRect(
                image = source,
                srcOffset = IntOffset(0, sy),
                srcSize = IntSize(width, stripHeight),
                dstOffset = IntOffset(0, dy),
                dstSize = IntSize(width, stripHeight),
                paint = paint,
            )
        }
        return decoded
    }
}
