package com.liar.jmcomicplus.data.network.baozi

import io.ktor.http.Url
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class BaoziHtmlPage(val url: Url, val html: String)

/** Same-chapter continuation only, never a recursive crawl across works or chapters. */
internal suspend fun loadBaoziChapter(
    chapter: BaoziChapterRef,
    entryUrl: Url,
    fetch: suspend (Url) -> BaoziHtmlPage,
): List<String> {
    check(entryUrl.baoziChapterRef() == chapter) { "包子漫画章节链接不匹配" }
    val context = currentCoroutineContext()
    val images = linkedSetOf<String>()
    val visited = mutableSetOf<Url>()
    var next = entryUrl
    repeat(20) {
        context.ensureActive()
        check(visited.add(next)) { "包子漫画章节分页链接循环" }
        val page = fetch(next)
        context.ensureActive()
        if (page.url != next) check(visited.add(page.url)) { "包子漫画章节分页链接循环" }
        check(page.url.baoziChapterRef() == chapter) { "包子漫画章节链接不匹配" }
        val part = parseBaoziReaderPart(page.html, page.url, chapter)
        images += part.images
        context.ensureActive()
        next = part.next ?: return images.toList()
    }
    error("包子漫画章节分页超过读取限制")
}
