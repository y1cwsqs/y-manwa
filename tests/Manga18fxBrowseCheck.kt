package com.liar.jmcomicplus.data.network.manga18fx

import com.liar.jmcomicplus.ui.manwa.manga18fxSearchTabs
import com.liar.jmcomicplus.ui.manwa.manga18fxTabs
import java.io.File
import kotlin.time.Instant

/** Standalone offline assertions for Manga18FX public HTML and calendar handling. */
fun main(args: Array<String>) {
    check(manga18fxTabs.map { it.key } == listOf("home", "today"))
    check(manga18fxSearchTabs.map { it.key } == listOf("home")) // one owner for the date-scoped cache
    val nav = """
        <div class="menu">
          <a href='/manga-genre/action'><b>Action</b> &amp; More</a>
          <a href="https://manga18fx.com/manga-genre/action/">Duplicate</a>
          <a href="//www.manga18fx.com/manga-genre/science-fiction">Science Fiction</a>
          <a href="/manhwa-raw">Manhwa Raw</a>
          <a href="/hot-manga">Hot Manga</a>
          <a href="/manga-genre/action/2">Pagination</a>
          <a href="/manga-genre/action?orderby=views">Sort</a>
          <a href="https://manga18fx.com.invalid/manga-genre/bad">Untrusted origin</a>
          <a href="https://manga18fx.com@invalid.example/manga-genre/bad">Untrusted origin</a>
        </div>
    """.trimIndent()
    check(parseManga18fxCategories(nav) == listOf(
        Manga18fxCategory("genre:action", "Action & More"),
        Manga18fxCategory("genre:science-fiction", "Science Fiction"),
        Manga18fxCategory("raw", "Manhwa Raw"),
        Manga18fxCategory("popular", "Hot Manga"),
    ))
    check(parseManga18fxDetailCategories(nav + """
        <div class="genres-content"><div><a rel="tag" href="/manga-genre/alternative">Alternative</a></div>
        <a rel="tag" href="/manga-genre/history">History</a></div>
    """).map { it.key } == listOf("genre:alternative", "genre:history"))
    val seriesTitle = """
        <title>Read A-Rank - Sea &amp; Sky Manga - Manga18FX</title>
        <h1>Unrelated heading</h1>
        <div class="post-title series"><h1>A-Rank - <em>Sea &amp; Sky</em></h1></div>
    """.trimIndent()
    check(parseManga18fxDetailTitle(seriesTitle) == "A-Rank - Sea & Sky")
    check(parseManga18fxDetailTitle("<title>Read A-Rank - Sea &amp; Sky - Manga18FX</title>") == "A-Rank - Sea & Sky")
    check(parseManga18fxDetailTitle("<h1>Unrelated heading</h1><title>Unavailable - Website</title>") == null)

    check(manga18fxBrowseUrl("home", 1) == "$MANGA18FX_BASE/")
    check(manga18fxBrowseUrl("today", 2) == "$MANGA18FX_BASE/page/2")
    check(manga18fxBrowseUrl("genre:action", 2) == "$MANGA18FX_BASE/manga-genre/action/2")
    check(manga18fxBrowseUrl("raw", 2) == "$MANGA18FX_BASE/manhwa-raw/2")
    check(manga18fxBrowseUrl("popular", 2) == "$MANGA18FX_BASE/hot-manga?page=2")
    check(manga18fxBrowseUrl("genre:../../wrong-origin", 1) == null)
    check(manga18fxBrowseUrl("unknown", 1) == null && manga18fxBrowseUrl("home", 0) == null)
    check(manga18fxSearchUrl("two%20words", 2) == "$MANGA18FX_BASE/search?q=two%20words&page=2")

    fun card(slug: String, marker: String = "") = """
        <div class="page-item"><div><a href="/manga/$slug" title="Example manga"><img data-src="/webtoon/example.jpg"></a></div>
        <div class="chapter-item"><span class="post-on">$marker</span></div></div>
    """
    val markup = """
        <div class="listupd trending-block">${card("carousel-only")}</div>
        <div class="listupd">${card("dated", "Dec 20, 26")}${card("badge", "<img src='/images/new.gif'>")}
        <div class="blog-pager"><ul class="pagination">
          <li class="next"><a href="/page/2" data-page="1">Next</a></li>
        </ul></div></div>
    """
    check(parseManga18fxCards(markup).map { it.slug } == listOf("carousel-only", "dated", "badge"))
    check(parseManga18fxUpdateCandidates(markup).map { it.slug } == listOf("dated", "badge"))
    check(parseManga18fxListing(markup).map { it.slug } == listOf("dated", "badge"))
    check(manga18fxHasNextPage(markup, 1) && !manga18fxHasNextPage(markup, 2))
    check(!manga18fxHasNextPage(markup.replace("class=\"next\"", "class=\"next disabled\""), 1))
    check(!manga18fxHasNextPage(markup.replace("href=\"/page/2\"", "href=\"//outside.test/page/2\""), 1))
    check(hasManga18fxListing("<div class='listupd'></div>"))
    check(parseManga18fxListing("<div class='listupd'></div>").isEmpty())
    check(!hasManga18fxListing("<div class='listupd trending-block'></div>"))

    val detail = """
        <script type="application/ld+json">{"@graph":[
          {"@type":"Article","@id":"$MANGA18FX_BASE/manga/dated#webpage","dateModified":"2026-12-21T22:00:00Z"},
          {"@type":"WebPage","@id":"$MANGA18FX_BASE/manga/dated/chapter-1#webpage","dateModified":"2026-12-21T22:00:00Z"},
          {"@type":"WebPage","@id":"https://other.test/manga/dated#webpage","dateModified":"2026-12-21T22:00:00Z"},
          {"@type":"WebPage","@id":"$MANGA18FX_BASE/manga/dated#webpage","dateModified":"2026-12-20T17:15:00+00:00"}
        ]}</script>
    """
    val modification = checkNotNull(parseManga18fxSeriesUpdatedAt(detail, "dated"))
    check(modification == Instant.parse("2026-12-20T17:15:00Z"))
    check(parseManga18fxSeriesUpdatedAt(detail, "badge") == null)
    check(parseManga18fxSeriesUpdatedAt(markup, "badge") == null) // a NEW badge is not time evidence
    check(parseManga18fxSeriesUpdatedAt(detail.replace("2026-12-20T17:15:00+00:00", "2026-12-20"), "dated") == null)
    check(parseManga18fxSeriesUpdatedAt(detail.replace("2026-12-20T17:15:00+00:00", "2026-12-20T17:15:00"), "dated") == null)

    val now = Instant.parse("2026-12-21T05:00:00Z").epochSeconds
    check(manga18fxLocalDay(modification.epochSeconds, 8 * 3600) == manga18fxLocalDay(now, 8 * 3600))
    check(manga18fxLocalDay(modification.epochSeconds, 0) < manga18fxLocalDay(now, 0))
    val laterUtc = Instant.parse("2026-12-22T03:00:00Z").epochSeconds
    check(manga18fxLocalDay(laterUtc, -5 * 3600) == manga18fxLocalDay(now, -5 * 3600))
    check(manga18fxLocalDay(-1, 0) == -1L && manga18fxLocalDay(0, -1) == -1L)
    check(manga18fxLocalDay(0, 0) == 0L && manga18fxLocalDay(-1, 1) == 0L)

    // Optional captures are never checked into source and their contents are not printed.
    if (args.size == 3) {
        val homepage = File(args[0]).readText()
        check(parseManga18fxCategories(homepage).size >= 20)
        check(parseManga18fxCategories(homepage).any { it.key == "raw" })
        check(parseManga18fxCategories(homepage).any { it.key == "popular" })
        check(parseManga18fxUpdateCandidates(homepage).size >= 20)
        check(manga18fxHasNextPage(homepage, 1))
        val detailPage = File(args[1]).readText()
        check(parseManga18fxDetailCategories(detailPage).any { it.key == "genre:action" })
        check(parseManga18fxSeriesUpdatedAt(detailPage, args[2]) != null)
    }

    println("Manga18FX routes, category and pager HTML, and strict local-day evidence checks passed")
}
