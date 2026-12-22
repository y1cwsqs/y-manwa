package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class LocalFavoriteStore(
    private val driver: SqlDriver,
) {
    private val queries = AppDatabase(driver).appDatabaseQueries
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Keep existing on-disk profiles; scope the result by the work's source, not by the viewer's login. */
    fun load(accountId: Int?, sourceId: String): List<JmComic> {
        val key = if (sourceId == ComicSources.JM && accountId != null) accountProfile(accountId) else DEVICE_PROFILE
        return loadProfile(key).filter { it.id != 0 && ComicSources.keyForComicId(it.id) == sourceId }
    }

    private fun loadProfile(profileKey: String): List<JmComic> =
        queries.selectFavoritesByProfile(profileKey)
            .executeAsList()
            .mapNotNull { row ->
                if (row.comicId == 0L || row.comicId !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) return@mapNotNull null
                JmComic(
                    id = row.comicId.toInt(),
                    name = row.name,
                    authorList = runCatching {
                        json.decodeFromString<List<String>>(row.authorList)
                    }.getOrDefault(emptyList()),
                    coverUrl = row.coverUrl,
                    isFavorite = true,
                    addedAt = row.createdAt,
                )
            }

    private fun save(comic: JmComic, profileKey: String, defaultAddedAt: Long = currentEpochSeconds()) {
        queries.insertFavorite(
            profileKey,
            comic.id.toLong(),
            comic.name,
            json.encodeToString(comic.authorList),
            comic.coverUrl,
            queries.selectFavoriteAddedAt(profileKey, comic.id.toLong()).executeAsOneOrNull() ?: defaultAddedAt,
        )
    }

    fun contains(comicId: Int, accountId: Int?): Boolean =
        queries.selectFavoriteAddedAt(profile(comicId, accountId), comicId.toLong()).executeAsOneOrNull() != null

    fun change(comic: JmComic, favorite: Boolean, accountId: Int?) {
        require(comic.id != 0)
        queries.transaction {
            val profileKey = profile(comic.id, accountId)
            if (favorite) save(comic, profileKey) else queries.deleteFavoriteByComic(profileKey, comic.id.toLong())
            if (comic.id > 0 && accountId != null) {
                queries.upsertJmFavoriteIntent(accountId.toLong(), comic.id.toLong(), favorite.dbValue())
            }
        }
    }

    /** Restore a signed-in account's old username-keyed rows without claiming device guest rows. */
    fun migrateLegacyAccountFavorites(accountId: Int, legacyUsername: String) {
        if (legacyUsername.isBlank() || legacyUsername == DEVICE_PROFILE || legacyUsername.startsWith(ACCOUNT_PREFIX)) return
        queries.transaction {
            val target = accountProfile(accountId)
            for (comic in loadProfile(legacyUsername).filter { it.id > 0 }) {
                if (intent(accountId, comic.id) != false && !contains(comic.id, accountId)) save(comic, target, comic.addedAt)
                queries.deleteFavoriteByComic(legacyUsername, comic.id.toLong())
            }
        }
    }

    /** Claim only guest JM favorites on explicit login; other sources stay on this device. */
    fun claimGuestFavorites(accountId: Int, legacyUsername: String) {
        queries.transaction {
            migrateLegacyAccountFavorites(accountId, legacyUsername)
            val target = accountProfile(accountId)
            for (comic in load(null, ComicSources.JM)) {
                save(comic, target, comic.addedAt)
                queries.upsertJmFavoriteIntent(accountId.toLong(), comic.id.toLong(), 1L)
                queries.deleteFavoriteByComic(DEVICE_PROFILE, comic.id.toLong())
            }
        }
    }

    fun intent(accountId: Int, comicId: Int): Boolean? = if (comicId > 0) {
        queries.selectJmFavoriteIntent(accountId.toLong(), comicId.toLong()).executeAsOneOrNull()?.let { it == 1L }
    } else null

    fun pending(accountId: Int): Map<Int, Boolean> =
        queries.selectJmFavoriteIntents(accountId.toLong()).executeAsList()
            .filter { it.confirmed == 0L && it.comicId in 1..Int.MAX_VALUE.toLong() }
            .associate { it.comicId.toInt() to (it.favorite == 1L) }

    fun confirmIntent(accountId: Int, comicId: Int, expected: Boolean) {
        if (comicId <= 0) return
        queries.confirmJmFavoriteIntentIfMatches(accountId.toLong(), comicId.toLong(), expected.dbValue())
    }

    fun cacheDetailFavorite(accountId: Int, comic: JmComic) {
        queries.transaction {
            if (comic.id > 0 && comic.isFavorite && intent(accountId, comic.id) == null) save(comic, accountProfile(accountId))
        }
    }

    /** Import only positive JM rows. A partial network response cannot delete anything or undo local edits. */
    fun mergeCloudFavorites(accountId: Int, comics: List<JmComic>, addedAt: Long) {
        if (comics.isEmpty() || comics.any { it.id <= 0 }) return
        queries.transaction {
            val profile = accountProfile(accountId)
            for ((offset, comic) in comics.withIndex()) {
                if (intent(accountId, comic.id) == null) save(comic, profile, addedAt - offset)
            }
        }
    }

    /** Apply a complete remote snapshot without rolling back a newer local action. */
    fun replaceCloudFavorites(accountId: Int, comics: List<JmComic>) {
        if (comics.any { it.id <= 0 }) return // Never let an invalid mixed snapshot replace valid JM favorites.
        queries.transaction {
            val profile = accountProfile(accountId)
            val protected = queries.selectJmFavoriteIntents(accountId.toLong()).executeAsList()
                .filter { it.comicId in 1..Int.MAX_VALUE.toLong() }
            val protectedIds = protected.mapTo(hashSetOf()) { it.comicId.toInt() }
            val returned = comics.mapTo(hashSetOf()) { it.id }
            val cached = load(accountId, ComicSources.JM).associateBy { it.id }
            for (id in cached.keys) {
                if (id !in returned && id !in protectedIds) queries.deleteFavoriteByComic(profile, id.toLong())
            }
            val now = currentEpochSeconds()
            for ((index, comic) in comics.withIndex()) {
                if (comic.id > 0 && comic.id !in protectedIds) {
                    val existing = cached[comic.id]
                    if (existing == null || existing.name != comic.name || existing.authorList != comic.authorList || existing.coverUrl != comic.coverUrl) {
                        save(comic, profile, now - index)
                    }
                }
            }
            // The details endpoint and paginated list can update at different times.
            // Keep the verified local decision until the list independently agrees.
            for (intent in protected) {
                if (intent.confirmed == 1L && (intent.comicId.toInt() in returned) == (intent.favorite == 1L)) {
                    queries.deleteConfirmedJmFavoriteIntent(accountId.toLong(), intent.comicId, intent.favorite)
                }
            }
        }
    }

    private fun profile(comicId: Int, accountId: Int?): String =
        if (comicId > 0 && accountId != null) accountProfile(accountId) else DEVICE_PROFILE

    private fun accountProfile(accountId: Int): String = "$ACCOUNT_PREFIX$accountId"
    private fun Boolean.dbValue(): Long = if (this) 1L else 0L

    private companion object {
        const val DEVICE_PROFILE = "guest" // Reuse existing guest/non-JM rows without migration.
        const val ACCOUNT_PREFIX = "jm-account-v2:"
    }
}
