package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class LocalFavoriteStore(
    private val driver: SqlDriver,
) {
    private val queries = AppDatabase(driver).appDatabaseQueries
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(profileKey: String): List<JmComic> = try {
        queries.selectFavoritesByProfile(profileKey)
            .executeAsList()
            .mapNotNull { row ->
                JmComic(
                    id = row.comicId.toInt(),
                    name = row.name,
                    authorList = runCatching {
                        json.decodeFromString<List<String>>(row.authorList)
                    }.getOrDefault(emptyList()),
                    coverUrl = row.coverUrl,
                    isFavorite = true,
                    createdAt = row.createdAt,
                )
            }
            .filter { it.id > 0 }
    } catch (e: Exception) {

        emptyList()
    }

    fun save(comic: JmComic, profileKey: String) {

        queries.insertFavorite(
            profileKey,
            comic.id.toLong(),
            comic.name,
            json.encodeToString(comic.authorList),
            comic.coverUrl,
            currentEpochSeconds(),
        )
    }

    fun remove(comicId: Int, profileKey: String) {
        queries.deleteFavoriteByComic(profileKey, comicId.toLong())
    }

    fun contains(comicId: Int, profileKey: String): Boolean =
        load(profileKey).any { it.id == comicId }
}
