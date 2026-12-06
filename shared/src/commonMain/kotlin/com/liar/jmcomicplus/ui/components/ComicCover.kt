package com.liar.jmcomicplus.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import com.liar.jmcomicplus.data.model.JmComic

@Composable
fun ComicCover(
    comic: JmComic,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    requestSize: IntSize? = null,
) {
    val coverUrl = comic.coverUrl

    val platformContext = LocalPlatformContext.current
    val imageRequest = if (requestSize != null && coverUrl.isNotBlank()) {
        remember(coverUrl, requestSize, platformContext) {
            ImageRequest.Builder(platformContext)
                .data(coverUrl)
                .size(requestSize.width, requestSize.height)
                .build()
        }
    } else {
        null
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center,
    ) {
        if (coverUrl.isBlank()) {

            CoverLoadingIndicator()
        } else {
            SubcomposeAsyncImage(
                model = imageRequest ?: coverUrl,
                contentDescription = comic.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { CoverLoadingIndicator() },
                error = { CoverLoadingIndicator() },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CoverLoadingIndicator() {
    val visualSize = 20.dp
    val containerSize = 48.dp
    Box(
        modifier = Modifier
            .size(visualSize)
            .graphicsLayer {
                val scale = visualSize.value / containerSize.value
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        ContainedLoadingIndicator(
            modifier = Modifier.fillMaxSize(),
            indicatorColor = MaterialTheme.colorScheme.primary,
        )
    }
}
