package com.liar.jmcomicplus.ui.nicecat

import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.ui.navigation.BAOZI_MANGA_SOURCE
import com.liar.jmcomicplus.ui.navigation.PICA_WEB_SOURCE
import com.liar.jmcomicplus.ui.navigation.contentSourceEntries
import com.liar.jmcomicplus.ui.navigation.contentSourceName
import com.liar.jmcomicplus.ui.navigation.isOfficialWebSource

/** Standalone assertions against the shared module. Does not contact the site. */
fun main() {
    check(contentSourceEntries.single { it.id == ComicSources.NICECAT }.let { entry ->
        entry.available && !entry.webOnly && entry.domain == "web.nicecat.cc" && entry.group == "漫画内容"
    })
    check(contentSourceName(ComicSources.NICECAT) == "NiceCat")
    check(contentSourceEntries.filter { isOfficialWebSource(it.id) }.map { it.id }.toSet() == setOf(PICA_WEB_SOURCE))
    check(ComicSources.registered(BAOZI_MANGA_SOURCE)?.title == "包子漫画")
    check(ComicSources.registered(ComicSources.HIPMH)?.title == "嬉皮漫画")
    check(ComicSources.registered(ComicSources.MANGABALL)?.title == "MangaBall")
    for (id in listOf(PICA_WEB_SOURCE, "unknown")) check(ComicSources.registered(id) == null)
    check(NiceCatSection.entries.map { it.url } == listOf(
        "https://web.nicecat.cc/",
        "https://web.nicecat.cc/comic/category/list/2",
        "https://web.nicecat.cc/comic/category/list/1",
        "https://web.nicecat.cc/user/bookshelf",
        "https://web.nicecat.cc/user/history",
    ))
    val niceCat = OfficialWebSite.NiceCat
    check(NiceCatSection.entries.all { it.page.site == niceCat && niceCat.allows(it.url) })
    check(niceCat.allows("https://web.nicecat.cc:443/comic/info/id.Synthetic42"))
    check(niceCat.allows("https://web.nicecat.cc/comic/book/reader/id.Synthetic42#page-8"))
    check(listOf(
        "http://web.nicecat.cc/",
        "https://nicecat.cc/",
        "https://web.nicecat.cc.example.com/",
        "https://example.com/?redirect=https://web.nicecat.cc/",
        "https://web.nicecat.cc@bad.invalid/",
        "https://user@web.nicecat.cc/",
        "https://web.nicecat.cc:8443/",
        "https://web.nicecat.cc/path with whitespace",
        "https://web.nicecat.cc\\@bad.invalid/",
        "https://web.nicecat.cc\n/",
        "file:///data/local/fixture.html",
        "javascript:void(0)",
        "intent://web.nicecat.cc/",
    ).none(niceCat::allows))

    val noyManga = OfficialWebSite.NoyManga
    check(contentSourceEntries.single { it.id == ComicSources.NOYMANGA }.let { entry ->
        entry.available && !entry.webOnly && entry.domain == noyManga.host && entry.group == "漫画内容"
    })
    check(contentSourceName(ComicSources.NOYMANGA) == noyManga.title)
    check(ComicSources.keyForComicId(-400_000_123) == ComicSources.NOYMANGA)
    check(ComicSources.forChapterId(-400_000_123L).title == noyManga.title)
    check(noyMangaOfficialBook(-400_000_123)?.url == "https://noymanga.com/manga/123")
    check(noyMangaOfficialBook(-300_000_123) == null && noyMangaOfficialBook(123) == null)
    check(niceCat.profileName != noyManga.profileName)
    val noyPages = NoyMangaSection.entries.map { it.page }
    check(noyPages.map { it.label to it.url } == listOf(
        "官网首页" to "https://noymanga.com/",
        "搜索" to "https://noymanga.com/search",
        "今日阅读榜" to "https://noymanga.com/rankings/view",
        "今日收藏榜" to "https://noymanga.com/rankings/fav",
        "收藏推荐" to "https://noymanga.com/recommend",
        "官网收藏" to "https://noymanga.com/favorite",
        "登录" to "https://noymanga.com/login",
        "注册" to "https://noymanga.com/register",
    ))
    check(noyPages.all { it.site == noyManga && noyManga.allows(it.url) && !niceCat.allows(it.url) })
    check(NiceCatSection.entries.none { noyManga.allows(it.url) })
    check(listOf(
        "http://noymanga.com/login",
        "https://www.noymanga.com/login",
        "https://release.noymanga.com/",
        "https://noymanga.com.evil.invalid/login",
        "https://noymanga.com@evil.invalid/login",
        "https://noymanga.com:8443/login",
        "https://evil.invalid/login?next=https://noymanga.com/",
    ).none(noyManga::allows))
    check(runCatching { OfficialWebPage(noyManga, "Wrong site", NiceCatSection.Home.url) }.isFailure)

    check(contentSourceEntries.single { it.id == PICA_WEB_SOURCE }.let {
        it.available && it.webOnly && it.name == "哔咔漫画" && it.domain == "manhuapica.com"
    })
    val requested = PicaWebEntry.Requested
    val linked = PicaWebEntry.Linked
    check(requested.page.url == "https://manhuapica.com/" && linked.page.url == "https://manhuabika.com/")
    check(requested.page.label == "选择线路" && linked.page.label == "选择线路")
    for (entry in PicaWebEntry.entries) {
        val site = entry.site
        check(site.allows(entry.page.url))
        check(site.requiresProxy(proxyEnabled = false, previouslyUsedProxy = false))
        check(site.requiresProxy(proxyEnabled = false, previouslyUsedProxy = true))
        check(site.requiresProxy(proxyEnabled = true, previouslyUsedProxy = false))
        check(!site.allowsExternalBrowser)
        check(!site.allows("http://${site.host}/"))
        check(!site.allows("https://${site.host}@bad.invalid/"))
        check(!site.allows("https://${site.host}.bad.invalid/"))
        check(!site.allows("https://${site.host}:8443/"))
    }
    check(!requested.site.allows(linked.page.url) && !linked.site.allows(requested.page.url))
    val jm = OfficialWebSite.JmAccount
    check(jmRegistrationPage.site == jm && jmRegistrationPage.url == "https://18comic.vip/signup")
    check(contentSourceEntries.single { it.id == "jm18" }.let { it.domain == jm.host && !it.webOnly })
    check(jm.requiresProxy(proxyEnabled = false, previouslyUsedProxy = false) && !jm.allowsExternalBrowser)
    check(listOf("http://18comic.vip/signup", "https://18comic.vip@bad.invalid/", "https://18comic.vip.bad.invalid/", "https://18comic.vip:8443/signup").none(jm::allows))
    check(OfficialWebSite.entries.map { it.profileName }.distinct().size == OfficialWebSite.entries.size)
    check(niceCat.requiresProxy(proxyEnabled = false, previouslyUsedProxy = false))
    check(niceCat.requiresProxy(proxyEnabled = false, previouslyUsedProxy = true))
    check(noyManga.requiresProxy(proxyEnabled = true, previouslyUsedProxy = false))
    check(noyManga.requiresProxy(proxyEnabled = false, previouslyUsedProxy = false))
    check(!niceCat.allowsExternalBrowser && !noyManga.allowsExternalBrowser)
    val baozi = OfficialWebSite.BaoziManga
    check(contentSourceEntries.single { it.id == BAOZI_MANGA_SOURCE }.let {
        it.available && !it.webOnly && it.name == "包子漫画" && it.domain == "www.baozimh.com"
    })
    check(baoziMangaPage.site == baozi && baoziMangaPage.url == "https://www.baozimh.com/")
    check(!baozi.directOnly && baozi.proxyOnly && !baozi.allowsExternalBrowser)
    for (proxyEnabled in listOf(false, true)) for (previouslyUsedProxy in listOf(false, true)) {
        check(baozi.requiresProxy(proxyEnabled, previouslyUsedProxy))
        check(requested.site.requiresProxy(proxyEnabled, previouslyUsedProxy))
    }
    check(baozi.allows("https://cn.bzmgcn.com/comic/fixture") && baozi.allows("https://baozimh.com:443/"))
    check(listOf(
        "http://cn.bzmgcn.com/", "https://cn.bzmgcn.com.example.invalid/", "https://cn.bzmgcn.com@bad.invalid/",
        "https://cn.bzmgcn.com:8443/", "https://bzmgcn.com/", "https://www.baozimh.com\\@bad.invalid/",
        requested.page.url,
    ).none(baozi::allows))
    println("Web sources, HTTPS redirects, isolated profiles and native Baozi entry checks passed")
}
