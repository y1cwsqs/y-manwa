package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ComicSources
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
        queries.transaction {
            val id = comic.id.toLong()
            val missingAuthors = comic.authorList.isEmpty()
            val missingCover = comic.coverUrl.isBlank()
            val fallbackTitle = comic.name.isBlank() ||
                (missingAuthors && missingCover && comic.name == ComicSources.displayReference(comic.id))
            // A downloaded archive may supply only the comic ID and a fallback title.
            val existing = if (fallbackTitle || missingAuthors || missingCover) {
                queries.selectWatchHistoryMetadataByComic(profile, id).executeAsOneOrNull()
            } else null
            queries.upsertWatchHistory(
                profile,
                id,
                if (fallbackTitle) existing?.name?.takeIf { it.isNotBlank() } ?: comic.name else comic.name,
                if (missingAuthors) existing?.authorList ?: "[]" else json.encodeToString(comic.authorList),
                if (missingCover) existing?.coverUrl.orEmpty() else comic.coverUrl,
                currentEpochSeconds(),
            )
        }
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
