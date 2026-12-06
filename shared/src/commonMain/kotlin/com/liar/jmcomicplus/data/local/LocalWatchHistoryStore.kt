package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class LocalWatchHistoryStore(
    driver: SqlDriver,
) {
    private val queries = AppDatabase(driver).appDatabaseQueries
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun record(profile: String, comic: JmComic) = try {
        queries.upsertWatchHistory(
            profile,
            comic.id.toLong(),
            comic.name,
            json.encodeToString(comic.authorList),
            comic.coverUrl,
            currentEpochSeconds(),
        )
    } catch (e: Exception) {
        Unit
    }

    fun load(profile: String, limit: Int = DEFAULT_LIMIT): List<JmComic> = try {
        queries.selectWatchHistoryByProfile(profile, limit.toLong()).executeAsList().map { row ->
            JmComic(
                id = row.comicId.toInt(),
                name = row.name,
                authorList = runCatching {
                    json.decodeFromString<List<String>>(row.authorList)
                }.getOrDefault(emptyList()),
                coverUrl = row.coverUrl,
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun remove(profile: String, comicIds: Set<Int>) = try {
        comicIds.forEach { id ->
            queries.deleteWatchHistoryByComic(profile, id.toLong())
        }
    } catch (e: Exception) {
        Unit
    }

    fun clear(profile: String) = try {
        queries.clearWatchHistoryByProfile(profile)
    } catch (e: Exception) {
        Unit
    }

    private companion object {
        const val DEFAULT_LIMIT = 100
    }
}
