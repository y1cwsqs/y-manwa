package com.liar.jmcomicplus.data.network.hipmh

import io.ktor.http.Url
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** Offline parser, URL and bounded public chapter-list checks, optionally replaying live public fixtures. */
fun main(args: Array<String>) = runBlocking {
    val key = "bToyMzQ3NQ"
    val first = hipmhDetail(key)
    check(hipmhBrowse("home", "", 1)?.url.toString() == "$HIPMH_SITE/")
    check(hipmhBrowse("home", "", 2) == null)
    check(hipmhBrowse("weekly", "", 2)?.url?.parameters?.get("page") == "2")
    check(hipmhBrowse("cn", "", 1)?.url?.parameters?.get("category") == "2")
    check(hipmhBrowse("ko", "", 1)?.url?.parameters?.get("category") == "1")
    check(hipmhBrowse("wu-xia", "popular", 1)?.url?.parameters?.get("genre") == "39")
    check(hipmhBrowse("completed", "", 1)?.url?.parameters?.get("status") == "completed")
    check(hipmhBrowse("latest", "updated", 1)?.url?.parameters?.get("sort") == "latest")
    val query = "一人 & 乙+ ?"
    check(hipmhSearch(query, 2).url.parameters["q"] == query)
    check(hipmhChapterCatalog(key, 2).parameters["mid"] == key)
    check(hipmhWorkKey("$key-alias-a") == hipmhWorkKey("$key-alias-b"))

    val cover = "$HIPMH_COVER/tx/vertical/demo.webp"
    check(hipmhCover("/tx/vertical/demo.webp")?.toString() == cover)
    check(hipmhCover("https://cover.s3imgs.top.evil.test/tx/vertical/demo.webp") == null)
    check(hipmhCover("https://someone@cover.s3imgs.top/tx/vertical/demo.webp") == null)
    check(hipmhCover("https://cover.s3imgs.top:444/tx/vertical/demo.webp") == null)
    check(hipmhCover("https://cover.s3imgs.top/tx/vertical/%2e%2e/demo.webp") == null)
    check(hipmhCover("https://cover.s3imgs.top/tx/vertical/demo.webp?a=1") == null)
    check(hipmhCover("https://cover.s3imgs.top/tx/chapter/demo.webp") == null)
    check(hipmhPageWorkKey("//m.hipmh.com/$key", first) == null)
    check(hipmhPageWorkKey("https://m.hipmh.com.evil.test/works/$key", first) == null)
    check(hipmhPageWorkKey("/works/$key?other=1", first) == null)
    check(hipmhSameResource(first, Url("$HIPMH_SITE/works/$key-alias")))
    check(!hipmhSameResource(first, Url("$HIPMH_SITE/works/bToOther")))
    check(!hipmhSameResource(first, Url("https://another.invalid/works/$key")))
    check(!hipmhSameResource(Url(cover), Url("$HIPMH_COVER/tx/vertical/other.webp")))
    val chapterRequest = hipmhChapterCatalog(key, 2)
    check(!hipmhSameResource(chapterRequest, hipmhChapterCatalog(key, 3)))
    check(!hipmhSameResource(chapterRequest, Url("$chapterRequest&mid=bToOther")))

    val rank = Url("$HIPMH_SITE/weekly?page=1")
    val html = """
        <script>const bad='<a class="manga-card-link" href="/works/bToBAD" aria-label="Skip"></a>'</script>
        <a href='/works/$key-alias-a' class='extra manga-card-link' aria-label='甲 &amp; &#x1f33c;'><img src='$cover'></a>
        <a href='/works/$key-alias-b' class='manga-card-link' aria-label='重复'></a>
        <a href='https://example.invalid/works/bToBAD' class='manga-card-link' aria-label='非本站'></a>
        <a href='?page=2'>下一页</a>
    """.trimIndent()
    val parsedRank = parseHipmhFrontPage(html, rank, 1)
    check(parsedRank == HipmhList(listOf(HipmhCard(key, "甲 & 🌼", cover)), hasMore = true))
    check(!parseHipmhFrontPage(html, Url("$HIPMH_SITE/"), 1).hasMore)
    val details = """
        <meta property='og:description' content='公開 &amp; 正常'>
        <div id='chapters-config' data-mid='$key'></div>
        <div data-manga-path='/works/$key' data-manga-title='作品示例' data-cover-url='$cover'></div>
        <a href='/author/12' title='姓名'></a><a href='/genre/xi-tong' title='系统'></a>
        <a href='/tag/xi-tong' title='系统'></a>
    """.trimIndent()
    check(parseHipmhWork(details, first, key) == HipmhWorkDetail("作品示例", cover, "公開 & 正常", listOf("姓名"), listOf("系统")))
    check(runCatching { parseHipmhWork(details, first, "bToWrong") }.isFailure)

    val json = """{"code":200,"data":{"items":[{"mid":"$key-fixture","title":"作品","vertical_image_url":"/tx/vertical/demo.webp"}],"page":2,"total":32,"total_pages":3}}"""
    check(parseHipmhCatalog(json, 2, HipmhListFormat.CATALOG).cards == listOf(HipmhCard(key, "作品", cover)))
    check(parseHipmhCatalog(json, 2, HipmhListFormat.CATALOG).hasMore)
    check(runCatching { parseHipmhCatalog(json, 1, HipmhListFormat.CATALOG) }.isFailure)
    val empty = """{"code":200,"data":{"data":[],"page":2,"page_size":20,"total":0,"total_pages":1}}"""
    check(parseHipmhCatalog(empty, 2, HipmhListFormat.SEARCH) == HipmhList(emptyList(), false))

    fun page(index: Int, total: Int, ids: List<String>): HipmhChapterPage {
        val entries = ids.joinToString(",") { """{"hid":"$it","title":"title $it"}""" }
        return parseHipmhChapterCatalog("""{"code":200,"data":{"items":[$entries],"page":$index,"total_pages":$total}}""", key, index)
    }
    val chapter1 = "$key-SEQ1"
    val chapter2 = "$key-SEQ2"
    val chapter3 = "$key-SEQ3"
    val p1 = page(1, 2, listOf(chapter1, chapter2, "../not-an-id"))
    val p2 = page(2, 2, listOf(chapter2, chapter3))
    val visited = mutableListOf<Int>()
    val chapters = loadHipmhChapterCatalog {
        visited += it
        if (it == 1) p1 else p2
    }
    check(visited == listOf(1, 2) && chapters.map { it.ref.hid } == listOf(chapter1, chapter2, chapter3))
    check(runCatching { loadHipmhChapterCatalog { p1.copy(totalPages = 3) } }.isFailure)
    check(runCatching { loadHipmhChapterCatalog { p1.copy(totalPages = 101) } }.isFailure)
    check(withTimeoutOrNull(30) {
        loadHipmhChapterCatalog { page -> if (page == 1) p1 else { delay(1000); p2 } }
    } == null)

    args.firstOrNull()?.let { fixturePath ->
        fun read(name: String) = File(fixturePath, name).readText(Charsets.UTF_8)
        val home = parseHipmhFrontPage(read("home.html"), Url("$HIPMH_SITE/"), 1)
        val weekly = parseHipmhFrontPage(read("weekly.html"), rank, 1)
        val detail = parseHipmhWork(read("work.html"), first, key)
        val search = parseHipmhCatalog(read("search.json"), 1, HipmhListFormat.SEARCH)
        val category = parseHipmhCatalog(read("category.json"), 1, HipmhListFormat.CATALOG)
        val a = parseHipmhChapterCatalog(read("chapters01.json"), key, 1)
        val b = parseHipmhChapterCatalog(read("chapters02.json"), key, 2)
        val last = parseHipmhChapterCatalog(read("chapters17.json"), key, 17)
        check(home.cards.isNotEmpty() && home.cards.any { it.cover.isNotBlank() })
        check(weekly.cards.isNotEmpty() && weekly.hasMore)
        check(detail.title == "一人之下" && detail.cover.isNotBlank() && detail.authors.isNotEmpty())
        check(search.cards.any { it.workKey == key } && category.cards.isNotEmpty())
        check(a.chapters.size == 50 && b.chapters.size == 50 && last.chapters.isNotEmpty())
        check(a.chapters.map { it.ref }.intersect(b.chapters.map { it.ref }.toSet()).isEmpty())
        println("Hipmh live fixture replay passed: home=${home.cards.size}, weekly=${weekly.cards.size}, search=${search.cards.size}, category=${category.cards.size}, chapters=${a.chapters.size}/${b.chapters.size}/${last.chapters.size}")
    }
    println("Hipmh public catalog parser, URL validation, chapter pagination, and cancellation checks passed")
}
