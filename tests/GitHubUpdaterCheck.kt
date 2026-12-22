package com.liar.jmcomicplus.data.update

private fun asset(
    tag: String,
    name: String = "android.arm64.apk",
    state: String = "uploaded",
    size: String = "10485760",
    url: String = "https://github.com/y1cwsqs/y-manwa/releases/download/$tag/$name",
): String = """{"name":"$name","state":"$state","size":$size,"browser_download_url":"$url"}"""

private fun release(
    tag: String,
    assets: String = asset(tag),
    draft: Boolean = false,
    prerelease: Boolean = false,
    body: String = "null",
): String = """{"tag_name":"$tag","draft":$draft,"prerelease":$prerelease,"assets":[$assets],"body":$body}"""

private fun catalog(vararg pageBodies: String) = ReleaseCatalog().apply {
    pageBodies.forEach { add(GitHubReleaseParser.parsePage(it)) }
}

fun main() {
    val current = checkNotNull(SemVersion.parse("1.2.3"))
    check(SemVersion.parse("V1.2.3") == current)
    for (tag in listOf("v1.2.3-rc.1", "v1.2.3+build", "v1.2", "1.2.3/../v2.0.0", "01.2.3", "v9999999999.1.0", "1.2.3\n")) {
        check(SemVersion.parse(tag) == null) { "Invalid stable tag accepted: $tag" }
    }

    check(catalog("[]").compareWith(current, false) == UpdateState.NoStableRelease)
    check(catalog("[${release("v3.0.0", draft = true)},${release("v2.0.0", prerelease = true)}]")
        .compareWith(current, false) == UpdateState.NoStableRelease)
    check(catalog("[${release("v1.2.3")}]").compareWith(current, false) == UpdateState.UpToDate)
    check(catalog("[${release("v1.2.2")}]").compareWith(current, false) == UpdateState.UpToDate)

    val invalidAssets = listOf(
        "",
        asset("v2.0.0", name = "android.x86_64.apk"),
        asset("v2.0.0", state = "starter"),
        asset("v2.0.0", size = "0"),
        asset("v2.0.0", size = "-1"),
        asset("v2.0.0", size = "\"10485760\""),
        asset("v2.0.0", size = (UpdateConstants.MAX_APK_BYTES + 1).toString()),
        asset("v2.0.0", url = "https://github.com/other/y-manwa/releases/download/v2.0.0/android.arm64.apk"),
        asset("v1.9.9"),
        asset("v2.0.0", url = "http://github.com/y1cwsqs/y-manwa/releases/download/v2.0.0/android.arm64.apk"),
        "${asset("v2.0.0")},${asset("v2.0.0")}",
    )
    invalidAssets.forEach { assets ->
        check(catalog("[${release("v2.0.0", assets)}]").compareWith(current, false) == UpdateState.NoCompatibleAsset)
    }

    val eligible = catalog(
        "[${release("v99.0.0", prerelease = true)},${release("v1.9.0")},${release("v7.0.0", assets = "")}]",
        "[${release("v1.10.0", body = "\"Release notes\"")},${release("v1.8.0")}]",
    ).compareWith(current, true) as UpdateState.Available
    check(eligible.automatic && eligible.release.tag == "v1.10.0")
    check(eligible.release.notes == "Release notes" && eligible.release.apkSize == 10_485_760L)
    check(eligible.release.releaseUrl == "https://github.com/y1cwsqs/y-manwa/releases/tag/v1.10.0")
    listOf("{\"message\":\"API rate limit exceeded\"}", "[{}]", "<html>", "not-json").forEach {
        check(runCatching { GitHubReleaseParser.parsePage(it) }.isFailure)
    }

    val route = "/y1cwsqs/y-manwa/releases/tag/v1.10.0"
    check(UpdateConstants.latestReleaseTag(route) == "v1.10.0")
    check(UpdateConstants.latestReleaseTag("https://github.com$route") == "v1.10.0")
    listOf("http://github.com$route", "//evil.test$route", "https://github.com.evil.test$route", "$route?bad=1", "$route-beta").forEach {
        check(UpdateConstants.latestReleaseTag(it) == null)
    }

    val cdnPath = "/github-production-release-asset/1234567/11111111-aaaa-2222-bbbb-333333333333"
    val cdnHost = "release-assets.githubusercontent.com"
    val trusted = "https://$cdnHost$cdnPath?sp=r&sig=a%2Fb%3D&response-content-disposition=attachment%3B%20filename%3Dandroid.arm64.apk"
    check(UpdateConstants.isTrustedAssetRedirect(trusted))
    listOf(
        "http://$cdnHost$cdnPath", "https://$cdnHost.evil.test$cdnPath", "https://user@$cdnHost$cdnPath",
        "https://$cdnHost:444$cdnPath", "https://$cdnHost/../$cdnPath", "https://$cdnHost/other$cdnPath",
        "//$cdnHost$cdnPath", "https://$cdnHost\\@evil.test$cdnPath", "$trusted#fragment", "$trusted\n",
    ).forEach { check(!UpdateConstants.isTrustedAssetRedirect(it)) { "Accepted unknown source: $it" } }
    println("GitHub updater offline checks passed (stable releases, assets, versions, pagination, and redirect allowlists)")
}
