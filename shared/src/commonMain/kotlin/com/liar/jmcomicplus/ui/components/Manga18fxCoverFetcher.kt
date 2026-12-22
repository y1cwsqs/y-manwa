package com.liar.jmcomicplus.ui.components

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.liar.jmcomicplus.data.network.manga18fx.Manga18fxApi
import okio.Buffer

internal data class Manga18fxCoverRef(val url: String)

internal object Manga18fxCoverFetcher : Fetcher.Factory<Manga18fxCoverRef> {
    override fun create(data: Manga18fxCoverRef, options: Options, imageLoader: ImageLoader): Fetcher = Fetcher {
        SourceFetchResult(
            source = ImageSource(Buffer().write(Manga18fxApi.imageBytes(data.url)), options.fileSystem),
            mimeType = null,
            dataSource = DataSource.NETWORK,
        )
    }
}
