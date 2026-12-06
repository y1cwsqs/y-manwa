package com.liar.jmcomicplus.data.update

object UpdateConstants {

    const val GITHUB_REPO_URL = "https://github.com/1wc10086/JMComicPlus"

    const val RELEASES_ATOM_URL = "$GITHUB_REPO_URL/releases.atom"

    const val RELEASES_PAGE_URL = "$GITHUB_REPO_URL/releases"

    private const val RELEASE_DOWNLOAD_BASE_URL = "$GITHUB_REPO_URL/releases/download"

    const val APK_FILE_NAME = "android.arm64.apk"

    fun downloadUrl(tag: String): String = "$RELEASE_DOWNLOAD_BASE_URL/$tag/$APK_FILE_NAME"

    fun releaseHtmlUrl(tag: String): String = "$GITHUB_REPO_URL/releases/tag/$tag"
}
