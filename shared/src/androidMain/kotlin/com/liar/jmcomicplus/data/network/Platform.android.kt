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

actual fun httpClient(config: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(OkHttp) {
        engine {
            this.config { proxySelector(ProxyRuntime.selector) }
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
