package com.liar.jmcomicplus.ui.components

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.liar.jmcomicplus.data.network.nicecat.NiceCatApi
import okio.Buffer

internal data class NiceCatCoverRef(val url: String)

internal object NiceCatCoverFetcher : Fetcher.Factory<NiceCatCoverRef> {
    override fun create(data: NiceCatCoverRef, options: Options, imageLoader: ImageLoader): Fetcher = Fetcher {
        SourceFetchResult(
            source = ImageSource(Buffer().write(NiceCatApi.imageBytes(data.url)), options.fileSystem),
            mimeType = null,
            dataSource = DataSource.NETWORK,
        )
    }
}
