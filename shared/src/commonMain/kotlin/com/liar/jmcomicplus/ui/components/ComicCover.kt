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
import coil3.ImageLoader
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.Options
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.network.baozi.BaoziApi
import com.liar.jmcomicplus.data.network.hipmh.HipmhApi
import com.liar.jmcomicplus.data.network.mangaball.MangaBallApi
import com.liar.jmcomicplus.data.network.nhentai.nhentaiGalleryId
import com.liar.jmcomicplus.data.network.wnacg.WnacgApi
import com.liar.jmcomicplus.data.network.wnacg.wnacgAlbumId
import okio.Buffer

@Composable
fun ComicCover(
    comic: JmComic,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    requestSize: IntSize? = null,
) {
    val coverUrl = comic.coverUrl

    val imageRequest = comicCoverModel(comic, requestSize)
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
                model = imageRequest,
                contentDescription = comic.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { CoverLoadingIndicator() },
                error = { CoverLoadingIndicator() },
            )
        }
    }
}

@Composable
internal fun comicCoverModel(comic: JmComic, requestSize: IntSize? = null): Any {
    val url = comic.coverUrl
    val isWnacg = wnacgAlbumId(comic.id.toLong()) != null
    val isNhentai = nhentaiGalleryId(comic.id.toLong()) != null
    val sourceKey = ComicSources.keyForComicId(comic.id)
    val hasDedicatedFetcher = isNhentai || sourceKey == ComicSources.MANGA18FX || sourceKey == ComicSources.NICECAT ||
        sourceKey == ComicSources.NOYMANGA || sourceKey == ComicSources.BAOZI ||
        sourceKey == ComicSources.HIPMH || sourceKey == ComicSources.MANGABALL
    if (url.isBlank() || (!isWnacg && !hasDedicatedFetcher && requestSize == null)) return url
    val context = LocalPlatformContext.current
    return remember(url, requestSize, sourceKey, context) {
        ImageRequest.Builder(context).data(url).apply {
            if (requestSize != null) size(requestSize.width, requestSize.height)
            if (isNhentai) {
                data(NhentaiCoverRef(url))
                memoryCacheKey("nhentai-cover:$url")
                fetcherFactory(NhentaiCoverFetcher, NhentaiCoverRef::class)
            }
            if (sourceKey == ComicSources.MANGA18FX) {
                data(Manga18fxCoverRef(url))
                memoryCacheKey("manga18fx-cover:$url")
                fetcherFactory(Manga18fxCoverFetcher, Manga18fxCoverRef::class)
            }
            if (sourceKey == ComicSources.NICECAT) {
                data(NiceCatCoverRef(url))
                memoryCacheKey("nicecat-cover:$url")
                fetcherFactory(NiceCatCoverFetcher, NiceCatCoverRef::class)
            }
            if (sourceKey == ComicSources.NOYMANGA) {
                data(NoyMangaCoverRef(url))
                memoryCacheKey("noymanga-cover:$url")
                fetcherFactory(NoyMangaCoverFetcher, NoyMangaCoverRef::class)
            }
            if (sourceKey == ComicSources.BAOZI) {
                data(BaoziCoverRef(url))
                memoryCacheKey("baozi-cover:$url")
                fetcherFactory(BaoziCoverFetcher, BaoziCoverRef::class)
            }
            if (sourceKey == ComicSources.HIPMH) {
                data(HipmhCoverRef(url))
                memoryCacheKey("hipmh-cover:$url")
                fetcherFactory(HipmhCoverFetcher, HipmhCoverRef::class)
            }
            if (sourceKey == ComicSources.MANGABALL) {
                data(MangaBallCoverRef(url))
                memoryCacheKey("mangaball-cover:$url")
                fetcherFactory(MangaBallCoverFetcher, MangaBallCoverRef::class)
            }
            if (isWnacg) httpHeaders(
                NetworkHeaders.Builder()
                    .set("Referer", WnacgApi.imageReferer)
                    .set("User-Agent", WnacgApi.USER_AGENT)
                    .build(),
            )
        }.build()
    }
}

private data class BaoziCoverRef(val url: String)

private object BaoziCoverFetcher : Fetcher.Factory<BaoziCoverRef> {
    override fun create(data: BaoziCoverRef, options: Options, imageLoader: ImageLoader): Fetcher = Fetcher {
        SourceFetchResult(
            ImageSource(Buffer().write(BaoziApi.imageBytes(data.url)), options.fileSystem),
            null,
            DataSource.NETWORK,
        )
    }
}

private data class HipmhCoverRef(val url: String)

private object HipmhCoverFetcher : Fetcher.Factory<HipmhCoverRef> {
    override fun create(data: HipmhCoverRef, options: Options, imageLoader: ImageLoader): Fetcher = Fetcher {
        SourceFetchResult(
            ImageSource(Buffer().write(HipmhApi.imageBytes(data.url)), options.fileSystem),
            null,
            DataSource.NETWORK,
        )
    }
}

private data class MangaBallCoverRef(val url: String)

private object MangaBallCoverFetcher : Fetcher.Factory<MangaBallCoverRef> {
    override fun create(data: MangaBallCoverRef, options: Options, imageLoader: ImageLoader): Fetcher = Fetcher {
        SourceFetchResult(
            ImageSource(Buffer().write(MangaBallApi.imageBytes(data.url)), options.fileSystem),
            null,
            DataSource.NETWORK,
        )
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
