package com.liar.jmcomicplus.data.download

import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ChapterImages
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

class DownloadEngine(
    private val scope: CoroutineScope,
    private val paths: DownloadPaths,
    private val settingsState: kotlinx.coroutines.flow.StateFlow<AppSettings>,

    private val chapterImagesProvider: suspend (chapterId: Long) -> ChapterImages?,

    private val imageBytesProvider: suspend (url: String) -> ByteArray,

    private val chapterIndexSaver: (comicId: Int, chapters: List<Pair<Long, String>>) -> Unit = { _, _ -> },
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val fileSystem = okio.FileSystem.SYSTEM

    private fun readText(path: okio.Path): String =
        fileSystem.source(path).buffer().use { it.readUtf8() }

    private fun writeBytes(path: okio.Path, bytes: ByteArray) {
        fileSystem.sink(path).buffer().use { it.write(bytes) }
    }
    private val speedLimiter = TokenBucket {
        settingsState.value.downloadSpeedLimit.toLong() * 1024L
    }

    private inner class Task(
        val comicId: Int,
        val comicName: String,
        val chapterId: Long,
        val chapterTitle: String,
        var imageUrls: List<String>,
    ) {
        var downloadedImages = 0
        var totalImages = 0
        var downloadedBytes = 0L
        var totalBytes = 0L
        var speedBytesPerSecond = 0L
        var state: ChapterDownloadState = ChapterDownloadState.Pending
        var job: Job? = null

        var sessionBytes = 0L
    }

    private val mutex = Mutex()
    private val tasks = LinkedHashMap<Long, Task>()
    private var paused = false
    private var speedWindowStart = 0L

    private val _taskList = MutableStateFlow<List<DownloadTaskUi>>(emptyList())
    val taskList: StateFlow<List<DownloadTaskUi>> = _taskList.asStateFlow()

    private val _overview = MutableStateFlow(DownloadOverview())
    val overview: StateFlow<DownloadOverview> = _overview.asStateFlow()

    init {
        scope.launch { resumeInterruptedTasks() }

        scope.launch {
            while (true) {
                delay(1_000)
                mutex.withLock {
                    val hasActive = tasks.values.any { it.state is ChapterDownloadState.Downloading }
                    if (!hasActive) return@withLock
                    tasks.values.forEach { task ->
                        task.speedBytesPerSecond = task.sessionBytes
                        task.sessionBytes = 0L
                    }
                    publishLocked()
                }
            }
        }
    }

    fun submit(comic: JmComic, chapters: List<ComicChapter>) {
        if (chapters.isEmpty()) return
        chapterIndexSaver(comic.id, chapters.map { it.id to it.title })
        scope.launch {
            mutex.withLock {
                chapters.forEach { chapter ->
                    if (tasks.containsKey(chapter.id)) return@forEach
                    if (isChapterDownloaded(comic.id, chapter.id)) return@forEach
                    tasks[chapter.id] = Task(
                        comicId = comic.id,
                        comicName = comic.name,
                        chapterId = chapter.id,
                        chapterTitle = chapter.title,
                        imageUrls = emptyList(),
                    )
                }
                publishLocked()
            }
            scheduleLocked()
        }
    }

    private suspend fun resumeInterruptedTasks() {
        val root = paths.root()
        val comicDirs = fileSystem.listOrNull(root.toPath()) ?: return
        comicDirs.filter { it.name.startsWith(DownloadPaths.COMIC_FOLDER_PREFIX) && it.name.dropPrefixIsDigits() }
            .forEach { comicDir ->
                val comicId = comicDir.name.removePrefix(DownloadPaths.COMIC_FOLDER_PREFIX).toIntOrNull() ?: return@forEach
                val snapshot = runCatching {
                    fileSystem.list(comicDir)
                }.getOrNull() ?: return@forEach
                snapshot.filter { it.name.endsWith(PARTS_DIR_SUFFIX) }.forEach { partsDir ->
                    val chapterId = partsDir.name.removeSuffix(PARTS_DIR_SUFFIX).removePrefix(".").toLongOrNull()
                        ?: return@forEach
                    val snapshotFile = partsDir / TASK_SNAPSHOT_FILE
                    if (!fileSystem.exists(snapshotFile)) return@forEach
                    if (fileSystem.exists(paths.chapterArchive(comicId, chapterId).toPath())) {

                        try {
                            fileSystem.deleteRecursively(partsDir)
                        } catch (e: Exception) {
                            Unit
                        }
                        return@forEach
                    }
                    val taskSnapshot = runCatching {
                        json.decodeFromString<TaskSnapshot>(readText(snapshotFile))
                    }.getOrNull() ?: return@forEach
                    mutex.withLock {
                        if (tasks.containsKey(chapterId)) return@withLock
                        tasks[chapterId] = Task(
                            comicId = comicId,
                            comicName = taskSnapshot.comicName,
                            chapterId = chapterId,
                            chapterTitle = taskSnapshot.chapterTitle,
                            imageUrls = taskSnapshot.imageUrls,
                        ).apply {
                            totalImages = taskSnapshot.imageUrls.size
                        }
                        publishLocked()
                    }
                }
            }
        scheduleLocked()
    }

    fun pauseAll() {
        scope.launch {
            mutex.withLock {
                paused = true
                tasks.values.forEach { task ->
                    if (task.state is ChapterDownloadState.Downloading) {
                        task.job?.cancel()
                        task.job = null
                        task.state = ChapterDownloadState.Paused
                    }
                }
                publishLocked()
            }
        }
    }

    fun resumeAll() {
        scope.launch {
            mutex.withLock {
                paused = false
                tasks.values.forEach { task ->
                    if (task.state is ChapterDownloadState.Paused ||
                        task.state is ChapterDownloadState.Failed
                    ) {
                        task.state = ChapterDownloadState.Pending
                    }
                }
                publishLocked()
            }
            scheduleLocked()
        }
    }

    fun clearFinished() {
        scope.launch {
            mutex.withLock {
                tasks.values.removeAll { it.isFinishedLocked }
                publishLocked()
            }
        }
    }

    private suspend fun scheduleLocked() {
        mutex.withLock {
            val maxConcurrent = settingsState.value.maxConcurrentDownloads.coerceIn(1, MAX_CONCURRENCY_CEILING)
            if (paused) return
            val running = tasks.values.count { it.state is ChapterDownloadState.Downloading }
            val slots = maxConcurrent - running
            if (slots <= 0) return
            tasks.values
                .filter { it.state == ChapterDownloadState.Pending && it.job == null }
                .take(slots)
                .forEach { task ->
                    task.job = scope.launch { runTask(task) }
                }
        }
    }

    private suspend fun runTask(task: Task) {
        try {
            prepareTask(task)
            ensureComicTitle(task.comicId, task.comicName)
            val partsDir = paths.chapterPartsDir(task.comicId, task.chapterId).toPath()
            writeTaskSnapshot(task, partsDir)
            val archivePath = paths.chapterArchive(task.comicId, task.chapterId).toPath()

            // 图片级并发：单章内多张图同时下载（受 imageConcurrency 限制），大幅缩短单章耗时。
            val imageLimit = settingsState.value.imageConcurrency.coerceIn(1, MAX_IMAGE_CONCURRENCY_CEILING)
            val imageSemaphore = Semaphore(imageLimit)
            coroutineScope {
                task.imageUrls.forEach { url ->
                    launch {
                        imageSemaphore.withPermit {
                            val imageFile = partsDir / partFileName(url)
                            // 新下载用实际字节数统计（metadata 在部分设备刚写入时会返回 0，导致速度恒为 0）；
                            // 已存在的图片才回退读文件大小（断点续传时跳过重下）。
                            val size: Long
                            if (!fileSystem.exists(imageFile)) {
                                val bytes = downloadWithRetry(url)
                                speedLimiter.acquire(bytes.size)
                                writeImageFile(imageFile, bytes)
                                size = bytes.size.toLong()
                            } else {
                                size = runCatching {
                                    fileSystem.metadata(imageFile).size ?: 0L
                                }.getOrDefault(0L)
                            }
                            mutex.withLock {
                                task.downloadedImages += 1
                                task.downloadedBytes += size
                                task.sessionBytes += size
                                task.state = ChapterDownloadState.Downloading(
                                    downloadedImages = task.downloadedImages,
                                    totalImages = task.totalImages,
                                    downloadedBytes = task.downloadedBytes,
                                    totalBytes = task.totalBytes,
                                    speedBytesPerSecond = task.speedBytesPerSecond,
                                )
                                publishLocked()
                            }
                        }
                    }
                }
            }

            CbzWriter.pack(partsDir, archivePath)
            mutex.withLock {
                task.state = ChapterDownloadState.Completed
                publishLocked()
            }
            try {
                fileSystem.deleteRecursively(partsDir)
            } catch (e: Exception) {
                Unit
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mutex.withLock {
                task.state = ChapterDownloadState.Failed(e.message ?: "下载失败")
                publishLocked()
            }
        } finally {
            mutex.withLock { task.job = null }
            scheduleLocked()
        }
    }

    private suspend fun prepareTask(task: Task) {
        if (task.imageUrls.isNotEmpty() && task.totalImages > 0) return
        val images = chapterImagesProvider(task.chapterId)
            ?: throw IllegalStateException("章节图片列表获取失败")
        mutex.withLock {
            task.imageUrls = images.urls
            task.totalImages = images.urls.size
            task.downloadedImages = 0
            task.state = ChapterDownloadState.Downloading(0, task.totalImages, 0, 0, 0)
            publishLocked()
        }
    }

    private suspend fun downloadWithRetry(url: String): ByteArray {
        var lastError: Exception? = null
        repeat(DOWNLOAD_RETRY_COUNT) { attempt ->
            try {
                return imageBytesProvider(url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                delay(RETRY_BACKOFF_BASE_MILLIS * (1L shl attempt))
            }
        }
        throw lastError ?: IllegalStateException("图片下载失败")
    }

    private fun writeImageFile(path: okio.Path, bytes: ByteArray) {
        fileSystem.createDirectories(path.parent!!)
        writeBytes(path, bytes)
    }

    private fun writeTaskSnapshot(task: Task, partsDir: okio.Path) {
        fileSystem.createDirectories(partsDir)
        val snapshot = TaskSnapshot(
            comicId = task.comicId,
            comicName = task.comicName,
            chapterId = task.chapterId,
            chapterTitle = task.chapterTitle,
            imageUrls = task.imageUrls,
            savedAt = currentEpochSeconds(),
        )
        writeBytes(partsDir / TASK_SNAPSHOT_FILE, json.encodeToString(snapshot).encodeToByteArray())
    }

    fun ensureComicTitle(comicId: Int, comicName: String) {
        runCatching {
            val comicDir = paths.comicDir(comicId).toPath()
            fileSystem.createDirectories(comicDir)
            val titleFile = comicDir / COMIC_TITLE_FILE
            if (!fileSystem.exists(titleFile)) {
                writeBytes(titleFile, comicName.encodeToByteArray())
            }
        }
    }

    private fun isChapterDownloaded(comicId: Int, chapterId: Long): Boolean =
        runCatching {
            fileSystem.exists(paths.chapterArchive(comicId, chapterId).toPath())
        }.getOrDefault(false)

    private fun publishLocked() {
        val list = tasks.values.map { task ->
            DownloadTaskUi(
                comicId = task.comicId,
                comicName = task.comicName,
                chapterId = task.chapterId,
                chapterTitle = task.chapterTitle,
                state = task.state,
            )
        }
        _taskList.value = list
        _overview.value = buildOverview(list)
    }

    private val Task.isFinishedLocked: Boolean
        get() = state is ChapterDownloadState.Completed || state is ChapterDownloadState.Failed

    private fun buildOverview(list: List<DownloadTaskUi>): DownloadOverview {
        val unfinished = list.filterNot { it.isFinished }
        val active = unfinished.map { it.state }
            .filterIsInstance<ChapterDownloadState.Downloading>()

        val fractions = unfinished.map { it.progressFraction }
        val percent = if (fractions.isEmpty()) 0 else (fractions.sum() / fractions.size * 100).toInt()
        return DownloadOverview(
            isRunning = !paused && active.isNotEmpty() || unfinished.any { it.state == ChapterDownloadState.Pending },
            totalProgressPercent = percent,
            totalSpeedBytesPerSecond = active.sumOf { it.speedBytesPerSecond },
            totalDownloadedBytes = active.sumOf { it.downloadedBytes },
            totalBytes = active.sumOf { it.totalBytes },
            activeCount = active.size,
            pendingCount = unfinished.count { it.state == ChapterDownloadState.Pending },
        )
    }

    @Serializable
    private data class TaskSnapshot(
        val comicId: Int,
        val comicName: String,
        val chapterId: Long,
        val chapterTitle: String,
        val imageUrls: List<String>,
        val savedAt: Long = 0,
    )

    private companion object {
        const val PARTS_DIR_SUFFIX = ".parts"
        const val TASK_SNAPSHOT_FILE = "task.json"
        const val COMIC_TITLE_FILE = "title.txt"
        const val DOWNLOAD_RETRY_COUNT = 3
        const val RETRY_BACKOFF_BASE_MILLIS = 1_000L
        const val MAX_CONCURRENCY_CEILING = 8
        const val MAX_IMAGE_CONCURRENCY_CEILING = 8
    }
}

internal fun partFileName(url: String): String {
    val filename = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
    return filename.ifBlank { "page.jpg" }.take(160)
}

private fun String.dropPrefixIsDigits(): Boolean =
    removePrefix(DownloadPaths.COMIC_FOLDER_PREFIX).toIntOrNull() != null

private fun okio.FileSystem.listOrNull(path: okio.Path): List<okio.Path>? =
    runCatching { list(path) }.getOrNull()
