package com.liar.jmcomicplus.data.network.nicecat

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.liar.jmcomicplus.data.local.LocalFavoriteStore
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ComicSources
import java.nio.file.Files

/** Check the Android shared module's real generated queries on SQLite, without network or credentials. */
fun main() {
    val file = Files.createTempFile("ycomic-nicecat-shelf-", ".db")
    val jdbc = "jdbc:sqlite:${file.toAbsolutePath()}"
    val oid = "AbcDEF0123456789_123-test"
    try {
        val comicId = JdbcSqliteDriver(jdbc).use { driver ->
            AppDatabase.Schema.create(driver)
            check(AppDatabase.Schema.version >= 7L)
            // Recreate the last installed schema, including a favorite the upgrade must retain.
            driver.execute(null, "DROP TABLE nicecat_comic_id", 0)
            val favorites = LocalFavoriteStore(driver)
            favorites.change(JmComic(-101, "Existing favorite"), true, null)
            AppDatabase.Schema.migrate(driver, 6L, 7L)
            check(favorites.contains(-101, null))

            val index = NiceCatIds(driver)
            val id = index.comicIdFor(oid)
            check(index.comicIdFor(oid) == id)
            check(index.comicIdFor(oid.lowercase()) != id)
            check(index.webIdFor(id) == oid)
            check(index.webIdFor(32) == null && index.webIdFor(-200_000_001) == null)
            check(runCatching { index.comicIdFor("../outside") }.isFailure)
            check(isNiceCatId(id.toLong()) && ComicSources.keyForComicId(id) == ComicSources.NICECAT)
            favorites.change(JmComic(id, "NiceCat fixture"), true, null)
            check(favorites.contains(id, 4242) && favorites.pending(4242).isEmpty())
            id
        }
        JdbcSqliteDriver(jdbc).use { reopened ->
            val index = NiceCatIds(reopened)
            check(index.webIdFor(comicId) == oid && index.comicIdFor(oid) == comicId)
            val store = LocalFavoriteStore(reopened)
            check(store.load(null, ComicSources.NICECAT).map { it.id } == listOf(comicId))
            check(store.load(null, ComicSources.MANWA).map { it.id } == listOf(-101))
            check(store.load(null, ComicSources.JM).isEmpty())
        }
        println("NiceCat ID persistence, schema migration, source routing and local bookshelf checks passed")
    } finally {
        Files.deleteIfExists(file)
    }
}
