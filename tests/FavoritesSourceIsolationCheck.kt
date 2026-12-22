package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.FavoritePage
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.repository.fetchJmFavoriteSnapshot
import kotlinx.coroutines.runBlocking

/** Exercise the production repository's SQLite store, using existing storage profiles and no real account. */
fun main() = runBlocking {
    val guestJm = JmComic(42, "Local JM")
    val cloudJm = JmComic(55, "Remote JM")
    val manwa = JmComic(-42, "Local Manwa") // same absolute ID as the JM favorite
    val fx = JmComic(-2_000_042, "Local Manga18FX")
    val wn = JmComic(-100_000_042, "Local Wnacg")
    val nh = JmComic(-200_000_042, "Local nhentai")
    val nc = JmComic(-300_000_042, "Local NiceCat")
    val noy = JmComic(-400_000_042, "Local NoyAcg")
    val bz = JmComic(-500_000_042, "Local Baozi")
    val hip = JmComic(-600_000_042, "Local Hipmh")
    val ball = JmComic(-700_000_042, "Local MangaBall")
    val samples = mapOf(ComicSources.MANWA to manwa, ComicSources.MANGA18FX to fx, ComicSources.WNACG to wn,
        ComicSources.NHENTAI to nh, ComicSources.NICECAT to nc, ComicSources.NOYMANGA to noy, ComicSources.BAOZI to bz,
        ComicSources.HIPMH to hip, ComicSources.MANGABALL to ball)

    JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
        AppDatabase.Schema.create(driver)
        val db = AppDatabase(driver).appDatabaseQueries
        val store = LocalFavoriteStore(driver)
        val account = 100
        val secondAccount = 200
        fun ids(source: String, session: Int? = null) = store.load(session, source).map { it.id }.toSet()

        // Pre-fix installations already have one mixed "guest" profile.
        for ((i, book) in (samples.values + guestJm).withIndex()) {
            db.insertFavorite("guest", book.id.toLong(), book.name, "[]", "", i + 50L)
        }
        check(ids(ComicSources.JM) == setOf(guestJm.id))
        check(ids(ComicSources.JM, account).isEmpty())
        for ((source, book) in samples) {
            check(ids(source) == setOf(book.id))
            check(ids(source, account) == setOf(book.id))
        }
        check(ids("unknown", account).isEmpty() && ids("picaweb").isEmpty())

        // Upgrading while signed in restores username-keyed JM rows without claiming the guest shelf.
        val restoredAccount = 300
        val previousUsername = "legacy-user"
        db.insertFavorite(previousUsername, 71L, "Legacy account title", "[]", "", 123L)
        db.insertFavorite(previousUsername, 72L, "Already removed", "[]", "", 124L)
        db.insertFavorite(previousUsername, hip.id.toLong(), "Older other-source row", "[]", "", 125L)
        store.change(JmComic(72, "Already removed"), false, restoredAccount)
        repeat(2) { store.migrateLegacyAccountFavorites(restoredAccount, previousUsername) }
        val migrated = store.load(restoredAccount, ComicSources.JM).single()
        check(migrated.id == 71 && migrated.addedAt == 123L)
        check(store.pending(restoredAccount) == mapOf(72 to false))
        check(db.selectFavoritesByProfile(previousUsername).executeAsList().single().comicId == hip.id.toLong())
        check(ids(ComicSources.JM) == setOf(guestJm.id) && ids(ComicSources.JM, account).isEmpty())
        check(ids(ComicSources.HIPMH, restoredAccount) == setOf(hip.id))

        // Claiming guest favorites and explicit writes with a JM account never enqueue other sources.
        store.claimGuestFavorites(account, "")
        check(ids(ComicSources.JM).isEmpty())
        check(ids(ComicSources.JM, account) == setOf(guestJm.id))
        check(ids(ComicSources.JM, secondAccount).isEmpty())
        check(store.pending(account) == mapOf(guestJm.id to true))
        store.change(manwa, false, account)
        check(ids(ComicSources.MANWA, account).isEmpty() && store.contains(guestJm.id, account))
        store.change(manwa, true, account)
        check(ids(ComicSources.MANWA, secondAccount) == setOf(manwa.id))
        check(store.pending(account) == mapOf(guestJm.id to true))

        // Bad old queue entries are never submitted; bad remote lists do not wipe local favorites.
        db.upsertJmFavoriteIntent(account.toLong(), manwa.id.toLong(), 1L)
        db.upsertJmFavoriteIntent(account.toLong(), Int.MAX_VALUE.toLong() + 2, 1L)
        check(store.intent(account, manwa.id) == null && store.pending(account) == mapOf(guestJm.id to true))
        check(fetchJmFavoriteSnapshot({ true }) { ApiResult.Success(FavoritePage(listOf(cloudJm, manwa), 2)) } is ApiResult.Error)
        store.replaceCloudFavorites(account, listOf(cloudJm, manwa))
        check(ids(ComicSources.JM, account) == setOf(guestJm.id))

        // The first page appears even when a later page fails; pending edits win even on partial reads.
        val hidden = JmComic(62, "Removed locally")
        store.change(hidden, false, account)
        val partial = fetchJmFavoriteSnapshot({ true }, { store.mergeCloudFavorites(account, it, 100) }) { page ->
            if (page == 1) ApiResult.Success(FavoritePage(listOf(cloudJm, hidden), 3)) else ApiResult.Error("Fixture failure")
        }
        check(partial is ApiResult.Error && ids(ComicSources.JM, account) == setOf(guestJm.id, cloudJm.id))
        check(ids(ComicSources.JM, secondAccount).isEmpty() && store.pending(account)[hidden.id] == false)

        store.confirmIntent(account, guestJm.id, true)
        store.replaceCloudFavorites(account, listOf(guestJm, cloudJm))
        check(store.pending(account) == mapOf(hidden.id to false) && store.intent(account, guestJm.id) == null)
        check(ids(ComicSources.JM, account) == setOf(guestJm.id, cloudJm.id))
        store.replaceCloudFavorites(account, emptyList())
        check(ids(ComicSources.JM, account).isEmpty())
        for ((source, book) in samples) check(ids(source, account) == setOf(book.id))
    }
    println("Favorites source isolation, existing data, JM guest transfer, queue filtering and cloud snapshot checks passed")
}
