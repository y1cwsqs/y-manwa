package com.liar.jmcomicplus.data.update

data class ReleaseInfo(
    val tag: String,
    val notes: String,
    val apkSize: Long,
) {
    val releaseUrl: String get() = UpdateConstants.releaseHtmlUrl(tag)
    val apkUrl: String get() = UpdateConstants.downloadUrl(tag)
}
