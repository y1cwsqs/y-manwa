package com.liar.jmcomicplus.ui.nicecat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liar.jmcomicplus.data.network.noymanga.noyMangaBookId

internal const val NICECAT_HOST = "web.nicecat.cc"
internal const val NICECAT_ORIGIN = "https://$NICECAT_HOST"
internal const val NOYMANGA_HOST = "noymanga.com"
internal const val PICA_WEB_HOST = "manhuapica.com"
internal const val PICA_LINKED_HOST = "manhuabika.com"
internal const val JM_WEB_HOST = "18comic.vip"
internal const val BAOZI_MANGA_HOST = "www.baozimh.com"

internal enum class OfficialWebSite(
    val title: String,
    val host: String,
    val profileName: String,
    val proxyOnly: Boolean = false,
    val directOnly: Boolean = false,
    redirectHosts: Set<String> = emptySet(),
) {
    NiceCat("NiceCat", NICECAT_HOST, "nicecat-official", proxyOnly = true),
    NoyManga("NoyAcg", NOYMANGA_HOST, "noymanga-official", proxyOnly = true),
    PicaWeb("哔咔漫画", PICA_WEB_HOST, "picaweb-requested", proxyOnly = true),
    PicaLinked("哔咔漫画", PICA_LINKED_HOST, "picaweb-linked", proxyOnly = true),
    JmAccount("禁漫天堂", JM_WEB_HOST, "jm-registration", proxyOnly = true),
    BaoziManga("包子漫画", BAOZI_MANGA_HOST, "baozi-manga", directOnly = true,
        redirectHosts = setOf("baozimh.com", "cn.bzmgcn.com"));

    private val authority = Regex("^https://(?:${(redirectHosts + host).joinToString("|") { Regex.escape(it) }})(?::443)?(?=[/?#]|$)")
    val allowsExternalBrowser: Boolean get() = !proxyOnly

    fun requiresProxy(proxyEnabled: Boolean, previouslyUsedProxy: Boolean): Boolean =
        !directOnly && (proxyOnly || proxyEnabled || previouslyUsedProxy)

    fun allows(url: String): Boolean =
        authority.containsMatchIn(url) && url.none { it <= ' ' || it == '\u007f' || it == '\\' }
}

internal data class OfficialWebPage(val site: OfficialWebSite, val label: String, val url: String) {
    init { require(site.allows(url)) }
}

// Open the public signup page; the website owns the form, age gate, and verification.
internal val jmRegistrationPage = OfficialWebPage(OfficialWebSite.JmAccount, "注册禁漫账号", "https://$JM_WEB_HOST/signup")
internal val baoziMangaPage = OfficialWebPage(OfficialWebSite.BaoziManga, "包子漫画官网", "https://$BAOZI_MANGA_HOST/")

/** These are links exposed by the official webpage, not private client API routes. */
internal enum class NiceCatSection(val label: String, path: String) {
    Home("首页", "/"),
    Comics("漫画", "/comic/category/list/2"),
    Doujinshi("同人志", "/comic/category/list/1"),
    Bookshelf("官网书架", "/user/bookshelf"),
    History("官网历史", "/user/history");

    val url: String = "$NICECAT_ORIGIN$path"
    val page = OfficialWebPage(OfficialWebSite.NiceCat, label, url)
}

/** Routes observed on the NoyAcg website before and after normal sign-in. */
internal enum class NoyMangaSection(label: String, path: String) {
    Home("官网首页", "/"),
    Search("搜索", "/search"),
    ReadingRank("今日阅读榜", "/rankings/view"),
    FavoriteRank("今日收藏榜", "/rankings/fav"),
    Recommendations("收藏推荐", "/recommend"),
    Favorites("官网收藏", "/favorite"),
    Login("登录", "/login"),
    Register("注册", "/register");

    val page = OfficialWebPage(OfficialWebSite.NoyManga, label, "https://$NOYMANGA_HOST$path")
}

internal fun noyMangaOfficialBook(comicId: Int): OfficialWebPage? = noyMangaBookId(comicId.toLong())?.let { bid ->
    OfficialWebPage(OfficialWebSite.NoyManga, "官网阅读", "https://$NOYMANGA_HOST/manga/$bid")
}

/** Use the public landing page; the website owns its list of lines and the sign-in transition. */
internal enum class PicaWebEntry(val site: OfficialWebSite) {
    Requested(OfficialWebSite.PicaWeb),
    Linked(OfficialWebSite.PicaLinked);

    val page = OfficialWebPage(site, "选择线路", "https://${site.host}/")
}

@Composable
internal expect fun OfficialWebContent(
    request: OfficialWebPage,
    requestVersion: Int,
    isTopmost: Boolean,
    modifier: Modifier,
)
