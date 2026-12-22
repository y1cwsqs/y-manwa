package com.liar.jmcomicplus.data.network.mangaball

import io.ktor.client.HttpClient
import io.ktor.client.engine.ProxyBuilder
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.http
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

private const val TITLE = "685154f0702284f834178433"
private const val OTHER_TITLE = "6b11321d58b1da5c4b223df4"
private const val CHAPTER = "6a169678499d4c97276521f8"
private const val EARLIER = "6a169678499d4c97276521f7"
private const val ENGLISH = "6b0fdabedf2ada302cf00d4c"
private const val CDN = "https://chikorita.red-and-blue.net"
private const val COVER = "https://bulbasaur.poke-black-and-white.net/covers/$TITLE/cover_1752073746362.webp"
private const val ALT_COVER = "https://uploads.mangadex.org/covers/demo/cover.jpg"
private const val PAGE_ONE = "$CDN/storage/$TITLE/0/147/godamh/cn/$CHAPTER-001.webp"
private const val PAGE_TWO = "$CDN/storage/$TITLE/0/147/godamh/cn/$CHAPTER-002.webp"

fun main(args: Array<String>) = runBlocking {
    publicFixtures()
    println("MangaBall URL, JSON, chapter ordering, bounds and cancellation fixtures passed")
    if (args.isNotEmpty()) publicProxySmoke(args.single())
}

private fun publicFixtures() {
    val home = mangaBallListUrl(1, "home")
    check(home.host == "mangaball.net" && home.parameters["sort_by"] == "lastupdate")
    check(mangaBallListUrl(2, "popular").parameters["sort_by"] == "views")
    check(mangaBallListUrl(3, "manhwa").parameters["type"] == "manhwa")
    check(mangaBallListUrl(4, "action").parameters["included_tags"] == "685146c5f3ed681c80f257e3")
    val search = mangaBallListUrl(2, keyword = "魔法 & ??? + #")
    check(Url(search.toString()).parameters["keyword"] == "魔法 & ??? + #")
    check(search.parameters["sort_by"] == null)
    check(runCatching { mangaBallListUrl(0) }.isFailure)
    check(runCatching { mangaBallListUrl(1, "not-a-tag") }.isFailure)

    val payload = """{"id":"$TITLE","name":"葬送的芙莉蓮","image":{"cover":{"path":"$TITLE\\cover_1752073746362.webp"}}}"""
    val list = """{"code":200,"status":"success","data":[$payload,$payload,{"id":"invalid"}],"pagination":{"page":2,"total_pages":4}}"""
    val parsed = parseMangaBallListing(list, 2)
    check(parsed.cards.single() == MangaBallCard(TITLE, "葬送的芙莉蓮", COVER) && parsed.hasMore)
    check(runCatching { parseMangaBallListing(list, 1) }.isFailure)
    check(runCatching { parseMangaBallListing(list.replace("success", "error"), 2) }.isFailure)
    val empty = parseMangaBallListing("""{"code":200,"status":"success","data":[],"pagination":{"page":1,"total_pages":0}}""", 1)
    check(empty.cards.isEmpty() && !empty.hasMore)

    val wrongTitleCover = COVER.replace(TITLE, OTHER_TITLE)
    val detail = parseMangaBallDetail("""
        {"code":200,"status":"success","data":{"id":"$TITLE","name":"作品",
           "author":[{"name":"甲"},{"name":"乙"},{"name":"甲"}],"tags":[{"name":"冒险"}],
           "description":["第一段","第二段"],"image":{"cover":{"path":"https://untrusted.invalid/demo.jpg"},
             "file":"$wrongTitleCover","cdn_mangadex":"$ALT_COVER"}}}
    """.trimIndent(), TITLE)
    check(detail.authors == listOf("甲", "乙") && detail.tags == listOf("冒险"))
    check(detail.description == "第一段\n\n第二段" && detail.card.coverUrl == ALT_COVER)
    check(runCatching { parseMangaBallDetail("""{"status":"success","data":$payload}""", OTHER_TITLE) }.isFailure)

    fun chapter(id: String, number: Int, lang: String, titleId: String = TITLE, status: String = "published") =
        """{"id":"$id","title_id":"$titleId","status":"$status","number":$number,"lang":"$lang","group":{"name":"组"}}"""
    val a = chapter(CHAPTER, 147, "cn")
    val directory = """{"status":"success","data":[$a,${chapter(EARLIER, 146, "cn")},${chapter(ENGLISH, 10, "en")},$a,
        ${chapter("000000000000000000000001", 1, "cn", OTHER_TITLE)},${chapter("000000000000000000000002", 1, "cn", status = "draft")}]}"""
    val releases = parseMangaBallChapters(directory, TITLE)
    check(releases.map { it.ref.remoteId } == listOf(EARLIER, CHAPTER, ENGLISH))
    check(releases[1].label == "第147话 [中文 · 组]")
    check(runCatching { parseMangaBallChapters(directory, TITLE) { throw CancellationException("fixture") } }
        .exceptionOrNull() is CancellationException)

    val ref = MangaBallChapterRef(CHAPTER, TITLE)
    fun pages(vararg imageUrls: String) = """{"code":200,"status":"success","data":{"chapter":{
        "id":"$CHAPTER","title_id":"$TITLE","next_chapter":{"id":"$ENGLISH"},
        "pages":[${imageUrls.joinToString(",") { "\"$it\"" }}]}}}"""
    val alias = PAGE_ONE.replace(CDN, "https://bulbasaur.poke-black-and-white.net")
    check(parseMangaBallPages(pages(PAGE_ONE, alias, PAGE_TWO, PAGE_ONE), ref) == listOf(PAGE_ONE, PAGE_TWO))
    check(runCatching { parseMangaBallPages(pages(PAGE_ONE), ref.copy(remoteId = EARLIER)) }.isFailure)
    check(runCatching { parseMangaBallPages(pages(PAGE_ONE.replace(TITLE, OTHER_TITLE)), ref) }.isFailure)
    check(runCatching { parseMangaBallPages(pages(), ref) }.isFailure)
    check(runCatching { parseMangaBallPages(pages(*Array(MANGABALL_MAX_IMAGES + 1) { PAGE_ONE }), ref) }.isFailure)
    check(runCatching { parseMangaBallPages(pages(PAGE_ONE), ref) { throw CancellationException("fixture") } }
        .exceptionOrNull() is CancellationException)
    check(mangaBallImageUrl("$PAGE_ONE?variant=a%2Bb")?.toString() == "$PAGE_ONE?variant=a%2Bb")
    for (address in listOf(
        PAGE_ONE.replace("https:", "http:"),
        PAGE_ONE.replace(CDN, "$CDN.invalid"),
        PAGE_ONE.replace(CDN, "$CDN:444"),
        PAGE_ONE.replace("https://", "https://name@"),
        PAGE_ONE.replace("/0/", "/../"),
        PAGE_ONE.replace("/0/", "/%2e%2e/"),
        PAGE_ONE.replace("/0/", "/one%2Ftwo/"),
        PAGE_ONE.replace(".webp", ".html"),
        "https://mangaball.com/covers/$TITLE/cover.png",
        "https://127.0.0.1/covers/$TITLE/cover.png",
    )) check(mangaBallImageUrl(address) == null)
}

/** Optional live smoke: TCP is restricted to the specified local HTTP proxy, never a direct route. */
private suspend fun publicProxySmoke(proxy: String) {
    val proxyUrl = Url(proxy)
    check(proxyUrl.host == "127.0.0.1" && proxy.startsWith("http://127.0.0.1:"))
    HttpClient(CIO) {
        expectSuccess = false
        followRedirects = false
        engine { this.proxy = ProxyBuilder.http(proxyUrl) }
        install(HttpTimeout) { requestTimeoutMillis = 25_000 }
    }.use { client ->
        val http = MangaBallHttp { client }
        val listing = parseMangaBallListing(http.json(mangaBallListUrl(1, keyword = "Sousou no Frieren")), 1)
        check(listing.cards.any { it.remoteId == TITLE })
        val detail = parseMangaBallDetail(http.json(mangaBallDetailUrl(TITLE)), TITLE)
        check(detail.card.coverUrl.isNotEmpty())
        val chapters = parseMangaBallChapters(http.chapterDirectory(TITLE), TITLE)
        val ref = chapters.first { it.ref.remoteId == CHAPTER }.ref
        val pages = parseMangaBallPages(http.json(mangaBallChapterUrl(ref.remoteId)), ref)
        check(http.image(detail.card.coverUrl).isNotEmpty())
        check(http.image(pages.first()).isNotEmpty())
        println("MangaBall proxied .net search, detail, ${chapters.size} releases, ${pages.size} ordered pages, cover and reader image passed")
    }
}
