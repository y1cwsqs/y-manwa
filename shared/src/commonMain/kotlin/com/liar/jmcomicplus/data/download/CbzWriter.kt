package com.liar.jmcomicplus.data.download

import no.synth.kmpzip.okio.ZipOutputStream
import no.synth.kmpzip.zip.ZipEntry
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

object CbzWriter {

    internal fun pack(
        sourceDir: Path,
        targetArchive: Path,
        pages: List<String>,
        info: OfflinePageInfo,
        checkActive: () -> Unit,
    ) {
        val fileSystem = FileSystem.SYSTEM
        checkActive()
        require(pages.isNotEmpty() && pages.size == info.pageCount && pages.distinct().size == pages.size)
        val parent = targetArchive.parent!!
        fileSystem.createDirectories(parent)
        val staging = parent / ".${targetArchive.name}.new"
        try {
            fileSystem.sink(staging).buffer().use { sink ->
                val zip = ZipOutputStream(sink)
                try {
                    for (name in pages) {
                        checkActive()
                        val bytes = fileSystem.source(sourceDir / offlinePartName(name)).buffer().use { it.readByteArray() }
                        check(bytes.isNotEmpty()) { "下载图片不完整，请重试" }
                        zip.putNextEntry(ZipEntry(name))
                        zip.write(bytes)
                        zip.closeEntry()
                    }
                    zip.putNextEntry(ZipEntry(OFFLINE_INFO_ENTRY))
                    zip.write(info.toArchiveBytes())
                    zip.closeEntry()
                    zip.finish()
                } finally {
                    zip.close()
                }
            }
            // The old archive stays readable until the replacement is completely written.
            checkActive()
            fileSystem.atomicMove(staging, targetArchive)
        } finally {
            runCatching { fileSystem.delete(staging, mustExist = false) }
        }
    }
}
