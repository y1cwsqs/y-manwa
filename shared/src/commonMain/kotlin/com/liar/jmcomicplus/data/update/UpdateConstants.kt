package com.liar.jmcomicplus.data.update

object UpdateConstants {

    private const val REPOSITORY = "y1cwsqs/y-manwa"
    const val GITHUB_REPO_URL = "https://github.com/$REPOSITORY"

    const val RELEASES_PAGE_URL = "$GITHUB_REPO_URL/releases"
    const val LATEST_RELEASE_PAGE_URL = "$RELEASES_PAGE_URL/latest"
    const val RELEASES_API_URL = "https://api.github.com/repos/$REPOSITORY/releases"

    const val APK_FILE_NAME = "android.arm64.apk"
    const val MAX_APK_BYTES = 512L * 1024 * 1024

    private const val RELEASE_TAG_PATH = "/$REPOSITORY/releases/tag/"

    fun downloadUrl(tag: String): String = "$RELEASES_PAGE_URL/download/$tag/$APK_FILE_NAME"

    fun releaseHtmlUrl(tag: String): String = "https://github.com$RELEASE_TAG_PATH$tag"

    private val releaseAssetUrl = Regex(
        """https://release-assets\.githubusercontent\.com/github-production-release-asset/[0-9]+/[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}(?:\?[-_A-Za-z0-9%&=.!~$'()*+,;:@/?]*)?""",
    )

    fun isTrustedAssetRedirect(location: String): Boolean =
        location.length <= 16_384 && releaseAssetUrl.matches(location)

    fun latestReleaseTag(location: String): String? {
        val path = location.removePrefix("https://github.com")
        if (!path.startsWith(RELEASE_TAG_PATH)) return null
        return path.removePrefix(RELEASE_TAG_PATH).takeIf { SemVersion.parse(it) != null }
    }

    fun isRedirect(status: Int): Boolean = when (status) {
        301, 302, 303, 307, 308 -> true
        else -> false
    }
}
