package com.liar.jmcomicplus.data.download

import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ChapterImages
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Real temporary files and the production engine; providers serve only synthetic data. */
fun main() = runBlocking {
    val prefix = "ycomic-removal-"
    val temp = Files.createTempDirectory(prefix).toRealPath()
    check(temp.fileName.toString().startsWith(prefix) && Files.isDirectory(temp, NOFOLLOW_LINKS))
    fun owned(relative: String) = temp.resolve(relative).normalize().also {
        check(it != temp && it.startsWith(temp))
    }

    val job = SupervisorJob()
    try {
        val root = Files.createDirectory(owned("downloads"))
        val elsewhere = Files.createDirectory(owned("another-directory"))
        val settings = MutableStateFlow(AppSettings(downloadPath = root.toString(), maxConcurrentDownloads = 2))
        val comic = JmComic(id = 101, name = "Removal fixture")
        val completed = ComicChapter(id = 1101, title = "Completed")
        val active = ComicChapter(id = 1102, title = "Still downloading")
        val activeStarted = CompletableDeferred<Unit>()
        val releaseActive = CompletableDeferred<Unit>()
        val engine = DownloadEngine(
            scope = CoroutineScope(job + Dispatchers.Default),
            paths = DownloadPaths(settings),
            settingsState = settings,
            chapterImagesProvider = { ChapterImages(listOf("fixture/page.jpg"), Int.MAX_VALUE, "") },
            imageBytesProvider = { chapterId, url ->
                check(url == "fixture/page.jpg")
                if (chapterId == active.id) {
                    activeStarted.complete(Unit)
                    releaseActive.await()
                }
                byteArrayOf(1, 2, 3)
            },
        )
        suspend fun awaitCompleted(chapter: ComicChapter) = withTimeout(10_000) {
            engine.taskList.first { tasks ->
                tasks.any { it.chapterId == chapter.id && it.state == ChapterDownloadState.Completed }
            }
        }
        suspend fun request() = engine.scanDownloaded().let { snapshot ->
            snapshot.copy(comics = snapshot.comics.filter { it.comicId == comic.id }.also { check(it.size == 1) })
        }

        Files.createDirectory(owned("downloads/JM101"))
        Files.createDirectory(owned("downloads/JM102"))
        val completeFile = owned("downloads/JM101/1101.cbz")
        val activeLegacyFile = Files.writeString(owned("downloads/JM101/1102.cbz"), "older archive")
        val replacedFile = Files.writeString(owned("downloads/JM101/1103.cbz"), "replace me")
        val missingFile = Files.writeString(owned("downloads/JM101/1104.cbz"), "already removed")
        val signedChapter = Files.writeString(owned("downloads/JM101/-1105.cbz"), "signed chapter")
        val otherComic = Files.writeString(owned("downloads/JM102/1101.cbz"), "other comic")
        val index = owned("downloads/JM101/chapters.json")
        val stagedZip = Files.writeString(owned("downloads/JM101/.1107.cbz.new"), "keep staging file")
        val unrelated = Files.writeString(owned("downloads/JM101/document.txt"), "keep unrelated file")
        val partialDir = Files.createDirectory(owned("downloads/JM101/.1106.parts"))
        val partial = Files.writeString(partialDir.resolve("page.jpg"), "keep resumable data")
        val title = owned("downloads/JM101/title.txt")

        engine.submit(comic, listOf(completed, active))
        awaitCompleted(completed)
        withTimeout(10_000) { activeStarted.await() }
        check(Files.exists(completeFile))
        val activeSnapshot = owned("downloads/JM101/.1102.parts/task.json")
        check(Files.exists(activeSnapshot))
        val indexBeforeRemoval = Files.readString(index)
        val firstRequest = request()
        check(firstRequest.comics.single().chapters.map { it.chapterId } == listOf(-1105L, 1101L, 1102L, 1103L, 1104L))

        settings.value = settings.value.copy(downloadPath = elsewhere.toString())
        check(engine.removeDownloaded(firstRequest).directoryChanged)
        check(Files.exists(completeFile))
        settings.value = settings.value.copy(downloadPath = root.toString())

        // Simulate a file vanishing and a different kind of entry appearing after the dialog opened.
        Files.delete(missingFile)
        Files.delete(replacedFile)
        Files.createDirectory(replacedFile)
        val protected = Files.writeString(replacedFile.resolve("inside.txt"), "keep directory contents")

        val report = engine.removeDownloaded(firstRequest)
        check(report[ArchiveRemoval.Removed] == 2) { report }
        check(report[ArchiveRemoval.Missing] == 1 && report[ArchiveRemoval.Busy] == 1 && report[ArchiveRemoval.Failed] == 1) { report }
        check(!Files.exists(completeFile) && !Files.exists(signedChapter))
        check(Files.readString(activeLegacyFile) == "older archive" && Files.exists(activeSnapshot))
        check(Files.readString(otherComic) == "other comic")
        check(Files.readString(title) == comic.name && Files.readString(index) == indexBeforeRemoval)
        check(Files.readString(partial) == "keep resumable data" && Files.readString(protected) == "keep directory contents")
        check(Files.readString(stagedZip) == "keep staging file" && Files.readString(unrelated) == "keep unrelated file")
        check(engine.taskList.value.none { it.chapterId == completed.id })
        check(engine.taskList.value.single { it.chapterId == active.id }.state is ChapterDownloadState.Downloading)
        check(request().comics.single().chapters.single().chapterId == active.id)

        engine.submit(comic, listOf(completed))
        awaitCompleted(completed)
        check(Files.exists(completeFile))
        releaseActive.complete(Unit)
        awaitCompleted(active)
        check(engine.removeDownloaded(request())[ArchiveRemoval.Removed] == 2)
        check(engine.taskList.value.none { it.comicId == comic.id })
        check(engine.scanDownloaded().comics.single().comicId == 102)
        check(Files.exists(otherComic) && Files.exists(partial))
        println("DownloadedRemovalCheck passed")
    } finally {
        job.cancelAndJoin()
        check(temp == temp.toRealPath() && temp.fileName.toString().startsWith(prefix))
        Files.walk(temp).use { paths ->
            paths.sorted(java.util.Comparator.reverseOrder()).forEach { path ->
                check(path.normalize().startsWith(temp))
                Files.delete(path)
            }
        }
    }
}
