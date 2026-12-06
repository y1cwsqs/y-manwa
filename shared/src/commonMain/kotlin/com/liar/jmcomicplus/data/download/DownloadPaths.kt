package com.liar.jmcomicplus.data.download

import com.liar.jmcomicplus.data.model.AppSettings
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

class DownloadPaths(
    private val settings: StateFlow<AppSettings>,
) {

    fun root(): String = downloadRootPath(settings.value.downloadPath)

    fun comicDir(comicId: Int): String = root() + "/JM$comicId"

    fun chapterArchive(comicId: Int, chapterId: Long): String = comicDir(comicId) + "/$chapterId.cbz"

    fun chapterPartsDir(comicId: Int, chapterId: Long): String = comicDir(comicId) + "/.$chapterId.parts"

    companion object {

        const val COMIC_FOLDER_PREFIX = "JM"
    }
}

expect fun platformDefaultDownloadDir(): String

fun downloadRootPath(configured: String): String =
    configured.trim().trimEnd('/').ifBlank { platformDefaultDownloadDir() }
