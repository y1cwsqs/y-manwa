package com.liar.jmcomicplus.data.network.manga18fx

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.JmComic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The native catalog path, with HTML loading supplied by the proxy-only API. */
internal class Manga18fxIndexedCatalog(
    driver: () -> SqlDriver,
    private val getHtml: suspend (String) -> String,
    private val rememberCategories: (List<Manga18fxCategory>) -> Unit = {},
) {
    private val refs by lazy { Manga18fxRefIndex(driver()) }
    private val indexWrites = Mutex()

    suspend fun toComics(cards: List<Manga18fxCard>): List<JmComic> {
        if (cards.isEmpty()) return emptyList()
        val uniqueCards = cards.distinctBy(Manga18fxCard::slug)
        val ids = writeIndex { comicIdsFor(uniqueCards.map(Manga18fxCard::slug)) }
        return uniqueCards.zip(ids) { card, id -> JmComic(id = id, name = card.title, coverUrl = card.cover) }
    }

    suspend fun loadDetail(comicId: Int): JmComic {
        val slug = withContext(Dispatchers.IO) { refs.comicSlugFor(comicId) }
            ?: error("Manga18FX 作品尚未建立本地索引，请从列表或搜索重新进入")
        val html = getHtml("$MANGA18FX_BASE/manga/$slug")
        rememberCategories(parseManga18fxDetailCategories(html))
        val name = Regex("""<title>\s*(?:Read\s+)?([^-<]+?)\s*-""")
            .find(html)?.groupValues?.getOrNull(1)?.let(::unescapeManga18fxHtml)
            ?: slug.replace('-', ' ')
        val cover = Regex("""<img[^>]+(?:data-src|src)="(https?://[^"]*?/webtoon/[^"]+\.(?:jpg|jpeg|png|webp))"""")
            .find(html)?.groupValues?.getOrNull(1)

        val regex = Regex("""href="/manga/${Regex.escape(slug)}/chapter-(\d+)"""")
        val numbers = regex.findAll(html).mapNotNull { it.groupValues[1].toIntOrNull() }.distinct().sorted().toList()
        val chapters = if (numbers.isEmpty()) emptyList() else {
            val ids = writeIndex { chapterIdsFor(slug, numbers) }
            numbers.zip(ids) { num, id -> ComicChapter(id = id, title = "Chapter $num", sort = num) }
        }
        return JmComic(
            id = comicId,
            name = name.trim(),
            coverUrl = cover.orEmpty(),
            chapters = chapters,
            description = "",
        )
    }

    suspend fun loadChapterImages(chapterId: Long): List<String> {
        val (slug, number) = withContext(Dispatchers.IO) { refs.chapterRefFor(chapterId) }
            ?: error("Manga18FX 章节尚未建立本地索引，请重新打开作品详情")
        val html = getHtml("$MANGA18FX_BASE/manga/$slug/chapter-$number")
        return parseManga18fxChapterImages(html).also { check(it.isNotEmpty()) { "该章节没有解析到图片" } }
    }

    private suspend fun <T> writeIndex(block: Manga18fxRefIndex.() -> T): T = withContext(Dispatchers.IO) {
        indexWrites.withLock { refs.block() }
    }
}
