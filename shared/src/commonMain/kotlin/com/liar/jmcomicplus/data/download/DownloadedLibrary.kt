package com.liar.jmcomicplus.data.download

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

class LocalChapterSource(
    private val archivePath: Path,
) {
    private val fileSystem = FileSystem.SYSTEM
    val pageNames: List<String> by lazy {
        openZip().useZip { zip ->
            zip.entries.map { it.name }.filterNot { it.endsWith('/') }.sorted()
        }
    }

    val pageCount: Int get() = pageNames.size

    fun readPage(index: Int): ByteArray? {
        val name = pageNames.getOrNull(index) ?: return null
        return openZip().useZip { zip ->
            val entry = zip.getEntry(name) ?: return@useZip null
            val stream = zip.getInputStream(entry)
            try {
                stream.readBytes()
            } finally {
                runCatching { stream.close() }
            }
        }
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

    fun scan(): List<DownloadedComic> {
        if (!fileSystem.exists(root)) return emptyList()
        val comics = fileSystem.listOrNull(root).orEmpty()
            .filter { it.name.startsWith(DownloadPaths.COMIC_FOLDER_PREFIX) }
            .mapNotNull { comicDir ->
                val comicId = comicDir.name
                    .removePrefix(DownloadPaths.COMIC_FOLDER_PREFIX)
                    .toIntOrNull() ?: return@mapNotNull null
                val chapters = fileSystem.listOrNull(comicDir).orEmpty()
                    .filter { it.name.endsWith(CBZ_SUFFIX) && !it.name.startsWith(".") }
                    .mapNotNull { file ->
                        val chapterId = file.name.removeSuffix(CBZ_SUFFIX).toLongOrNull()
                            ?: return@mapNotNull null
                        val size = runCatching { fileSystem.metadata(file).size ?: 0L }.getOrDefault(0L)
                        DownloadedChapter(chapterId, file.name, size)
                    }
                    .sortedBy { it.chapterId }
                DownloadedComic(
                    comicId = comicId,
                    name = comicTitle(comicId),
                    chapters = chapters,
                )
            }
            .filter { it.chapters.isNotEmpty() }
            .sortedBy { it.comicId }
        return comics
    }

    fun localChapter(comicId: Int, chapterId: Long): LocalChapterSource? {
        val path = chapterArchivePath(comicId, chapterId)
        if (!fileSystem.exists(path)) return null
        return runCatching { LocalChapterSource(path) }.getOrNull()
    }

    fun deleteComic(comicId: Int): Boolean = runCatching {
        val dir = comicDirPath(comicId)
        if (fileSystem.exists(dir)) {
            fileSystem.deleteRecursively(dir)
        }
    }.isSuccess

    fun deleteComics(comicIds: Collection<Int>) {
        comicIds.forEach { deleteComic(it) }
    }

    fun comicTitle(comicId: Int): String {
        val titleFile = comicDirPath(comicId) / COMIC_TITLE_FILE
        return runCatching {
            if (fileSystem.exists(titleFile)) {
                readText(titleFile).trim()
            } else {
                ""
            }
        }.getOrNull().orEmpty().ifBlank { "JM$comicId" }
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

    fun saveChapterIndex(comicId: Int, chapters: List<Pair<Long, String>>) {
        runCatching {
            val file = comicDirPath(comicId) / CHAPTER_INDEX_FILE
            writeBytes(
                file,
                json.encodeToString(
                    chapters.map { ChapterTitle(chapterId = it.first, title = it.second) },
                ).encodeToByteArray(),
            )
        }
    }

    fun chapterIndex(comicId: Int): Map<Long, String> = runCatching {
        val file = comicDirPath(comicId) / CHAPTER_INDEX_FILE
        if (fileSystem.exists(file)) {
            readText(file)
        } else {
            ""
        }
    }.getOrNull()
        ?.let { raw -> runCatching { json.decodeFromString<List<ChapterTitle>>(raw) }.getOrNull() }
        ?.associate { it.chapterId to it.title }
        .orEmpty()

    fun chapterArchivePath(comicId: Int, chapterId: Long): Path =
        (rootPath + "/JM$comicId/$chapterId$CBZ_SUFFIX").toPath()

    private fun comicDirPath(comicId: Int): Path = (rootPath + "/JM$comicId").toPath()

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

private fun FileSystem.listOrNull(path: Path): List<Path>? =
    runCatching { list(path) }.getOrNull()
