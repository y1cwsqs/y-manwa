package com.liar.jmcomicplus.data.download

import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.MAX_DOWNLOAD_CHAPTERS
import com.liar.jmcomicplus.data.model.MAX_DOWNLOAD_IMAGES_PER_CHAPTER
import com.liar.jmcomicplus.data.network.ChapterImages
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

class DownloadEngine(
    private val scope: CoroutineScope,
    private val paths: DownloadPaths,
    private val settingsState: kotlinx.coroutines.flow.StateFlow<AppSettings>,

    private val chapterImagesProvider: suspend (chapterId: Long) -> ChapterImages?,

    private val imageBytesProvider: suspend (chapterId: Long, url: String) -> ByteArray,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val fileSystem = okio.FileSystem.SYSTEM
    private val library = DownloadedLibrary(paths::root)

    private fun readText(path: okio.Path): String =
        fileSystem.source(path).buffer().use { it.readUtf8() }

    private fun writeBytes(path: okio.Path, bytes: ByteArray) {
        fileSystem.sink(path).buffer().use { it.write(bytes) }
    }
    private val speedLimiter = TokenBucket {
        settingsState.value.downloadSpeedLimit.toLong() * 1024L
    }

    private data class TaskKey(val root: Path, val comicId: Int, val chapterId: Long)

    private inner class Task(
        val root: Path,
        val comicId: Int,
        val comicName: String,
        val chapterId: Long,
        val chapterTitle: String,
        var imageUrls: List<String>,
        var decode: PageDecodeOptions? = null,
    ) {
        var downloadedImages = 0
        var totalImages = 0
        var downloadedBytes = 0L
        var totalBytes = 0L
        var speedBytesPerSecond = 0L
        var state: ChapterDownloadState = ChapterDownloadState.Pending
        var job: Job? = null
        var refreshPlan = false

        var sessionBytes = 0L
    }

    private val mutex = Mutex()
    private val tasks = LinkedHashMap<TaskKey, Task>()
    private var paused = false
    private var visibleRoot = taskRoot(paths.root())

    private val _taskList = MutableStateFlow<List<DownloadTaskUi>>(emptyList())
    val taskList: StateFlow<List<DownloadTaskUi>> = _taskList.asStateFlow()

    private val _overview = MutableStateFlow(DownloadOverview())
    val overview: StateFlow<DownloadOverview> = _overview.asStateFlow()

    private val archiveRevision = MutableStateFlow(0L)
    private val downloadPathChanges = settingsState.map { it.downloadPath }.distinctUntilChanged()
    internal val downloadedChanges = combine(archiveRevision, downloadPathChanges) { _, _ -> Unit }
    private val restoredTasks = visibleRoot.let { startupRoot -> scope.launch { resumeInterruptedTasks(startupRoot) } }

    init {
        scope.launch {
            downloadPathChanges.collect {
                val root = taskRoot(paths.root())
                mutex.withLock {
                    visibleRoot = root
                    publishLocked()
                }
            }
        }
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
        val requestedRoot = paths.root()
        scope.launch {
            restoredTasks.join()
            val root = taskRoot(requestedRoot)
            mutex.withLock {
                val catalog = (comic.chapters + chapters).distinctBy { it.id }
                library.saveChapterIndex(root, comic.id, catalog.map { it.id to it.title })
                chapters.forEach { chapter ->
                    val key = TaskKey(root, comic.id, chapter.id)
                    val existing = tasks[key]
                    if (existing != null && (existing.job != null || existing.state != ChapterDownloadState.Completed)) return@forEach
                    if (hasDownload(root, comic.id, chapter.id)) return@forEach
                    tasks[key] = Task(
                        root = root,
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

    private suspend fun resumeInterruptedTasks(root: Path) {
        val comicDirs = fileSystem.listOrNull(root) ?: return
        comicDirs.filter { it.name.startsWith(DownloadPaths.COMIC_FOLDER_PREFIX) }
            .forEach { comicDir ->
                val comicId = comicDir.name.removePrefix(DownloadPaths.COMIC_FOLDER_PREFIX).toIntOrNull() ?: return@forEach
                if (comicDir != root.downloadComicDir(comicId)) return@forEach
                val snapshot = runCatching {
                    fileSystem.list(comicDir)
                }.getOrNull() ?: return@forEach
                snapshot.filter { it.name.endsWith(PARTS_DIR_SUFFIX) }.forEach parts@{ partsDir ->
                    val chapterId = partsDir.name.removeSuffix(PARTS_DIR_SUFFIX).removePrefix(".").toLongOrNull()
                        ?: return@parts
                    if (partsDir.name != ".$chapterId$PARTS_DIR_SUFFIX") return@parts
                    val taskSnapshot = readTaskSnapshot(partsDir, comicId, chapterId) ?: return@parts
                    if (hasDownload(root, comicId, chapterId)) return@parts
                    val key = TaskKey(root, comicId, chapterId)
                    mutex.withLock {
                        if (tasks.containsKey(key)) return@withLock
                        tasks[key] = Task(
                            root = root,
                            comicId = comicId,
                            comicName = taskSnapshot.comicName,
                            chapterId = chapterId,
                            chapterTitle = taskSnapshot.chapterTitle,
                            imageUrls = taskSnapshot.imageUrls.takeIf { taskSnapshot.version == OFFLINE_INFO_VERSION }.orEmpty(),
                            decode = taskSnapshot.decode.takeIf { taskSnapshot.version == OFFLINE_INFO_VERSION },
                        ).apply {
                            totalImages = imageUrls.size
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
                tasks.values.removeAll { it.isFinishedLocked && it.job == null }
                publishLocked()
            }
        }
    }

    internal suspend fun scanDownloaded(): DownloadedSnapshot = withContext(Dispatchers.IO) { library.snapshot() }

    internal suspend fun removeDownloaded(request: DownloadedSnapshot): DownloadRemovalResult = withContext(Dispatchers.IO) {
        restoredTasks.join()
        mutex.withLock {
            val root = request.root
            if (root == null || root != library.resolvedRoot()) {
                archiveRevision.value++
                return@withLock DownloadRemovalResult(directoryChanged = true)
            }
            val counts = mutableMapOf<ArchiveRemoval, Int>()
            for (comic in request.comics.distinctBy { it.comicId }) {
                for (chapter in comic.chapters.distinctBy { it.chapterId }) {
                    val key = TaskKey(root, comic.comicId, chapter.chapterId)
                    val task = tasks[key]
                    val outcome = if (task != null && (task.job != null || task.state != ChapterDownloadState.Completed)) {
                        ArchiveRemoval.Busy
                    } else {
                        library.removeCompletedArchive(root, comic.comicId, chapter.chapterId)
                    }
                    if (outcome == ArchiveRemoval.Removed || outcome == ArchiveRemoval.Missing) {
                        tasks.remove(key)
                    }
                    counts[outcome] = (counts[outcome] ?: 0) + 1
                }
            }
            publishLocked()
            archiveRevision.value++
            DownloadRemovalResult(counts)
        }
    }

    private suspend fun scheduleLocked() {
        mutex.withLock {
            val maxConcurrent = settingsState.value.maxConcurrentDownloads.coerceIn(1, MAX_DOWNLOAD_CHAPTERS)
            if (paused) return
            val running = tasks.values.count { it.job != null }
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
        var completed = false
        var failure: Exception? = null
        try {
            val started = mutex.withLock {
                if (paused || task.state != ChapterDownloadState.Pending) false else {
                    task.state = ChapterDownloadState.Downloading(0, 0, 0, 0, 0)
                    publishLocked()
                    true
                }
            }
            if (!started) return
            val comicDir = task.root.downloadComicDir(task.comicId)
            ensureComicTitle(comicDir, task.comicName)
            val partsDir = comicDir / ".${task.chapterId}$PARTS_DIR_SUFFIX"
            val saved = readTaskSnapshot(partsDir, task.comicId, task.chapterId)
            prepareTask(task)
            if (saved?.version != OFFLINE_INFO_VERSION || saved.imageUrls != task.imageUrls || saved.decode != task.decode) {
                // Position-based part names are valid only for the plan that created them.
                // Clear old pages before replacing task.json, so an interruption cannot bless stale bytes.
                if (fileSystem.exists(partsDir)) {
                    fileSystem.list(partsDir).filter { it.name.startsWith(offlinePartName("")) }
                        .forEach { fileSystem.delete(it, mustExist = false) }
                }
            }
            writeTaskSnapshot(task, partsDir)
            val archivePath = library.chapterArchivePath(task.root, task.comicId, task.chapterId)
            val pages = task.imageUrls.mapIndexed { index, url -> partFileName(url, index) }
            val info = OfflinePageInfo(
                OFFLINE_INFO_VERSION, task.chapterId, checkNotNull(task.decode), task.imageUrls.map(::originalPageName),
            )

            // 图片级并发：单章内多张图同时下载（受 imageConcurrency 限制），大幅缩短单章耗时。
            val imageLimit = settingsState.value.imageConcurrency.coerceIn(1, MAX_DOWNLOAD_IMAGES_PER_CHAPTER)
            val imageSemaphore = Semaphore(imageLimit)
            coroutineScope {
                task.imageUrls.forEachIndexed { index, url ->
                    launch {
                        imageSemaphore.withPermit {
                            // 按页序号命名（00000.jpg/00001.jpg…），否则同名 URL 会互相覆盖、字典序还会把 10 排到 2 前面。
                            val name = pages[index]
                            // Old partial pages have no version prefix and aren't reused.
                            val staged = partsDir / offlinePartName(name)
                            // 新下载用实际字节数统计（metadata 在部分设备刚写入时会返回 0，导致速度恒为 0）；
                            // 已存在的图片才回退读文件大小（断点续传时跳过重下）。
                            val size: Long
                            val existingSize = runCatching { fileSystem.metadata(staged).size ?: 0L }.getOrDefault(0L)
                            if (existingSize <= 0L) {
                                val bytes = downloadWithRetry(task.chapterId, url)
                                speedLimiter.acquire(bytes.size)
                                currentCoroutineContext().ensureActive()
                                writeImageFile(staged, bytes)
                                size = bytes.size.toLong()
                            } else {
                                size = existingSize
                            }
                            mutex.withLock {
                                task.downloadedImages += 1
                                task.downloadedBytes += size
                                if (existingSize <= 0L) task.sessionBytes += size
                                if (task.state is ChapterDownloadState.Downloading) task.state = ChapterDownloadState.Downloading(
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

            val context = currentCoroutineContext()
            CbzWriter.pack(partsDir, archivePath, pages, info) { context.ensureActive() }
            completed = true
            withContext(NonCancellable) {
                runCatching { fileSystem.deleteRecursively(partsDir) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = e
        } finally {
            withContext(NonCancellable) {
                mutex.withLock {
                    task.job = null
                    if (failure is PageDownloadFailure) task.refreshPlan = true
                    if (completed) {
                        task.state = ChapterDownloadState.Completed
                        publishLocked()
                        archiveRevision.value++
                    } else if (task.state is ChapterDownloadState.Downloading) {
                        task.state = ChapterDownloadState.Failed(failure?.message ?: "下载已中断，请重试")
                        publishLocked()
                    }
                }
                scheduleLocked()
            }
        }
    }

    private suspend fun prepareTask(task: Task) {
        if (task.refreshPlan || task.decode == null || task.imageUrls.isEmpty()) {
            val images = chapterImagesProvider(task.chapterId)?.takeIf { it.urls.isNotEmpty() }
                ?: throw IllegalStateException("章节图片列表获取失败")
            task.imageUrls = images.urls
            task.decode = PageDecodeOptions.online(task.chapterId, images)
            task.refreshPlan = false
        }
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            task.totalImages = task.imageUrls.size
            task.downloadedImages = 0
            task.downloadedBytes = 0L
            task.sessionBytes = 0L
            task.speedBytesPerSecond = 0L
            task.state = ChapterDownloadState.Downloading(0, task.totalImages, 0, 0, 0)
            publishLocked()
        }
    }

    private suspend fun downloadWithRetry(chapterId: Long, url: String): ByteArray {
        var lastError: Exception? = null
        repeat(DOWNLOAD_RETRY_COUNT) { attempt ->
            try {
                return imageBytesProvider(chapterId, url).also { check(it.isNotEmpty()) { "收到空图片，请重试" } }
            } catch (e: CancellationException) {
                // A provider-local timeout/cancellation is a failed page; a paused job stays cancelled.
                currentCoroutineContext().ensureActive()
                lastError = e
            } catch (e: Exception) {
                lastError = e
            }
            if (attempt + 1 < DOWNLOAD_RETRY_COUNT) delay(RETRY_BACKOFF_BASE_MILLIS * (1L shl attempt))
        }
        throw PageDownloadFailure(lastError)
    }

    private class PageDownloadFailure(cause: Exception?) : Exception(cause?.message ?: "图片下载失败", cause)

    private fun writeImageFile(path: okio.Path, bytes: ByteArray) {
        fileSystem.createDirectories(path.parent!!)
        val temp = path.parent!! / ".${path.name}.tmp"
        try {
            writeBytes(temp, bytes)
            fileSystem.atomicMove(temp, path)
        } finally {
            runCatching { fileSystem.delete(temp, mustExist = false) }
        }
    }

    private fun writeTaskSnapshot(task: Task, partsDir: okio.Path) {
        fileSystem.createDirectories(partsDir)
        val snapshot = TaskSnapshot(
            comicId = task.comicId,
            comicName = task.comicName,
            chapterId = task.chapterId,
            chapterTitle = task.chapterTitle,
            imageUrls = task.imageUrls,
            decode = task.decode,
            version = OFFLINE_INFO_VERSION,
            savedAt = currentEpochSeconds(),
        )
        writeImageFile(partsDir / TASK_SNAPSHOT_FILE, json.encodeToString(snapshot).encodeToByteArray())
    }

    private fun readTaskSnapshot(partsDir: Path, comicId: Int, chapterId: Long): TaskSnapshot? =
        runCatching { json.decodeFromString<TaskSnapshot>(readText(partsDir / TASK_SNAPSHOT_FILE)) }.getOrNull()
            ?.takeIf { it.comicId == comicId && it.chapterId == chapterId }

    private fun ensureComicTitle(comicDir: Path, comicName: String) {
        runCatching {
            fileSystem.createDirectories(comicDir)
            val titleFile = comicDir / COMIC_TITLE_FILE
            if (!fileSystem.exists(titleFile)) {
                writeBytes(titleFile, comicName.encodeToByteArray())
            }
        }
    }

    private fun taskRoot(configured: String): Path = canonicalRoot(configured.toPath(normalize = true))

    private fun canonicalRoot(path: Path): Path {
        // A new root may not exist yet. Canonicalize its nearest existing parent to keep
        // task keys stable even after the directory is created or opened via an alias.
        val canonical = runCatching { fileSystem.canonicalize(path) }.getOrNull()
        if (canonical != null) return canonical
        val parent = path.parent ?: return path
        return canonicalRoot(parent) / path.name
    }

    private fun hasDownload(root: Path, comicId: Int, chapterId: Long): Boolean =
        runCatching {
            val archive = library.chapterArchivePath(root, comicId, chapterId)
            if (!fileSystem.exists(archive)) return@runCatching false
            val source = LocalChapterSource(archive)
            if (chapterId > 0) source.pageInfo?.chapterId == chapterId else source.pageCount > 0
        }.getOrDefault(false)

    private fun publishLocked() {
        val list = tasks.values.filter { it.root == visibleRoot }.map { task ->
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
            isRunning = !paused && (active.isNotEmpty() || unfinished.any { it.state == ChapterDownloadState.Pending }),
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
        val decode: PageDecodeOptions? = null,
        val version: Int = 0,
        val savedAt: Long = 0,
    )

    private companion object {
        const val PARTS_DIR_SUFFIX = ".parts"
        const val TASK_SNAPSHOT_FILE = "task.json"
        const val COMIC_TITLE_FILE = "title.txt"
        const val DOWNLOAD_RETRY_COUNT = 3
        const val RETRY_BACKOFF_BASE_MILLIS = 1_000L
    }
}

internal fun partFileName(url: String, index: Int): String {
    val rawExt = originalPageName(url).substringAfterLast('.', "jpg")
    val ext = rawExt.lowercase().takeIf {
        it in offlineImageExtensions
    } ?: "jpg"
    return "${index.toString().padStart(5, '0')}.$ext"
}

private fun okio.FileSystem.listOrNull(path: okio.Path): List<okio.Path>? =
    runCatching { list(path) }.getOrNull()
