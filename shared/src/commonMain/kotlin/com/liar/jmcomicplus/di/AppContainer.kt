package com.liar.jmcomicplus.di

import com.liar.jmcomicplus.data.download.DownloadEngine
import com.liar.jmcomicplus.data.download.DownloadedLibrary
import com.liar.jmcomicplus.data.download.DownloadPaths
import com.liar.jmcomicplus.data.download.downloadRootPath
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ChapterImages
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.network.JmSourceApi
import com.liar.jmcomicplus.data.network.baozi.BaoziApi
import com.liar.jmcomicplus.data.network.createDatabaseDriver
import com.liar.jmcomicplus.data.network.hipmh.HipmhApi
import com.liar.jmcomicplus.data.network.manga18fx.Manga18fxApi
import com.liar.jmcomicplus.data.network.mangaball.MangaBallApi
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.data.network.nhentai.NhentaiApi
import com.liar.jmcomicplus.data.network.wnacg.WnacgApi
import com.liar.jmcomicplus.data.repository.ComicRepository
import com.liar.jmcomicplus.data.repository.JmComicRepository
import com.liar.jmcomicplus.data.update.UpdateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

object AppContainer {
    internal val databaseDriver by lazy { createDatabaseDriver() }
    val repository: ComicRepository by lazy { JmComicRepository() }

    val updateRepository: UpdateRepository by lazy { UpdateRepository() }

    val downloadPaths: DownloadPaths by lazy { DownloadPaths(repository.settings) }

    val downloadedLibrary: DownloadedLibrary by lazy {
        DownloadedLibrary { downloadRootPath(repository.settings.value.downloadPath) }
    }

    val downloadEngine: DownloadEngine by lazy {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        DownloadEngine(
            scope = scope,
            paths = downloadPaths,
            settingsState = repository.settings,
            // 按章节 id 分发到对应内容源（漫蛙章节 id 为负数区间），不能直接用禁漫接口。
            chapterImagesProvider = { chapterId ->
                val source = ComicSources.forChapterId(chapterId)
                if (source == JmSourceApi) {
                    (repository.loadChapterImages(chapterId) as? ApiResult.Success)?.data
                } else {
                    when (val r = source.loadChapterImages(chapterId)) {
                        is ApiResult.Success -> ChapterImages(urls = r.data, scrambleId = Int.MAX_VALUE, speed = "")
                        is ApiResult.Error -> null
                    }
                }
            },
            imageBytesProvider = { chapterId, url ->
                when (ComicSources.forChapterId(chapterId)) {
                    WnacgApi -> WnacgApi.downloadImageBytes(url)
                    ManwaApi -> ManwaApi.downloadImageBytes(url)
                    Manga18fxApi -> Manga18fxApi.imageBytes(url)
                    BaoziApi -> BaoziApi.imageBytes(url)
                    HipmhApi -> HipmhApi.imageBytes(url)
                    MangaBallApi -> MangaBallApi.imageBytes(url)
                    NhentaiApi -> when (val result = NhentaiApi.loadImageBytes(url)) {
                        is ApiResult.Success -> result.data
                        is ApiResult.Error -> error(result.message)
                    }
                    else -> repository.fetchImageBytes(url)
                }
            },
            chapterIndexSaver = { comicId, chapters ->
                downloadedLibrary.saveChapterIndex(comicId, chapters)
            },
        )
    }
}
