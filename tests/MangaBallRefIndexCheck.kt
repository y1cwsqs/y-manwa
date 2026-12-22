package com.liar.jmcomicplus.data.network.mangaball

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import kotlinx.coroutines.CancellationException
import java.nio.file.Files

/** Real generated queries, the 10→11 migration, and stable references after closing the database. */
fun main() {
    val file = Files.createTempFile("ycomic-mangaball-refs-", ".db")
    val jdbc = "jdbc:sqlite:${file.toAbsolutePath()}"
    val comic = "685154f0702284f834178433"
    val secondComic = "6b11321d58b1da5c4b223df4"
    val chapter = MangaBallChapterRef("6a169678499d4c97276521f8", comic)
    try {
        val (comicId, chapterId) = JdbcSqliteDriver(jdbc).use { driver ->
            AppDatabase.Schema.create(driver)
            check(AppDatabase.Schema.version >= 11L)
            driver.execute(null, "DROP TABLE manga_ball_ref", 0)
            val other = AppDatabase(driver).baoziRefsQueries
            other.putBaoziRef(0L, "fixture", null)
            AppDatabase.Schema.migrate(driver, 10L, 11L)
            check(other.findBaoziId(0L, "fixture").executeAsOne() > 0L)
            val refs = MangaBallRefIndex(driver)
            val ids = refs.comicIdsFor(listOf(comic, secondComic, comic))
            val chapterId = refs.chapterIdsFor(listOf(chapter, chapter)).distinct().single()
            check(ids[0] == ids[2] && ids[0] != ids[1] && layoutIdsAreValid(ids[0], chapterId))
            check(refs.comicFor(chapterId.toInt()) == null && refs.chapterFor(ids[0].toLong()) == null)
            check(refs.comicFor(42) == null && refs.chapterFor(Long.MIN_VALUE) == null)
            val abortedId = "000000000000000000000003"
            var seen = 0
            check(runCatching { refs.comicIdsFor(listOf(abortedId, comic)) {
                if (++seen == 2) throw CancellationException("fixture")
            } }.exceptionOrNull() is CancellationException)
            check(AppDatabase(driver).mangaBallRefsQueries.findMangaBallId(0L, abortedId, "").executeAsOneOrNull() == null)
            ids[0] to chapterId
        }
        JdbcSqliteDriver(jdbc).use { reopened ->
            val refs = MangaBallRefIndex(reopened)
            check(refs.comicFor(comicId) == comic)
            check(refs.chapterFor(chapterId) == chapter)
            check(refs.comicIdsFor(listOf(secondComic, comic)).last() == comicId)
            check(refs.chapterIdsFor(listOf(chapter)).single() == chapterId)
        }
        println("MangaBall migration, cancellation rollback and cold SQLite comic/chapter mappings passed")
    } finally {
        Files.deleteIfExists(file)
    }
}

private fun layoutIdsAreValid(comicId: Int, chapterId: Long): Boolean =
    isMangaBallId(comicId.toLong()) && isMangaBallId(chapterId) && comicId.toLong() != chapterId &&
        !isMangaBallId(-700_000_000L) && isMangaBallId(-700_000_001L) &&
        isMangaBallId(-799_999_999L) && !isMangaBallId(-800_000_000L)
