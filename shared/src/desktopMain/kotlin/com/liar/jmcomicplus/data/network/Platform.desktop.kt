package com.liar.jmcomicplus.data.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

internal actual fun httpClientProxyOnly(
    retryOnConnectionFailure: Boolean,
    config: HttpClientConfig<*>.() -> Unit,
): HttpClient = error("当前平台不支持内置代理")

internal actual fun localUtcOffsetSeconds(epochSeconds: Long): Int =
    java.util.TimeZone.getDefault().getOffset(epochSeconds * 1000L) / 1000
