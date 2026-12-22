package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.BookshelfSortMode
import com.liar.jmcomicplus.data.model.JmComic

fun main() {
    JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
        AppDatabase.Schema.create(driver)
        val queries = AppDatabase(driver).appDatabaseQueries
        val store = BookshelfStore(driver)
        val oldGroup = checkNotNull(store.createGroup("Original", BookshelfSortMode.RECENTLY_READ))
        val newGroup = checkNotNull(store.createGroup("Added", BookshelfSortMode.RECENTLY_READ))
        val comic = JmComic(-700_000_042, "Fixture")
        queries.upsertEntry(comic.id.toLong(), comic.name, "[]", "", 200L, 300L, 100L)
        queries.insertMember(oldGroup, comic.id.toLong(), 100L)

        // An item selected from the favorite list has no update/read timestamps of its own.
        store.addComicsToGroups(listOf(comic), setOf(newGroup))
        check(store.groupIdsOfComic(comic.id) == setOf(oldGroup, newGroup))
        for (group in listOf(oldGroup, newGroup)) {
            val entry = store.entriesInGroup(group, BookshelfSortMode.RECENTLY_READ).single()
            check(entry.id == comic.id && entry.addedAt == 100L && entry.updateAt == 200L && entry.lastReadAt == 300L)
        }

        val history = LocalWatchHistoryStore(driver)
        val detailed = JmComic(503, "Online title", authorList = listOf("Fixture author"), coverUrl = "fixture/cover.jpg")
        val offline = JmComic(detailed.id, "JM${detailed.id}")
        history.record("fixture-profile-a", detailed)
        history.record("fixture-profile-b", offline)
        history.record("fixture-profile-a", offline)
        check(history.load("fixture-profile-a").single() == detailed)
        check(history.load("fixture-profile-b").single() == offline)

        val updated = detailed.copy(name = "New online title", coverUrl = "fixture/new-cover.jpg")
        history.record("fixture-profile-a", updated)
        check(history.load("fixture-profile-a").single() == updated)
    }
    println("BookshelfMetadataCheck passed")
}
