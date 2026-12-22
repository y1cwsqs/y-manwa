package com.liar.jmcomicplus.data.network

import app.cash.sqldelight.db.SqlDriver
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

expect fun httpClient(config: HttpClientConfig<*>.() -> Unit): HttpClient

/** Routes only through the active embedded proxy; an unavailable core is not a direct route. */
internal expect fun httpClientProxyOnly(
    retryOnConnectionFailure: Boolean = true,
    config: HttpClientConfig<*>.() -> Unit,
): HttpClient

/** 不走内置代理的客户端（漫蛙这类国内可直连的站点用）。 */
expect fun httpClientDirect(config: HttpClientConfig<*>.() -> Unit): HttpClient

expect fun currentEpochSeconds(): Long

/** UTC offset at the given instant in the device's current time zone (including DST if applicable). */
internal expect fun localUtcOffsetSeconds(epochSeconds: Long): Int

expect fun appVersion(): String

expect fun createDatabaseDriver(): SqlDriver
