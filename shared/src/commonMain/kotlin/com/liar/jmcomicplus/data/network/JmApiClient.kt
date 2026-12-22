package com.liar.jmcomicplus.data.network

import com.liar.jmcomicplus.data.network.crypto.aesEcbDecryptBase64ToString
import com.liar.jmcomicplus.data.network.crypto.md5Hex
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.call.body
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

object JmApiConstants {
    const val ApiVersion = "1.8.2"
    const val AppTokenSecret = "185Hcomic3PAPP7R"

    const val ChapterTokenSecret = "18comicAPPContent"

    const val DataSecret = "185Hcomic3PAPP7R"

    const val MobileUserAgent =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/110.0.0.0 Mobile Safari/537.36"

    val DefaultApiHosts: List<String> = listOf(
        "https://www.cdngwc.net",
        "https://www.cdngwc.club",
        "https://www.cdnbtd.cc",
        "https://www.cdnutc.cc",
        "https://www.cdnhth.net",
        "https://www.cdnbea.net",
        "https://www.cdngwc.cc",
        "https://www.cdnhth.club",
    )

    val DefaultImageHosts: List<String> = listOf(
        "https://cdn-msp2.jmdanjonproxy.vip",
        "https://cdn-msp12.jmdanjonproxy.xyz",
        "https://cdn-msp.jmdanjonproxy.vip",
        "https://cdn-msp.jmdanjonproxy.xyz",
        "https://cdn-msp2.jmapiproxy1.cc",
        "https://cdn-msp3.jmdanjonproxy.vip",
        "https://cdn-msp3.jmapiproxy1.cc",
        "https://cdn-msp3.jmapinodeudzn.net",
        "https://cdn-msp.jmapiproxy3.net",
        "https://cdn-msp2.jmapinodeudzn.net",
        "https://cdn-msp2.jmapiproxy2.cc",
        "https://cdn-msp.jmapinodeudzn.net",
        "https://cdn-msp.jmapiproxy1.cc",
        "https://cdn-msp.jmapiproxy2.cc",
    )
}

data class ApiEnvelope(
    val code: Int,
    val data: JsonElement?,
    val errorMsg: String?,
) {
    val isSuccess: Boolean get() = code == 200
}

class JmApiClient(
    private val baseUrlProvider: () -> String,
    private val onCookiesChanged: (String) -> Unit = {},
) {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = true
        coerceInputValues = true
    }

    private var client: HttpClient = createClient()

    private val cookieMutex = Mutex()
    private val cookies = LinkedHashMap<String, String>()
    private var cookieGeneration = 0L
    private data class CookieSnapshot(val header: String?, val generation: Long)

    private fun createClient(): HttpClient = httpClient {
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 30_000
        }
    }

    suspend fun clearCookies() {
        cookieMutex.withLock {
            cookieGeneration++
            cookies.clear()
            onCookiesChanged("")
        }
    }

    fun restoreCookies(header: String) {
        parseCookiePairs(header).forEach { (name, value) -> cookies[name] = value }
    }

    suspend fun hasCookies(): Boolean = cookieMutex.withLock { cookies.isNotEmpty() }

    /** Reject cookie updates from requests started before the login completed. */
    suspend fun sealCookies() { cookieMutex.withLock { cookieGeneration++ } }

    private suspend fun snapshotCookies(): CookieSnapshot = cookieMutex.withLock {
        CookieSnapshot(buildCookieHeader().ifEmpty { null }, cookieGeneration)
    }

    private suspend fun captureCookies(response: HttpResponse, generation: Long) {
        val setCookies = response.headers.getAll(HttpHeaders.SetCookie).orEmpty()
        if (setCookies.isNotEmpty()) {
            cookieMutex.withLock {
                if (generation != cookieGeneration) return@withLock
                var changed = false
                for (raw in setCookies) {
                    val pair = raw.substringBefore(';').trim()
                    val separator = pair.indexOf('=')
                    if (separator <= 0) continue
                    val name = pair.substring(0, separator).trim()
                    val value = pair.substring(separator + 1).trim()
                    if (value.isEmpty()) {
                        changed = cookies.remove(name) != null || changed
                    } else if (cookies[name] != value) {
                        cookies[name] = value
                        changed = true
                    }
                }
                if (changed) onCookiesChanged(buildCookieHeader())
            }
        }
    }

    private fun buildCookieHeader(): String = buildString {
        for ((name, value) in cookies) {
            if (isNotEmpty()) append("; ")
            append(name).append('=').append(value)
        }
    }

    private fun parseCookiePairs(header: String): List<Pair<String, String>> =
        header.split(';').mapNotNull { segment ->
            val pair = segment.trim()
            val separator = pair.indexOf('=')
            if (separator <= 0) null
            else pair.substring(0, separator).trim() to pair.substring(separator + 1).trim()
        }

    suspend fun request(
        path: String,
        method: HttpMethod = HttpMethod.Get,
        query: Map<String, String> = emptyMap(),
        form: Map<String, String> = emptyMap(),
    ): ApiEnvelope {
        val ts = currentEpochSeconds()
        val token = md5Hex("$ts${JmApiConstants.AppTokenSecret}")
        val url = buildUrl(path)
        val cookie = snapshotCookies()

        val response = if (form.isEmpty()) {
            client.request(url) {
                this.method = method
                query.forEach { (key, value) -> parameter(key, value) }
                appendAuthHeaders(ts, token, cookie.header)
            }
        } else {
            client.submitFormWithBinaryData(
                url = url,
                formData = formData {
                    form.forEach { (key, value) -> append(key, value) }
                },
            ) {
                this.method = method
                query.forEach { (key, value) -> parameter(key, value) }
                appendAuthHeaders(ts, token, cookie.header)
            }
        }

        captureCookies(response, cookie.generation)
        val body = response.bodyAsText()
        return parseEnvelope(body, ts, url)
    }

    suspend fun rawRequest(
        path: String,
        query: Map<String, String> = emptyMap(),
        tokenSecret: String = JmApiConstants.AppTokenSecret,
        baseUrl: String? = null,
    ): String {
        val ts = currentEpochSeconds()
        val token = md5Hex("$ts$tokenSecret")
        val url = buildUrl(path, baseUrl)
        val cookie = snapshotCookies()
        val response = client.request(url) {
            method = HttpMethod.Get
            query.forEach { (key, value) -> parameter(key, value) }
            appendAuthHeaders(ts, token, cookie.header)
        }
        captureCookies(response, cookie.generation)
        return response.bodyAsText()
    }

    suspend fun downloadBytes(url: String): ByteArray {
        val origin = Regex("^https?://[^/]+").find(url)?.value
        return client.get(url) {
            header(HttpHeaders.UserAgent, JmApiConstants.MobileUserAgent)
            header(HttpHeaders.Referrer, "${origin ?: JmApiConstants.DefaultApiHosts.first()}/")
            header(HttpHeaders.Accept, "image/avif,image/webp,image/apng,image/*;q=0.8")
            header("X-Requested-With", "com.JMComic3.app")
        }.body<ByteArray>()
    }

    private fun buildUrl(path: String, overrideBase: String? = null): String {
        val base = (overrideBase ?: baseUrlProvider()).trimEnd('/')
        val normalizedPath = if (path.startsWith('/')) path else "/$path"
        return base + normalizedPath
    }

    private fun io.ktor.client.request.HttpRequestBuilder.appendAuthHeaders(
        ts: Long,
        token: String,
        cookieHeader: String?,
    ) {
        header("tokenparam", "$ts,${JmApiConstants.ApiVersion}")
        header("token", token)
        header(HttpHeaders.UserAgent, JmApiConstants.MobileUserAgent)
        header(HttpHeaders.Accept, "application/json, text/plain, */*")
        header(HttpHeaders.AcceptLanguage, "zh-CN,zh;q=0.9,en;q=0.8")
        if (cookieHeader != null) {
            header(HttpHeaders.Cookie, cookieHeader)
        }
    }

    private suspend fun parseEnvelope(body: String, ts: Long, url: String = ""): ApiEnvelope {
        val element = runCatching { json.parseToJsonElement(body.trimStart()) }.getOrNull()
            ?: return ApiEnvelope(
                code = -1,
                data = null,
                errorMsg = "服务器响应不是有效的 JSON（$url · ${body.take(60)}）",
            )
        val obj = element as? JsonObject
            ?: return ApiEnvelope(code = -1, data = null, errorMsg = "服务器响应格式错误")

        val codeElement = obj["code"] ?: obj["status"]
        val codeText = (codeElement as? JsonPrimitive)?.contentOrNull?.trim()
        val numericCode = codeText?.toIntOrNull()
        val statusSuccess = codeText?.lowercase()?.let {
            it == "ok" || it == "success" || it == "true"
        } == true
        val code = numericCode ?: if (statusSuccess) 200 else -1

        if (code != 200) {
            val message = obj.safeString("errorMsg")
                ?: obj.safeString("error")
                ?: obj.safeString("msg")
                ?: "接口返回错误：$code"
            return ApiEnvelope(code = code, data = null, errorMsg = message)
        }

        val dataElement = obj["data"] ?: return ApiEnvelope(code = code, data = null, errorMsg = null)
        val decoded = decodeData(dataElement, ts)
            ?: return ApiEnvelope(code = code, data = null, errorMsg = "响应数据解析失败")
        return ApiEnvelope(code = code, data = decoded, errorMsg = null)
    }

    private suspend fun decodeData(dataElement: JsonElement, ts: Long): JsonElement? {
        if (dataElement is JsonObject || dataElement is JsonArray) {
            return dataElement
        }
        val encrypted = (dataElement as? JsonPrimitive)?.contentOrNull ?: return null
        val key = md5Hex("$ts${JmApiConstants.DataSecret}")
        val plain = try {
            aesEcbDecryptBase64ToString(encrypted, key)
        } catch (e: Exception) {
            return null
        }
        return runCatching { json.parseToJsonElement(plain) }.getOrNull()
    }

    private fun JsonObject.safeString(key: String): String? {
        return (this[key] as? JsonPrimitive)?.contentOrNull
    }
}
