package com.liar.jmcomicplus.data.network.baozi

import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking

/** Standalone offline checks for public Baozi pages and strict native chapter pagination. */
fun main() = runBlocking {
    check(baoziBrowseUrl("home", 2).toString() == "$BAOZI_BASE/classify?page=2")
    check(baoziBrowseUrl("latest", 2) == null)
    check(baoziSearchUrl("甲&乙 + ?").parameters["q"] == "甲&乙 + ?")

    val publicCdn = "https://static-tw.baozimh.com/cover/demo.png"
    fun card(slug: String, title: String) = """
        <div class='comics-card other'>
          <a href="$slug" class='comics-card__poster'><amp-img alt='a > b' src="$publicCdn"></amp-img></a>
          <div><a class='comics-card__title'>$title</a></div>
        </div>
    """.trimIndent()

    val listHtml = """
        ${card("/comic/demo", "示例 &amp; <span>&#x1f33c;</span>")}
        ${card("//cn.bzmgcn.com/comic/another", "另一部")}
        ${card("https://www.baozimh.com.attacker.test/comic/evil", "别站")}
        ${card("/comic/demo", "重复")}
        <template>${card("/comic/unused", "{{name}}")}</template>
        <a href="?page=2">2</a>
    """.trimIndent()
    val listing = parseBaoziListing(listHtml, Url("$BAOZI_BASE/classify?page=1"), 1)
    check(listing.cards == listOf(BaoziCard("demo", "示例 & 🌼", publicCdn), BaoziCard("another", "另一部", publicCdn)))
    check(listing.hasMore)
    check(!parseBaoziListing(listHtml, baoziSearchUrl("示例"), 1).hasMore)
    val empty = parseBaoziListing("<form class=search-form></form><p>没有找到相关漫画</p>", baoziSearchUrl("空"), 1)
    check(empty.cards.isEmpty() && !empty.hasMore)
    check(runCatching { parseBaoziListing("<title>Access denied</title>", baoziSearchUrl("示例"), 1) }.isFailure)
    check(baoziPageUrl("https://user@www.baozimh.com/comic/x") == null)
    check(baoziPageUrl("http://www.baozimh.com/comic/x") == null)
    val publicImageWithQuery = "https://s1.baozimh.com/scomic/demo/0/0/1.jpg?opaque=x%2By_42"
    check(baoziImageUrl(publicImageWithQuery).toString() == publicImageWithQuery)
    check(baoziImageUrl("https://s1.baozimh.com/scomic/%2e%2e/1.jpg") == null)

    val chapter = BaoziChapterRef("demo", 0, 7)
    check(BaoziChapterRef.fromKey(chapter.key) == chapter)
    val entry = Url("$BAOZI_BASE/user/page_direct?comic_id=demo&chapter_slot=7&section_slot=0&opaque=sample%2Bvalue")
    val detailHtml = """
        <meta property="og:image" content="$publicCdn">
        <h1 class='comics-detail__title'><b>示例</b></h1>
        <h2 class='comics-detail__author'>甲，乙</h2>
        <p class='comics-detail__desc'>公开简介</p>
        <div class='tag-list'><span class='tag'>科幻</span></div>
        <a class='comics-chapters__item' href='/user/page_direct?comic_id=demo&amp;chapter_slot=7&amp;section_slot=0&amp;opaque=sample%2Bvalue'>第7话</a>
        <a class='comics-chapters__item' href='/comic/chapter/demo/0_7.html'>重复条目</a>
        <a class='comics-chapters__item' href='/comic/chapter/demo/0_0.html'>序章</a>
        <a class='comics-chapters__item' href='/comic/chapter/other/0_6.html'>其他漫画</a>
        <a class='comics-chapters__item' href='/comic/chapter/demo/0_8.html?comic_id=other'>与路径身份矛盾</a>
        <a class='comics-chapters__item paid' href='/comic/chapter/demo/0_9.html'>锁定</a>
    """.trimIndent()
    val detail = parseBaoziDetail(detailHtml, Url("$BAOZI_BASE/comic/demo"), "demo")
    check(detail.title == "示例" && detail.authors == listOf("甲", "乙"))
    check(detail.description == "公开简介" && detail.tags == listOf("科幻") && detail.cover == publicCdn)
    check(detail.chapters.map { it.chapter.slot to it.title } == listOf(0 to "序章", 7 to "第7话"))
    check(detail.chapters.last().entryUrl.toString() == entry.toString())
    check(runCatching { parseBaoziDetail("<h1 class=comics-detail__title>无章</h1>", Url("$BAOZI_BASE/comic/demo"), "demo") }
        .exceptionOrNull()?.message == "包子漫画官网未提供可公开读取的章节")

    val first = Url("https://cn.bzmgcn.com/comic/chapter/demo/0_7.html")
    val second = Url("https://cn.bzmgcn.com/comic/chapter/demo/0_7_2.html")
    val one = "https://s1.baozicdn.com/scomic/demo/0/7/1.jpg?r=4"
    val two = "https://s1.baozicdn.com/scomic/demo/0/7/2.webp?v=alpha%2Bbeta"
    val three = "https://s1.baozicdn.com/scomic/demo/0/7/3.webp"
    fun amp(index: Int, link: String) = "<amp-img id=chapter-img-7-$index src='$link'></amp-img>"
    val firstHtml = amp(1, one) + amp(2, two) + amp(3, publicCdn) +
        "<a href='/comic/chapter/demo/0_8.html'>下一页</a><a href='${second.encodedPath}'>下一頁</a>"
    val secondHtml = amp(2, two) + "<amp-img id=chapter-img-7-3 src='$three' />" +
        "<a href='/comic/chapter/demo/0_8.html'>下一话</a>"
    val calls = mutableListOf<Url>()
    val images = loadBaoziChapter(chapter, entry) { url ->
        calls += url
        when (url) {
            entry -> BaoziHtmlPage(first, firstHtml)
            second -> BaoziHtmlPage(second, secondHtml)
            else -> error("Unexpected request: $url")
        }
    }
    check(calls == listOf(entry, second))
    check(images == listOf(one, two, three))
    check(runCatching { parseBaoziReaderPart(amp(1, publicCdn), first, chapter) }.isFailure)
    check(runCatching {
        loadBaoziChapter(chapter, entry) { url ->
            if (url == entry) BaoziHtmlPage(first, firstHtml)
            else BaoziHtmlPage(second, amp(1, one) + "<a href='${first.encodedPath}'>下一页</a>")
        }
    }.isFailure)

    val cancelledCalls = mutableListOf<Url>()
    val cancelled = async {
        loadBaoziChapter(chapter, first) { url ->
            cancelledCalls += url
            if (url == first) {
                currentCoroutineContext().cancel()
                BaoziHtmlPage(first, firstHtml)
            } else BaoziHtmlPage(second, secondHtml)
        }
    }
    check(runCatching { cancelled.await() }.exceptionOrNull() is CancellationException)
    check(cancelledCalls == listOf(first))

    println("Baozi public list, detail, URL validation, native chapter pagination and cancellation checks passed")
}
