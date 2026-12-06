package com.liar.jmcomicplus.di

import com.liar.jmcomicplus.data.download.DownloadEngine
import com.liar.jmcomicplus.data.download.DownloadedLibrary
import com.liar.jmcomicplus.data.download.DownloadPaths
import com.liar.jmcomicplus.data.download.downloadRootPath
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ChapterImages
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.repository.ComicRepository
import com.liar.jmcomicplus.data.repository.JmComicRepository
import com.liar.jmcomicplus.data.update.UpdateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

object AppContainer {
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
                when (val r = ComicSources.forChapterId(chapterId).loadChapterImages(chapterId)) {
                    is ApiResult.Success -> ChapterImages(urls = r.data, scrambleId = 0, speed = "")
                    is ApiResult.Error -> null
                }
            },
            imageBytesProvider = { url -> repository.fetchImageBytes(url) },
            chapterIndexSaver = { comicId, chapters ->
                downloadedLibrary.saveChapterIndex(comicId, chapters)
            },
        )
    }
}
