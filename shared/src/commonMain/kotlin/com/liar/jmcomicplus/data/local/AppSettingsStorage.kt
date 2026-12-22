package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.withCurrentDownloadDefaults
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AppSettingsStorage(
    driver: SqlDriver,
) {
    private val database = AppDatabase(driver)
    private val queries = database.appDatabaseQueries
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): AppSettings {
        val stored = loadJson<AppSettings>(KEY_SETTINGS) ?: return AppSettings().withCurrentDownloadDefaults()
        val migrated = stored.withCurrentDownloadDefaults()
        if (stored != migrated) runCatching { save(migrated) }
        return migrated
    }

    fun save(value: AppSettings) {
        saveJson(KEY_SETTINGS, value)
    }

    fun loadSearchHistory(): List<String> = loadJson(KEY_SEARCH_HISTORY) ?: emptyList()

    fun saveSearchHistory(items: List<String>) {
        saveJson(KEY_SEARCH_HISTORY, items)
    }

    fun loadCookies(): String = loadJson(KEY_COOKIES) ?: ""

    fun saveCookies(header: String) {
        saveJson(KEY_COOKIES, header)
    }

    private inline fun <reified T> loadJson(key: String): T? {
        val raw = queries.selectValue(key).executeAsOneOrNull() ?: return null
        return runCatching { json.decodeFromString<T>(raw) }.getOrNull()
    }

    private inline fun <reified T> saveJson(key: String, value: T) {
        queries.upsert(key, json.encodeToString(value))
    }

    private companion object {
        const val KEY_SETTINGS = "app_settings"
        const val KEY_SEARCH_HISTORY = "search_history"
        const val KEY_COOKIES = "cookies"
    }
}
