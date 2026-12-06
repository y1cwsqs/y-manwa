package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.HomeCategory
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class HomeCacheStore(
    private val driver: SqlDriver,
) {
    private val queries = AppDatabase(driver).appDatabaseQueries
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): List<HomeCategory>? = try {
        val rows = queries.selectHomeCacheAll().executeAsList()
        if (rows.isEmpty()) return null
        rows.map { row ->
            HomeCategory(
                id = row.sectionId,
                title = row.title,
                comics = json.decodeFromString<List<JmComic>>(row.payload),
            )
        }
    } catch (e: Exception) {
        null
    }

    fun save(categories: List<HomeCategory>) = try {
        queries.clearHomeCache()
        val now = currentEpochSeconds()
        categories.forEach { category ->
            queries.replaceHomeCache(
                category.id,
                category.title,
                json.encodeToString(category.comics),
                now,
            )
        }
    } catch (e: Exception) {
        Unit
    }
}
