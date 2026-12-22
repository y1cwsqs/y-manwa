package com.liar.jmcomicplus.data.download

import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ChapterImages
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toPath

/** Real files and production queue, with entirely synthetic image manifests and bytes. */
fun main() = runBlocking {
    val prefix = "ycomic-recovery-"
    val root = Files.createTempDirectory(prefix).toRealPath()
    check(root.fileName.toString().startsWith(prefix))
    try {
        checkPausedQueueAndCatalog(Files.createDirectory(root.resolve("catalog")))
        checkChangedPlan(Files.createDirectory(root.resolve("changed-plan")))
        checkInterruptedPlan(Files.createDirectory(root.resolve("interrupted-plan")))
        checkBoundRoots(Files.createDirectory(root.resolve("directory-change")))
        checkCancelledArchiveCommit(Files.createDirectory(root.resolve("cancelled-pack")))
        println("DownloadRecoveryCheck passed")
    } finally {
        check(root == root.toRealPath() && root.fileName.toString().startsWith(prefix))
        Files.walk(root).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { path ->
                check(path.normalize().startsWith(root))
                Files.delete(path)
            }
        }
    }
}

private suspend fun checkPausedQueueAndCatalog(root: Path) {
    val job = SupervisorJob()
    val settings = MutableStateFlow(AppSettings(downloadPath = root.toString(), maxConcurrentDownloads = 1))
    val library = DownloadedLibrary { root.toString() }
    val chapter = ComicChapter(3_001, "Shared chapter")
    val unselected = ComicChapter(3_000, "Earlier chapter")
    val first = JmComic(201, "First", chapters = listOf(unselected, chapter))
    val second = JmComic(202, "Second", chapters = listOf(chapter))
    val started = CompletableDeferred<Unit>()
    val calls = AtomicInteger()
    val engine = DownloadEngine(
        CoroutineScope(job + Dispatchers.Default), DownloadPaths(settings), settings,
        chapterImagesProvider = { fixtureImages("fixture/page.jpg") },
        imageBytesProvider = { _, _ ->
            if (calls.incrementAndGet() == 1) {
                started.complete(Unit)
                awaitCancellation()
            }
            byteArrayOf(1, 2, 3)
        },
    )
    try {
        engine.submit(first, listOf(chapter))
        withTimeout(10_000) { started.await() }
        check(library.chapterIndex(first.id).keys.toList() == listOf(unselected.id, chapter.id))
        engine.submit(second, listOf(chapter))
        withTimeout(10_000) { engine.taskList.first { tasks -> tasks.any { it.comicId == second.id } } }
        engine.pauseAll()
        withTimeout(10_000) {
            engine.overview.first { !it.isRunning && it.activeCount == 0 && it.pendingCount == 1 }
        }
        check(engine.taskList.value.single { it.comicId == first.id }.state is ChapterDownloadState.Paused)
        engine.resumeAll()
        engine.awaitState(first.id, chapter.id) { it == ChapterDownloadState.Completed }
        engine.awaitState(second.id, chapter.id) { it == ChapterDownloadState.Completed }
        check(library.localChapter(first.id, chapter.id)?.pageCount == 1)
        check(library.localChapter(second.id, chapter.id)?.pageCount == 1)

        val added = ComicChapter(3_002, "Later chapter")
        engine.submit(first.copy(chapters = emptyList()), listOf(added))
        engine.awaitState(first.id, added.id) { it == ChapterDownloadState.Completed }
        check(library.chapterIndex(first.id) == mapOf(
            unselected.id to unselected.title, chapter.id to chapter.title, added.id to added.title,
        ))
    } finally {
        job.cancelAndJoin()
    }
}

private suspend fun checkChangedPlan(root: Path) {
    val job = SupervisorJob()
    val settings = MutableStateFlow(AppSettings(downloadPath = root.toString(), imageConcurrency = 2))
    val comic = JmComic(301, "Retry a changed page plan")
    val chapter = ComicChapter(3_101, "Synthetic chapter")
    val parts = root.resolve("JM301/.3101.parts")
    val firstPart = parts.resolve(offlinePartName("00000.jpg"))
    val archive = root.resolve("JM301/3101.cbz")
    val manifestRequests = AtomicInteger()
    val engine = DownloadEngine(
        CoroutineScope(job + Dispatchers.Default), DownloadPaths(settings), settings,
        chapterImagesProvider = {
            when (manifestRequests.incrementAndGet()) {
                1 -> fixtureImages("fixture/old.jpg", "fixture/unavailable.jpg")
                2 -> null // A retry without connectivity must leave the previous plan intact.
                else -> fixtureImages("fixture/new.jpg", "fixture/available.jpg")
            }
        },
        imageBytesProvider = { _, url ->
            when (url) {
                "fixture/old.jpg" -> byteArrayOf(11)
                "fixture/unavailable.jpg" -> {
                    awaitFile(firstPart)
                    byteArrayOf()
                }
                "fixture/new.jpg" -> byteArrayOf(22)
                "fixture/available.jpg" -> byteArrayOf(33)
                else -> error("Unexpected synthetic URL")
            }
        },
    )
    try {
        engine.submit(comic, listOf(chapter))
        engine.awaitState(comic.id, chapter.id) { it is ChapterDownloadState.Failed }
        check(!Files.exists(archive) && Files.readAllBytes(firstPart).contentEquals(byteArrayOf(11)))
        engine.resumeAll()
        engine.awaitState(comic.id, chapter.id) {
            it is ChapterDownloadState.Failed && it.reason == "章节图片列表获取失败"
        }
        check(Files.readAllBytes(firstPart).contentEquals(byteArrayOf(11)))
        engine.resumeAll()
        engine.awaitState(comic.id, chapter.id) { it == ChapterDownloadState.Completed }
        check(manifestRequests.get() == 3 && !Files.exists(parts))
        check(archivePage(archive, "00000.jpg").contentEquals(byteArrayOf(22)))
        check(archivePage(archive, "00001.jpg").contentEquals(byteArrayOf(33)))
    } finally {
        job.cancelAndJoin()
    }
}

private suspend fun checkInterruptedPlan(root: Path) {
    val settings = MutableStateFlow(AppSettings(downloadPath = root.toString(), imageConcurrency = 2))
    val comic = JmComic(401, "Resume existing bytes")
    val chapter = ComicChapter(4_101, "Synthetic chapter")
    val parts = root.resolve("JM401/.4101.parts")
    val firstJob = SupervisorJob()
    val first = DownloadEngine(
        CoroutineScope(firstJob + Dispatchers.Default), DownloadPaths(settings), settings,
        chapterImagesProvider = { fixtureImages("fixture/saved.jpg", "fixture/remaining.jpg") },
        imageBytesProvider = { _, url -> if (url.endsWith("/saved.jpg")) byteArrayOf(44) else awaitCancellation() },
    )
    try {
        first.submit(comic, listOf(chapter))
        awaitFile(parts.resolve(offlinePartName("00000.jpg")))
        check(Files.exists(parts.resolve("task.json")))
    } finally {
        firstJob.cancelAndJoin()
    }

    val resumedJob = SupervisorJob()
    val resumedStarted = CompletableDeferred<Unit>()
    val remainingRequests = AtomicInteger()
    val resumed = DownloadEngine(
        CoroutineScope(resumedJob + Dispatchers.Default), DownloadPaths(settings), settings,
        chapterImagesProvider = { error("An intact snapshot must not fetch its manifest again") },
        imageBytesProvider = { _, url ->
            check(url == "fixture/remaining.jpg") { "Must keep the already downloaded page" }
            if (remainingRequests.incrementAndGet() == 1) {
                resumedStarted.complete(Unit)
                awaitCancellation()
            }
            byteArrayOf(55)
        },
    )
    try {
        resumed.submit(comic, listOf(chapter))
        withTimeout(10_000) { resumedStarted.await() }
        resumed.pauseAll()
        resumed.awaitState(comic.id, chapter.id) { it == ChapterDownloadState.Paused }
        val differentRoot = root.resolve("new-root")
        settings.value = settings.value.copy(downloadPath = differentRoot.toString())
        withTimeout(10_000) { resumed.taskList.first { it.isEmpty() } }
        resumed.resumeAll()
        val archive = root.resolve("JM401/4101.cbz")
        awaitFile(archive)
        check(!Files.exists(differentRoot))
        settings.value = settings.value.copy(downloadPath = root.toString())
        resumed.awaitState(comic.id, chapter.id) { it == ChapterDownloadState.Completed }
        check(archivePage(archive, "00000.jpg").contentEquals(byteArrayOf(44)))
        check(archivePage(archive, "00001.jpg").contentEquals(byteArrayOf(55)))
        check(!Files.exists(parts))
    } finally {
        resumedJob.cancelAndJoin()
    }
}

private suspend fun checkBoundRoots(root: Path) {
    val oldRoot = Files.createDirectory(root.resolve("old-root"))
    val newRoot = root.resolve("new-root") // The new directory may not exist until its first submission.
    val job = SupervisorJob()
    val settings = MutableStateFlow(AppSettings(downloadPath = oldRoot.toString(), maxConcurrentDownloads = 2, imageConcurrency = 2))
    val oldChapter = ComicChapter(5_101, "Title in old root")
    val newChapter = oldChapter.copy(title = "Title in new root")
    val oldComic = JmComic(501, "Original catalog", chapters = listOf(ComicChapter(5_100, "Earlier"), oldChapter))
    val newComic = oldComic.copy(chapters = listOf(newChapter, ComicChapter(5_102, "Later")))
    val oldComicDir = oldRoot.resolve("JM501")
    val newComicDir = newRoot.resolve("JM501")
    val oldParts = oldComicDir.resolve(".5101.parts")
    val oldStarted = CompletableDeferred<Unit>()
    val manifests = AtomicInteger()
    val oldFirstRequests = AtomicInteger()
    val oldSecondRequests = AtomicInteger()
    val engine = DownloadEngine(
        CoroutineScope(job + Dispatchers.Default), DownloadPaths(settings), settings,
        chapterImagesProvider = {
            when (manifests.incrementAndGet()) {
                1 -> fixtureImages("fixture/old-first.jpg", "fixture/old-second.jpg")
                2 -> fixtureImages("fixture/new-first.jpg", "fixture/new-second.jpg")
                else -> error("A paused task should reuse its own plan")
            }
        },
        imageBytesProvider = { _, url ->
            when (url) {
                "fixture/old-first.jpg" -> { oldFirstRequests.incrementAndGet(); byteArrayOf(11) }
                "fixture/old-second.jpg" -> {
                    if (oldSecondRequests.incrementAndGet() == 1) {
                        oldStarted.complete(Unit)
                        awaitCancellation()
                    }
                    byteArrayOf(12)
                }
                "fixture/new-first.jpg" -> byteArrayOf(21)
                "fixture/new-second.jpg" -> byteArrayOf(22)
                else -> error("Unexpected synthetic URL")
            }
        },
    )
    try {
        engine.submit(oldComic, listOf(oldChapter))
        withTimeout(10_000) { oldStarted.await() }
        awaitFile(oldParts.resolve(offlinePartName("00000.jpg")))
        engine.pauseAll()
        engine.awaitState(oldComic.id, oldChapter.id) { it == ChapterDownloadState.Paused }
        settings.value = settings.value.copy(downloadPath = newRoot.toString())
        withTimeout(10_000) { engine.taskList.first { it.isEmpty() } }
        check(engine.scanDownloaded().comics.isEmpty())

        engine.submit(newComic, listOf(newChapter))
        engine.awaitState(newComic.id, newChapter.id) { it == ChapterDownloadState.Pending }
        check(engine.taskList.value.single().chapterTitle == newChapter.title)
        engine.resumeAll()
        engine.awaitState(newComic.id, newChapter.id) { it == ChapterDownloadState.Completed }
        val newArchive = newComicDir.resolve("5101.cbz")
        val oldArchive = oldComicDir.resolve("5101.cbz")
        awaitFile(oldArchive)
        check(manifests.get() == 2 && oldFirstRequests.get() == 1)
        check(archivePage(oldArchive, "00000.jpg").contentEquals(byteArrayOf(11)))
        check(archivePage(oldArchive, "00001.jpg").contentEquals(byteArrayOf(12)))
        check(archivePage(newArchive, "00000.jpg").contentEquals(byteArrayOf(21)))
        check(archivePage(newArchive, "00001.jpg").contentEquals(byteArrayOf(22)))
        fun savedCatalog(path: Path, id: Int) = DownloadedLibrary { path.toString() }.chapterIndex(id).toList()
        check(savedCatalog(oldRoot, oldComic.id) == oldComic.chapters.map { it.id to it.title })
        check(savedCatalog(newRoot, newComic.id) == newComic.chapters.map { it.id to it.title })
        check(engine.taskList.value.single().chapterTitle == newChapter.title)
        check(engine.removeDownloaded(engine.scanDownloaded())[ArchiveRemoval.Removed] == 1)
        check(!Files.exists(newArchive) && Files.exists(oldArchive) && engine.taskList.value.isEmpty())

        settings.value = settings.value.copy(downloadPath = oldRoot.toString())
        engine.awaitState(oldComic.id, oldChapter.id) { it == ChapterDownloadState.Completed }
        check(!Files.exists(oldParts) && engine.taskList.value.single().chapterTitle == oldChapter.title)
    } finally {
        job.cancelAndJoin()
    }
}

private fun fixtureImages(vararg urls: String) = ChapterImages(urls.toList(), Int.MAX_VALUE, "")

private fun checkCancelledArchiveCommit(root: Path) {
    val parts = Files.createDirectory(root.resolve(".1.parts"))
    val target = Files.writeString(root.resolve("1.cbz"), "Previous archive")
    val page = "00000.jpg"
    val stagedPage = Files.write(parts.resolve(offlinePartName(page)), byteArrayOf(1, 2, 3))
    val archiveInfo = OfflinePageInfo(OFFLINE_INFO_VERSION, 1L, PageDecodeOptions(1, Int.MAX_VALUE, false), listOf("fixture.jpg"))
    val result = runCatching {
        CbzWriter.pack(parts.toString().toPath(), target.toString().toPath(), listOf(page), archiveInfo) {
            // Pause once the staged ZIP is complete, just before committing it over the old archive.
            val stagedZip = root.resolve(".1.cbz.new")
            if (Files.exists(stagedZip) && Files.size(stagedZip) > 0) throw CancellationException("Fixture pause")
        }
    }
    check(result.exceptionOrNull() is CancellationException)
    check(Files.readString(target) == "Previous archive")
    check(Files.exists(stagedPage) && !Files.exists(root.resolve(".1.cbz.new")))
}

private suspend fun awaitFile(path: Path) = withTimeout(10_000) {
    while (!Files.exists(path)) delay(10)
}

private suspend fun DownloadEngine.awaitState(comicId: Int, chapterId: Long, matches: (ChapterDownloadState) -> Boolean) =
    withTimeout(10_000) {
        taskList.first { tasks -> tasks.any { it.comicId == comicId && it.chapterId == chapterId && matches(it.state) } }
    }

private fun archivePage(path: Path, name: String): ByteArray = ZipFile(path.toFile()).use { zip ->
    zip.getInputStream(checkNotNull(zip.getEntry(name))).use { it.readAllBytes() }
}
