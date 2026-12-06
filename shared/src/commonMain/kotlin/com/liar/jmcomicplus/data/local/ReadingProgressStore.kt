package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.ReadingProgress
import com.liar.jmcomicplus.data.network.currentEpochSeconds

class ReadingProgressStore(
    driver: SqlDriver,
) {
    private val queries = AppDatabase(driver).appDatabaseQueries

    fun save(comicId: Int, chapterId: Long, pageIndex: Int) = try {
        queries.upsertChapterRead(
            comicId.toLong(),
            chapterId,
            pageIndex.coerceAtLeast(0).toLong(),
            currentEpochSeconds(),
        )
    } catch (e: Exception) {
        Unit
    }

    fun loadAll(comicId: Int): List<ReadingProgress> = try {
        queries.selectChapterReads(comicId.toLong()).executeAsList().map { it.toModel() }
    } catch (e: Exception) {
        emptyList()
    }

    fun loadLatest(comicId: Int): ReadingProgress? = try {
        queries.selectLatestChapterRead(comicId.toLong()).executeAsOneOrNull()?.toModel()
    } catch (e: Exception) {
        null
    }

    fun loadChapter(comicId: Int, chapterId: Long): ReadingProgress? = try {
        queries
            .selectChapterReadOfChapter(comicId.toLong(), chapterId)
            .executeAsOneOrNull()
            ?.toModel()
    } catch (e: Exception) {
        null
    }

    fun readChapterIds(comicId: Int): Set<Long> =
        loadAll(comicId).mapTo(HashSet()) { it.chapterId }

    private fun com.liar.jmcomicplus.data.local.db.SelectChapterReads.toModel(): ReadingProgress =
        ReadingProgress(
            comicId = comicId.toInt(),
            chapterId = chapterId,
            pageIndex = pageIndex.toInt(),
            updatedAt = updatedAt,
        )

    private fun com.liar.jmcomicplus.data.local.db.SelectLatestChapterRead.toModel(): ReadingProgress =
        ReadingProgress(
            comicId = comicId.toInt(),
            chapterId = chapterId,
            pageIndex = pageIndex.toInt(),
            updatedAt = updatedAt,
        )

    private fun com.liar.jmcomicplus.data.local.db.SelectChapterReadOfChapter.toModel(): ReadingProgress =
        ReadingProgress(
            comicId = comicId.toInt(),
            chapterId = chapterId,
            pageIndex = pageIndex.toInt(),
            updatedAt = updatedAt,
        )
}
