package com.liar.jmcomicplus.data.network.baozi

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import io.ktor.http.Url
import java.nio.file.Files

/** Real generated queries, the v8-to-v9 migration and a closed/reopened SQLite database. */
fun main() {
    val file = Files.createTempFile("ycomic-baozi-refs-", ".db")
    val jdbc = "jdbc:sqlite:${file.toAbsolutePath()}"
    val chapter = BaoziChapterRef("fixture", 3, 15)
    val entry = Url("$BAOZI_BASE/comic/chapter/fixture/3_15.html?opaque=a%2Bb")
    try {
        val (comicId, chapterId) = JdbcSqliteDriver(jdbc).use { driver ->
            AppDatabase.Schema.create(driver)
            check(AppDatabase.Schema.version >= 9L)
            // Reconstruct v8 and seed an existing source before adding the new table.
            driver.execute(null, "DROP TABLE baozi_ref", 0)
            val other = AppDatabase(driver).manga18fxRefsQueries
            other.putManga18fxRef(0L, -2_000_001L, "other-fixture", -1L)
            AppDatabase.Schema.migrate(driver, 8L, 9L)
            check(other.findManga18fxId(0L, "other-fixture", -1L).executeAsOne() == -2_000_001L)

            val refs = BaoziRefIndex(driver)
            val ids = refs.comicIdsFor(listOf("fixture", "distinct", "fixture"))
            val comicId = ids.first()
            val chapterId = refs.chapterIdsFor(listOf(BaoziChapterLink(chapter, "第15话", entry))).single()
            check(ids[0] == ids[2] && ids[0] != ids[1])
            check(isBaoziId(comicId.toLong()) && isBaoziId(chapterId) && comicId.toLong() != chapterId)
            check(refs.comicSlugFor(chapterId.toInt()) == null && refs.chapterFor(comicId.toLong()) == null)
            check(refs.comicSlugFor(42) == null && refs.chapterFor(Long.MIN_VALUE) == null)
            check(runCatching { refs.comicIdsFor(listOf("../not-an-id")) }.isFailure)
            comicId to chapterId
        }
        JdbcSqliteDriver(jdbc).use { reopened ->
            val refs = BaoziRefIndex(reopened)
            check(refs.comicSlugFor(comicId) == "fixture")
            check(refs.chapterFor(chapterId) == chapter to entry)
            check(refs.comicIdsFor(listOf("distinct", "fixture")).last() == comicId)
            val moved = Url("$BAOZI_BASE/user/page_direct?comic_id=fixture&section_slot=3&chapter_slot=15&opaque=new")
            check(refs.chapterIdsFor(listOf(BaoziChapterLink(chapter, "标题改名", moved))).single() == chapterId)
            check(refs.chapterFor(chapterId) == chapter to moved)
        }
        println("Baozi migration and cold SQLite comic/chapter mappings passed")
    } finally {
        Files.deleteIfExists(file)
    }
}
