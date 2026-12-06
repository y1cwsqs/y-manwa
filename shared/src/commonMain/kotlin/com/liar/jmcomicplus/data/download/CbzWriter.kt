package com.liar.jmcomicplus.data.download

import no.synth.kmpzip.okio.ZipOutputStream
import no.synth.kmpzip.zip.ZipEntry
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

private const val TASK_SNAPSHOT_FILE = "task.json"

object CbzWriter {

    fun pack(sourceDir: Path, targetArchive: Path) {
        val fileSystem = FileSystem.SYSTEM
        if (fileSystem.exists(targetArchive)) {
            fileSystem.delete(targetArchive)
        }
        fileSystem.createDirectories(targetArchive.parent!!)
        val imageFiles = fileSystem.list(sourceDir)
            .filter { it.name != TASK_SNAPSHOT_FILE }
            .sortedBy { it.name }
        val sink = fileSystem.sink(targetArchive).buffer()
        try {
            val zip = ZipOutputStream(sink)
            try {
                imageFiles.forEach { file ->
                    val bytes = fileSystem.source(file).buffer().use { it.readByteArray() }
                    zip.putNextEntry(ZipEntry(file.name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
                zip.finish()
            } finally {
                zip.close()
            }
        } finally {
            sink.close()
        }
    }
}
