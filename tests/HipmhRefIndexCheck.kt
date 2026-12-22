package com.liar.jmcomicplus.data.network.hipmh

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import java.nio.file.Files

/** Runs with generated SQLDelight JVM classes. Exercise the v9→v10 migration and cold SQLite reopen. */
fun main() {
    val file = Files.createTempFile("ycomic-hipmh-refs-", ".db")
    val jdbc = "jdbc:sqlite:${file.toAbsolutePath()}"
    val key = "bToyMzQ3NQ"
    val chapter = HipmhChapterRef(key, "$key-SEQ1")
    try {
        val (workId, chapterId) = JdbcSqliteDriver(jdbc).use { driver ->
            AppDatabase.Schema.create(driver)
            check(AppDatabase.Schema.version >= 10L)
            driver.execute(null, "DROP TABLE hipmh_ref", 0)
            val other = AppDatabase(driver).baoziRefsQueries
            other.putBaoziRef(0L, "other-fixture", null)
            AppDatabase.Schema.migrate(driver, 9L, 10L)
            check(other.findBaoziId(0L, "other-fixture").executeAsOne() == 1L)

            val refs = HipmhRefIndex(driver)
            val ids = refs.workIdsFor(listOf(key, "bToOther", key))
            val workId = ids.first()
            val chapterId = refs.chapterIdsFor(listOf(chapter, chapter)).distinct().single()
            check(ids[0] == ids[2] && ids[0] != ids[1])
            check(isHipmhId(workId.toLong()) && isHipmhId(chapterId) && workId.toLong() != chapterId)
            check(isHipmhId(-699_999_999L) && !isHipmhId(-700_000_000L) && !isHipmhId(-600_000_000L))
            check(refs.workKeyFor(chapterId.toInt()) == null && refs.chapterFor(workId.toLong()) == null)
            check(refs.workKeyFor(42) == null && refs.chapterFor(Long.MIN_VALUE) == null)
            check(runCatching { refs.workIdsFor(listOf("../not-an-id")) }.isFailure)
            workId to chapterId
        }
        JdbcSqliteDriver(jdbc).use { driver ->
            val refs = HipmhRefIndex(driver)
            check(refs.workKeyFor(workId) == key && refs.chapterFor(chapterId) == chapter)
            check(refs.workIdsFor(listOf("bToOther", key)).last() == workId)
            check(refs.chapterIdsFor(listOf(chapter)).single() == chapterId)
        }
        println("Hipmh migration and cold SQLite work/chapter mappings passed")
    } finally {
        Files.deleteIfExists(file)
    }
}
