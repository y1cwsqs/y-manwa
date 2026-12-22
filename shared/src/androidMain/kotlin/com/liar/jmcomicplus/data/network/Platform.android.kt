package com.liar.jmcomicplus.data.network

import com.liar.jmcomicplus.AppMeta
import android.annotation.SuppressLint
import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.proxy.ProxyRuntime
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.ConnectionPool
import java.util.concurrent.TimeUnit

actual fun httpClient(config: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(OkHttp) {
        engine {
            this.config { proxySelector(ProxyRuntime.selector) }
        }
        config()
    }

internal actual fun httpClientProxyOnly(
    retryOnConnectionFailure: Boolean,
    config: HttpClientConfig<*>.() -> Unit,
): HttpClient =
    HttpClient(OkHttp) {
        engine {
            this.config {
                proxySelector(ProxyRuntime.requiredSelector)
                // Do not retain idle CONNECT tunnels to the previously selected node.
                connectionPool(ConnectionPool(0, 1L, TimeUnit.SECONDS))
                this.retryOnConnectionFailure(retryOnConnectionFailure)
                if (!retryOnConnectionFailure) {
                    // OkHttp otherwise follows a 503 with Retry-After: 0 even with recovery disabled.
                    addNetworkInterceptor { chain ->
                        val response = chain.proceed(chain.request())
                        if (response.code == 503) response.newBuilder().removeHeader("Retry-After").build()
                        else response
                    }
                }
            }
        }
        config()
    }

actual fun httpClientDirect(config: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(OkHttp) {
        engine {
            this.config { proxy(java.net.Proxy.NO_PROXY) }
        }
        config()
    }

actual fun currentEpochSeconds(): Long = System.currentTimeMillis() / 1000L

internal actual fun localUtcOffsetSeconds(epochSeconds: Long): Int =
    java.util.TimeZone.getDefault().getOffset(epochSeconds * 1000L) / 1000

actual fun appVersion(): String = AppMeta.APP_VERSION

@SuppressLint("StaticFieldLeak")
object AndroidAppContext {
    lateinit var context: Context
        private set

    var activity: android.app.Activity? = null
        private set

    fun init(context: Context) {
        this.context = context.applicationContext
    }

    fun attachActivity(activity: android.app.Activity) {
        this.activity = activity
    }

    fun detachActivity(activity: android.app.Activity) {
        if (this.activity === activity) {
            this.activity = null
        }
    }
}

actual fun createDatabaseDriver(): SqlDriver =
    AndroidSqliteDriver(
        schema = AppDatabase.Schema,
        context = AndroidAppContext.context,
        name = "jmcomicplus.db",
    )
