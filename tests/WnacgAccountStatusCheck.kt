package com.liar.jmcomicplus.data.network.wnacg

import java.io.File
import kotlinx.coroutines.runBlocking

/** Verifies normal login-state recognition without any credentials or actual signing in. */
fun main(args: Array<String>) = runBlocking {
    val origin = "https://www.wnadult.shop"
    val guest = """<div class="header"><a class="icon head" href="/users-login.html"></a></div>"""
    val denied = """<div class="title title_c">您沒有權限，需要登錄！  </div>"""
    val unknown = """<title>網站安全驗證</title>"""
    val category = """<a href="/albums-index-cate-77.html">韓漫</a>"""
    val signedIn = """<div id="settings_person"><a href="$origin/users-logout.html">退出登入</a></div>"""
    val profile = """
        <main><div class="BarTit" id="comicName"><span>我的空間</span></div>
        <ul><li>個人資料</li><li>我的書架</li><li>閱讀歷史</li></ul>
        <a href="javascript:;" class="button"><b>退出</b>登入</a></main>
    """.trimIndent()

    check(parseWnacgAccountMarkers(guest, origin) == WnacgAccountMarkers.SIGNED_OUT)
    check(parseWnacgAccountMarkers(signedIn, origin) == WnacgAccountMarkers.SIGNED_IN)
    check(parseWnacgAccountMarkers(profile, origin) == WnacgAccountMarkers.UNRECOGNIZED)
    check(parseWnacgMemberCenter(profile, origin) == WnacgAccountMarkers.SIGNED_IN)
    check(parseWnacgMemberCenter(profile.replace("退出</b>登入", "退出</b>登录"), origin) == WnacgAccountMarkers.SIGNED_IN)
    check(parseWnacgMemberCenter(profile.replace(
        """<a href="javascript:;" class="button"><b>退出</b>登入</a>""",
        """<input type="button" value="退出登入">""",
    ), origin) == WnacgAccountMarkers.SIGNED_IN)
    check(parseWnacgMemberCenter(guest + denied, origin) == WnacgAccountMarkers.SIGNED_OUT)
    for (html in listOf(
        unknown, category, "<!--$profile-->", "<script>$profile</script>", "<template>$profile</template>",
        profile.replace("<a ", "<a hidden "), profile.replace("個人資料", "一般資訊"),
        profile.replace("javascript:;", "https://not-the-site.test/users-logout.html"),
        "<base href='https://not-the-site.test/'>$profile", profile + guest + denied,
    )) check(parseWnacgMemberCenter(html, origin) == WnacgAccountMarkers.UNRECOGNIZED)

    val paths = mutableListOf<String>()
    suspend fun probe(albums: String?, center: String?): WnacgAccountProbe {
        paths.clear()
        return probeWnacgAccount(origin) { path ->
            paths.add(path)
            when (path) {
                "/albums.html" -> albums
                "/users-index.html" -> center
                else -> error("Unexpected route: $path")
            }
        }
    }
    check(probe(signedIn + category, null) == WnacgAccountProbe(WnacgAccountMarkers.SIGNED_IN, signedIn + category))
    check(paths == listOf("/albums.html"))
    check(probe(category, profile) == WnacgAccountProbe(WnacgAccountMarkers.SIGNED_IN, category))
    check(paths == listOf("/albums.html", "/users-index.html"))
    check(probe(guest, profile).markers == WnacgAccountMarkers.SIGNED_IN)
    check(probe(null, profile) == WnacgAccountProbe(WnacgAccountMarkers.SIGNED_IN, null))
    check(probe(null, guest + denied).markers == WnacgAccountMarkers.SIGNED_OUT)
    check(probe(unknown, unknown).markers == WnacgAccountMarkers.UNRECOGNIZED)

    val shelfNav = """<div class="nav_list"><a class="cur" href="/users-users_fav.html">全部</a><a href="$origin/users-users_fav-c-7.html">書架甲</a></div>"""
    val shelfCard = """<div class="asTB"><div class="asTBcell thumb"><a href="/photos-index-aid-32.html"><img src="//img.wnimg2.cfd/example.jpg"></a></div>
        <div class="l_title"><a href="/photos-index-aid-32.html">範例 &amp; 測試</a></div></div>"""
    val nextPage = """<div class="f_left paginator"><span class="thispage">1</span><a href="/users-users_fav-page-2-c-0.html">2</a></div>"""
    val shelf = parseWnacgShelf(shelfNav + shelfCard + shelfCard + nextPage, origin, 0, 1) ?: error("Expected known shelf layout")
    check(shelf.albums == listOf(WnacgAlbum(32, "範例 & 測試", "https://img.wnimg2.cfd/example.jpg")))
    check(wnacgAlbumId(-(WNACG_ID_OFFSET + shelf.albums.single().aid).toLong()) == 32)
    check(shelf.groups.map { it.id } == listOf(0, 7) && shelf.hasNext)
    check(!checkNotNull(parseWnacgShelf(shelfNav + shelfCard + nextPage.replace("c-0.html", "c-7.html"), origin, 0, 1)).hasNext)
    check(!checkNotNull(parseWnacgShelf(shelfNav + shelfCard + nextPage.replace("/users-", "https://foreign.test/users-"), origin, 0, 1)).hasNext)
    check(parseWnacgShelf(shelfNav + shelfCard, origin, 7, 1) == null)
    check(parseWnacgShelf(shelfNav + shelfCard, origin, 0, 2) == null)
    check(parseWnacgShelf(shelfNav + shelfCard + nextPage, origin, 0, 2) == null)
    check(checkNotNull(parseWnacgShelf(shelfNav + shelfCard + """<div class="paginator"><span class="thispage">2</span></div>""", origin, 0, 2)).albums.size == 1)
    check(checkNotNull(parseWnacgShelf(shelfNav + "<div>暫無收藏</div>", origin, 0, 1)).albums.isEmpty())
    for (html in listOf(
        guest + denied, unknown, category + shelfCard, shelfNav,
        "$shelfNav<!--$shelfCard-->", "<template>$shelfNav$shelfCard</template>",
        "$guest$shelfNav$shelfCard", "$denied$shelfNav$shelfCard", "<form id='login_form'></form>$shelfNav$shelfCard",
        "<base href='https://foreign.test/'>$shelfNav$shelfCard",
        shelfNav + shelfCard.replace("/photos-", "https://foreign.test/photos-"),
        shelfNav + shelfCard.replace("aid-32", "aid-10000000"),
    )) check(parseWnacgShelf(html, origin, 0, 1) == null)
    check(wnacgShelfPath(0, 1) == "/users-users_fav-page-1-c-0.html")
    check(wnacgShelfPath(7, 2) == "/users-users_fav-page-2-c-7.html")
    check(runCatching { wnacgShelfPath(-1, 1) }.isFailure)
    check(runCatching { wnacgShelfPath(0, 10_000) }.isFailure)

    if (args.isNotEmpty()) {
        val folder = File(args.single())
        val albums = File(folder, "albums.html").readText()
        val member = File(folder, "users-index.html").readText()
        check(parseWnacgAccountMarkers(albums, origin) == WnacgAccountMarkers.SIGNED_OUT)
        check(parseWnacgMemberCenter(member, origin) == WnacgAccountMarkers.SIGNED_OUT)
        check(parseWnacgMemberCenter(File(folder, "users-login.html").readText(), origin) != WnacgAccountMarkers.SIGNED_IN)
        check(probe(albums, member).markers == WnacgAccountMarkers.SIGNED_OUT)
    }
    System.getenv("YCOMIC_WNACG_GUEST_SHELF")?.let {
        val guestShelf = File(it).readText()
        check(isWnacgShelfSignedOut(guestShelf, origin))
        check(parseWnacgShelf(guestShelf, origin, 0, 1) == null)
    }
    println("Wnacg member center, guest, challenge, signed-in shelf cards, groups, and pagination checks passed")
}
