package com.liar.jmcomicplus.data.network

import com.liar.jmcomicplus.AppMeta
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970

actual fun httpClient(config: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(Darwin, config)

actual fun httpClientDirect(config: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(Darwin, config)

@OptIn(ExperimentalForeignApi::class)
actual fun currentEpochSeconds(): Long =
    (NSDate().timeIntervalSince1970 * 1000).toLong() / 1000L

actual fun appVersion(): String = AppMeta.APP_VERSION

actual fun createDatabaseDriver(): SqlDriver =
    NativeSqliteDriver(AppDatabase.Schema, "jmcomicplus.db")
