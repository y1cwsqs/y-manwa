package com.liar.jmcomicplus.data.update

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 一次可用的更新：版本号、更新说明、APK 下载地址。 */
data class UpdateInfo(
    val version: String,
    val changelog: String,
    val downloadUrl: String,
)

/**
 * 基于 GitHub Releases 的更新检查。
 * 发布流程：打 tag（如 v1.0.1）→ GitHub Actions 自动构建 APK 并发布 Release，
 * 本类读取 latest release 的 tag_name / body / apk 附件与本地版本比较。
 */
object UpdateChecker {

    private const val OWNER = "y1cwsqs"
    private const val REPO = "y-manwa"
    private const val API = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

    private val client by lazy { HttpClient() }

    /** 有比 currentVersion 更高的版本时返回信息，否则（含网络失败）返回 null。 */
    suspend fun check(currentVersion: String): UpdateInfo? = try {
        val body = client.get(API) {
            header("User-Agent", "Y-Manwa-UpdateChecker")
            header("Accept", "application/vnd.github+json")
        }.bodyAsText()

        val root = Json.parseToJsonElement(body).jsonObject
        val tag = root["tag_name"]?.jsonPrimitive?.content.orEmpty()
        val version = tag.trimStart('v', 'V')

        if (version.isBlank() || compareVersion(version, currentVersion) <= 0) {
            null
        } else {
            val changelog = root["body"]?.jsonPrimitive?.content.orEmpty().trim()
            val apkUrl = root["assets"]?.jsonArray?.firstOrNull { asset ->
                asset.jsonObject["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true
            }?.jsonObject?.get("browser_download_url")?.jsonPrimitive?.content

            apkUrl?.let { UpdateInfo(version = version, changelog = changelog, downloadUrl = it) }
        }
    } catch (e: Exception) {
        null
    }

    /** 语义化版本比较：a > b 返回正数。 */
    private fun compareVersion(a: String, b: String): Int {
        val pa = a.split('.', '-', '+').mapNotNull { it.toIntOrNull() }
        val pb = b.split('.', '-', '+').mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x - y
        }
        return 0
    }
}
