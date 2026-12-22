package com.liar.jmcomicplus.data.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

internal data class ReleasePage(
    val itemCount: Int,
    val hasStableRelease: Boolean,
    val best: ReleaseInfo?,
)

internal class ReleaseCatalog {
    private var hasStableRelease = false
    private var best: ReleaseInfo? = null

    fun add(page: ReleasePage) {
        hasStableRelease = hasStableRelease || page.hasStableRelease
        best = GitHubReleaseParser.newer(best, page.best)
    }

    fun compareWith(current: SemVersion, automatic: Boolean): UpdateState {
        val latest = best
        return when {
            latest != null && checkNotNull(SemVersion.parse(latest.tag)) > current -> UpdateState.Available(latest, automatic)
            latest != null -> UpdateState.UpToDate
            hasStableRelease -> UpdateState.NoCompatibleAsset
            else -> UpdateState.NoStableRelease
        }
    }
}

internal object GitHubReleaseParser {
    fun parsePage(body: String): ReleasePage {
        val entries = Json.parseToJsonElement(body) as? JsonArray ?: error("Expected a Releases array")
        var hasStableRelease = false
        var best: ReleaseInfo? = null
        for (entry in entries) {
            val release = entry as? JsonObject ?: error("Invalid Release entry")
            val draft = release.boolean("draft") ?: error("Missing draft flag")
            val prerelease = release.boolean("prerelease") ?: error("Missing prerelease flag")
            if (draft || prerelease) continue
            hasStableRelease = true

            val tag = release.string("tag_name") ?: error("Missing Release tag")
            if (SemVersion.parse(tag) == null) continue
            val assets = release["assets"] as? JsonArray ?: error("Missing Release assets")
            val apk = assets.filterIsInstance<JsonObject>().singleOrNull {
                it.string("name") == UpdateConstants.APK_FILE_NAME
            } ?: continue
            val size = (apk["size"] as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull ?: continue
            if (apk.string("state") != "uploaded" || size !in 1L..UpdateConstants.MAX_APK_BYTES ||
                apk.string("browser_download_url") != UpdateConstants.downloadUrl(tag)
            ) continue

            best = newer(best, ReleaseInfo(tag, release.string("body").orEmpty().take(24_000).trim(), size))
        }
        return ReleasePage(entries.size, hasStableRelease, best)
    }

    fun newer(first: ReleaseInfo?, second: ReleaseInfo?): ReleaseInfo? {
        if (first == null) return second
        if (second == null) return first
        val firstVersion = checkNotNull(SemVersion.parse(first.tag))
        val secondVersion = checkNotNull(SemVersion.parse(second.tag))
        return if (secondVersion > firstVersion) second else first
    }

    private fun JsonObject.boolean(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
}
