package com.liar.jmcomicplus.ui.components

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.liar.jmcomicplus.data.network.noymanga.NoyMangaApi
import okio.Buffer

internal data class NoyMangaCoverRef(val url: String)

internal object NoyMangaCoverFetcher : Fetcher.Factory<NoyMangaCoverRef> {
    override fun create(data: NoyMangaCoverRef, options: Options, imageLoader: ImageLoader): Fetcher = Fetcher {
        SourceFetchResult(ImageSource(Buffer().write(NoyMangaApi.imageBytes(data.url)), options.fileSystem), null, DataSource.NETWORK)
    }
}
