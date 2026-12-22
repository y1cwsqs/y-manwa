package com.liar.jmcomicplus.data.download

import com.liar.jmcomicplus.data.network.ComicSources
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import no.synth.kmpzip.io.readBytes
import no.synth.kmpzip.okio.asSeekableSource
import no.synth.kmpzip.zip.ZipFile
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

data class DownloadedComic(
    val comicId: Int,
    val name: String,

    val chapters: List<DownloadedChapter>,
)

data class DownloadedChapter(
    val chapterId: Long,
    val fileName: String,
    val sizeBytes: Long,
)

internal data class DownloadedSnapshot(
    val root: Path? = null,
    val comics: List<DownloadedComic> = emptyList(),
)

internal enum class ArchiveRemoval { Removed, Missing, Busy, Failed }

internal data class DownloadRemovalResult(
    val counts: Map<ArchiveRemoval, Int> = emptyMap(),
    val directoryChanged: Boolean = false,
) {
    operator fun get(outcome: ArchiveRemoval): Int = counts[outcome] ?: 0
}

class LocalChapterSource(
    private val archivePath: Path,
) {
    private val fileSystem = FileSystem.SYSTEM
    val pageNames: List<String> by lazy {
        openZip().useZip { zip ->
            zip.entries.map { it.name }
                .filter { it.substringAfterLast('.', "").lowercase() in offlineImageExtensions }
                .sorted()
        }
    }

    val pageCount: Int get() = pageNames.size

    internal val pageInfo: OfflinePageInfo? by lazy {
        runCatching {
            openZip().useZip { zip ->
                val entry = zip.getEntry(OFFLINE_INFO_ENTRY) ?: return@useZip null
                if (entry.size !in 1L..OFFLINE_INFO_MAX_BYTES.toLong()) return@useZip null
                val stream = zip.getInputStream(entry)
                try {
                    val buffer = ByteArray(entry.size.toInt())
                    var offset = 0
                    while (offset < buffer.size) {
                        val read = stream.read(buffer, offset, buffer.size - offset)
                        if (read <= 0) return@useZip null
                        offset += read
                    }
                    if (stream.read() != -1) return@useZip null
                    parseOfflinePageInfo(buffer, pageCount)
                } finally {
                    stream.close()
                }
            }
        }.getOrNull()
    }

    fun readPage(index: Int): ByteArray? {
        val name = pageNames.getOrNull(index) ?: return null
        val raw = openZip().useZip { zip ->
            val entry = zip.getEntry(name) ?: return@useZip null
            val stream = zip.getInputStream(entry)
            try {
                stream.readBytes()
            } finally {
                runCatching { stream.close() }
            }
        } ?: return null
        // 兼容历史 CBZ：早期漫蛙图片因域名判定走了不解密分支，包内是密文。
        // 读到不是图片头时尝试解密，解不开就原样返回（禁漫等明文图不受影响）。
        return com.liar.jmcomicplus.data.network.manwa.ManwaApi.decryptImageBytesIfNeeded(raw)
    }

    private inline fun <T> ZipFile.useZip(block: (ZipFile) -> T): T {
        try {
            return block(this)
        } finally {
            runCatching { close() }
        }
    }

    private fun openZip(): ZipFile {
        val handle = fileSystem.openReadOnly(archivePath)
        return try {

            ZipFile(handle.asSeekableSource())
        } catch (e: Exception) {
            runCatching { handle.close() }
            throw e
        }
    }
}

class DownloadedLibrary(
    private val rootPathProvider: () -> String,
) {
    private val fileSystem = FileSystem.SYSTEM
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun readText(path: Path): String =
        fileSystem.source(path).buffer().use { it.readUtf8() }

    private fun writeBytes(path: Path, bytes: ByteArray) {
        fileSystem.sink(path).buffer().use { it.write(bytes) }
    }

    private val rootPath: String get() = rootPathProvider()

    private val root: Path get() = rootPath.toPath()

    internal fun resolvedRoot(): Path? = runCatching {
        fileSystem.canonicalize(root).takeIf { fileSystem.metadata(it).isDirectory }
    }.getOrNull()

    fun scan(): List<DownloadedComic> = snapshot().comics

    internal fun snapshot(): DownloadedSnapshot {
        val downloadRoot = resolvedRoot() ?: return DownloadedSnapshot()
        val comics = fileSystem.listOrNull(downloadRoot).orEmpty()
            .mapNotNull comic@{ comicDir ->
                val comicId = comicDir.name
                    .removePrefix(DownloadPaths.COMIC_FOLDER_PREFIX)
                    .toIntOrNull() ?: return@comic null
                if (comicDir.name != "${DownloadPaths.COMIC_FOLDER_PREFIX}$comicId" ||
                    !runCatching { isLocalDirectory(comicDir) }.getOrDefault(false)
                ) return@comic null
                val chapters = fileSystem.listOrNull(comicDir).orEmpty()
                    .filter { it.name.endsWith(CBZ_SUFFIX) && !it.name.startsWith(".") }
                    .mapNotNull chapter@{ file ->
                        val chapterId = file.name.removeSuffix(CBZ_SUFFIX).toLongOrNull()
                            ?: return@chapter null
                        if (file.name != "$chapterId$CBZ_SUFFIX") return@chapter null
                        val metadata = runCatching { fileSystem.metadata(file) }.getOrNull()
                            ?: return@chapter null
                        if (!metadata.isRegularFile || metadata.symlinkTarget != null) return@chapter null
                        DownloadedChapter(chapterId, file.name, metadata.size ?: 0L)
                    }
                    .sortedBy { it.chapterId }
                DownloadedComic(
                    comicId = comicId,
                    name = readComicTitle(comicId, comicDir),
                    chapters = chapters,
                )
            }
            .filter { it.chapters.isNotEmpty() }
            .sortedBy { it.comicId }
        return DownloadedSnapshot(downloadRoot, comics)
    }

    fun localChapter(comicId: Int, chapterId: Long): LocalChapterSource? {
        val path = chapterArchivePath(comicId, chapterId)
        if (!fileSystem.exists(path)) return null
        return runCatching { LocalChapterSource(path).takeIf { it.pageCount > 0 } }.getOrNull()
    }

    // Called by the engine while it prevents the same chapter from getting a new writer.
    // Construct the exact archive path from IDs, never from a display title or filename.
    internal fun removeCompletedArchive(downloadRoot: Path, comicId: Int, chapterId: Long): ArchiveRemoval =
        runCatching {
            val comicDir = downloadRoot.downloadComicDir(comicId)
            if (fileSystem.metadataOrNull(comicDir) == null) return@runCatching ArchiveRemoval.Missing
            if (!isLocalDirectory(comicDir)) return@runCatching ArchiveRemoval.Failed
            val archive = comicDir / "$chapterId$CBZ_SUFFIX"
            val metadata = fileSystem.metadataOrNull(archive) ?: return@runCatching ArchiveRemoval.Missing
            if (!metadata.isRegularFile || metadata.symlinkTarget != null || fileSystem.canonicalize(archive) != archive) {
                return@runCatching ArchiveRemoval.Failed
            }
            fileSystem.delete(archive, mustExist = true)
            ArchiveRemoval.Removed
        }.getOrDefault(ArchiveRemoval.Failed)

    private fun isLocalDirectory(path: Path): Boolean {
        val metadata = fileSystem.metadata(path)
        return metadata.isDirectory && metadata.symlinkTarget == null && fileSystem.canonicalize(path) == path
    }

    fun comicTitle(comicId: Int): String = readComicTitle(comicId, comicDirPath(comicId))

    private fun readComicTitle(comicId: Int, comicDir: Path): String {
        val titleFile = comicDir / COMIC_TITLE_FILE
        return runCatching {
            if (fileSystem.exists(titleFile)) {
                readText(titleFile).trim()
            } else {
                ""
            }
        }.getOrNull().orEmpty().ifBlank { ComicSources.displayReference(comicId) }
    }

    fun exportAll(targetRoot: String): Boolean = runCatching {
        val target = targetRoot.trimEnd('/').toPath()
        fileSystem.createDirectories(target)
        val comicDirs = fileSystem.listOrNull(root).orEmpty()
            .filter { it.name.startsWith(DownloadPaths.COMIC_FOLDER_PREFIX) }
        for (comicDir in comicDirs) {
            copyRecursively(comicDir, target / comicDir.name)
        }
    }.isSuccess

    private fun copyRecursively(sourceDir: Path, targetDir: Path) {
        fileSystem.createDirectories(targetDir)
        for (entry in fileSystem.list(sourceDir)) {
            val metadata = fileSystem.metadata(entry)
            val destination = targetDir / entry.name
            if (metadata.isDirectory) {
                copyRecursively(entry, destination)
            } else {

                fileSystem.source(entry).buffer().use { source ->
                    fileSystem.sink(destination).use { sink ->
                        source.readAll(sink)
                    }
                }
            }
        }
    }

    fun saveComicTitle(comicId: Int, name: String) {
        runCatching {
            val dir = comicDirPath(comicId)
            fileSystem.createDirectories(dir)
            val titleFile = dir / COMIC_TITLE_FILE
            if (!fileSystem.exists(titleFile)) {
                writeBytes(titleFile, name.encodeToByteArray())
            }
        }
    }

    fun saveChapterIndex(comicId: Int, chapters: List<Pair<Long, String>>) = saveChapterIndex(root, comicId, chapters)

    internal fun saveChapterIndex(downloadRoot: Path, comicId: Int, chapters: List<Pair<Long, String>>) {
        if (chapters.isEmpty()) return
        runCatching {
            val dir = downloadRoot.downloadComicDir(comicId)
            fileSystem.createDirectories(dir)
            val file = dir / CHAPTER_INDEX_FILE
            val combined = chapters.toMap().toMutableMap()
            for ((chapterId, title) in readChapterIndex(file)) {
                if (chapterId !in combined) combined[chapterId] = title
            }
            val staging = dir / ".$CHAPTER_INDEX_FILE.new"
            try {
                writeBytes(
                    staging,
                    json.encodeToString(combined.map { (id, title) -> ChapterTitle(id, title) }).encodeToByteArray(),
                )
                fileSystem.atomicMove(staging, file)
            } finally {
                runCatching { fileSystem.delete(staging, mustExist = false) }
            }
        }
    }

    fun chapterIndex(comicId: Int): Map<Long, String> = readChapterIndex(comicDirPath(comicId) / CHAPTER_INDEX_FILE)

    private fun readChapterIndex(file: Path): Map<Long, String> = runCatching {
        if (fileSystem.exists(file)) {
            readText(file)
        } else {
            ""
        }
    }.getOrNull()
        ?.let { raw -> runCatching { json.decodeFromString<List<ChapterTitle>>(raw) }.getOrNull() }
        ?.associate { it.chapterId to it.title }
        .orEmpty()

    fun chapterArchivePath(comicId: Int, chapterId: Long): Path = chapterArchivePath(root, comicId, chapterId)

    internal fun chapterArchivePath(downloadRoot: Path, comicId: Int, chapterId: Long): Path =
        downloadRoot.downloadComicDir(comicId) / "$chapterId$CBZ_SUFFIX"

    private fun comicDirPath(comicId: Int): Path = root.downloadComicDir(comicId)

    @Serializable
    private data class ChapterTitle(
        val chapterId: Long,
        val title: String,
    )

    private companion object {
        const val CBZ_SUFFIX = ".cbz"
        const val COMIC_TITLE_FILE = "title.txt"
        const val CHAPTER_INDEX_FILE = "chapters.json"
    }
}

internal fun Path.downloadComicDir(comicId: Int): Path = this / "${DownloadPaths.COMIC_FOLDER_PREFIX}$comicId"

private fun FileSystem.listOrNull(path: Path): List<Path>? =
    runCatching { list(path) }.getOrNull()
