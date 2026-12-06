package com.liar.jmcomicplus.data.network

import app.cash.sqldelight.db.SqlDriver
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

expect fun httpClient(config: HttpClientConfig<*>.() -> Unit): HttpClient

/** 不走内置代理的客户端（漫蛙这类国内可直连的站点用）。 */
expect fun httpClientDirect(config: HttpClientConfig<*>.() -> Unit): HttpClient

expect fun currentEpochSeconds(): Long

expect fun appVersion(): String

expect fun createDatabaseDriver(): SqlDriver
