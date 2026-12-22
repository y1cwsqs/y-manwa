package com.liar.jmcomicplus.ui.sourcepicker

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.liar.jmcomicplus.data.local.AppSettingsStorage
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.ui.navigation.BAOZI_MANGA_SOURCE
import com.liar.jmcomicplus.ui.navigation.contentSourceEntries

fun main() {
    val registered = contentSourceEntries.map { it.id }
    check(registered.distinct() == registered)
    check(restoreSourceOrder(registered, emptyList()) == registered)
    val moved = moveSource(registered, BAOZI_MANGA_SOURCE, registered.first())
    check(moved.first() == BAOZI_MANGA_SOURCE)
    check(moved.drop(1) == registered.filterNot { it == BAOZI_MANGA_SOURCE })
    check(moveSource(moved, BAOZI_MANGA_SOURCE, moved.last()).last() == BAOZI_MANGA_SOURCE)
    check(moveSource(moved, BAOZI_MANGA_SOURCE, BAOZI_MANGA_SOURCE) == moved)
    check(moveSource(moved, "obsolete", moved.first()) == moved)
    check(moveSource(moved, BAOZI_MANGA_SOURCE, "obsolete") == moved)
    val defaults = listOf("a", "b", "c", "new")
    check(restoreSourceOrder(defaults, listOf("c", "obsolete", "c", "a")) == listOf("c", "a", "b", "new"))
    check(moveSource(listOf("a", "b", "c", "d"), "a", "d") == listOf("b", "c", "d", "a"))

    JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
        AppDatabase.Schema.create(driver)
        val queries = AppDatabase(driver).appDatabaseQueries
        queries.upsert("app_settings", """{"activeSource":"jm18"}""")
        val old = AppSettingsStorage(driver).load()
        check(old.sourceOrder.isEmpty() && old.activeSource == "jm18")
        AppSettingsStorage(driver).save(old.copy(sourceOrder = moved))
        val reopened = AppSettingsStorage(driver).load()
        check(reopened.sourceOrder == moved && reopened.activeSource == "jm18")
    }
    println("Source slot moves, old settings, new/obsolete IDs and SQLite persistence checks passed")
}
