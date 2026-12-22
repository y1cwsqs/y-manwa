package com.liar.jmcomicplus.ui.components

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.nhentai.NhentaiApi
import okio.Buffer

internal data class NhentaiCoverRef(val url: String)

/** Keep cover requests on the same proxy and host policy as reading and downloading. */
internal object NhentaiCoverFetcher : Fetcher.Factory<NhentaiCoverRef> {
    override fun create(data: NhentaiCoverRef, options: Options, imageLoader: ImageLoader): Fetcher = Fetcher {
        when (val result = NhentaiApi.loadImageBytes(data.url)) {
            is ApiResult.Success -> SourceFetchResult(
                source = ImageSource(Buffer().write(result.data), options.fileSystem),
                mimeType = null,
                dataSource = DataSource.NETWORK,
            )
            is ApiResult.Error -> error(result.message)
        }
    }
}
