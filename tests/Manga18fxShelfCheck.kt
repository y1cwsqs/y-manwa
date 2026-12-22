package com.liar.jmcomicplus.data.network.manga18fx

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.liar.jmcomicplus.data.local.LocalFavoriteStore
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.network.nicecat.NiceCatIds
import java.nio.file.Files
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking

private const val FIRST_SLUG = "fixture-1899"
private const val SAVED_SLUG = "fixture-3004"
// These synthetic works (and the two later chapters of SAVED_SLUG) collide under the old FNV IDs.
private const val FIRST_COMIC_ID = -2_799_418
private const val SAVED_COMIC_ID = -2_999_418
private const val FIRST_CHAPTER_ID = -2_832_441L
private const val SAVED_CHAPTER_ID = -2_932_441L
private const val OLD_UNINDEXED_ID = -2_000_007

private fun listingCard(slug: String) = """<a href="/manga/$slug" title="Fixture $slug"><img src="/webtoon/$slug.jpg"></a>"""

private fun fixtureCatalog(driver: SqlDriver, requests: MutableList<String>) = Manga18fxIndexedCatalog(
    driver = { driver },
    getHtml = { url ->
        requests += url
        when (url) {
            "$MANGA18FX_BASE/manga/$SAVED_SLUG" -> """
                <title>Read Saved fixture - Manga18FX</title>
                <a href="/manga/$SAVED_SLUG/chapter-3300">3300</a>
                <a href="/manga/$SAVED_SLUG/chapter-1795">1795</a>
                <a href="/manga/$SAVED_SLUG/chapter-3300">3300 duplicate</a>
                <a href="/manga/$SAVED_SLUG/chapter-2">2</a>
            """.trimIndent()
            "$MANGA18FX_BASE/manga/$SAVED_SLUG/chapter-3300" -> """
                <img data-src="/chapters/fixture/page.webp">
            """.trimIndent()
            else -> error("Unexpected fixture URL: $url")
        }
    },
)

/** Real generated queries + a closed and reopened SQLite file; synthetic HTML only, never a real HTTP client. */
fun main() = runBlocking {
    val file = Files.createTempFile("ycomic-manga18fx-shelf-", ".db")
    val jdbc = "jdbc:sqlite:${file.toAbsolutePath()}"
    val cards = parseManga18fxCards(listingCard(FIRST_SLUG) + listingCard(SAVED_SLUG))
    try {
        JdbcSqliteDriver(jdbc).use { driver ->
            AppDatabase.Schema.create(driver)
            check(AppDatabase.Schema.version >= 8L)
            // Reconstruct v7 by removing only the new table before seeding existing rows.
            driver.execute(null, "DROP TABLE manga18fx_ref", 0)
            val before = LocalFavoriteStore(driver)
            before.change(JmComic(OLD_UNINDEXED_ID, "Pre-update hash-only favorite"), true, null)
            val niceCat = NiceCatIds(driver)
            val niceCatId = niceCat.comicIdFor("unrelated-old-fixture")
            AppDatabase.Schema.migrate(driver, 7L, 8L)
            check(before.contains(OLD_UNINDEXED_ID, null))
            check(niceCat.webIdFor(niceCatId) == "unrelated-old-fixture")

            val requests = mutableListOf<String>()
            val catalog = fixtureCatalog(driver, requests)
            val listed = catalog.toComics(cards)
            check(listed.map { it.id } == listOf(FIRST_COMIC_ID, SAVED_COMIC_ID))
            check(requests.isEmpty())
            check(listed.all { ComicSources.keyForComicId(it.id) == ComicSources.MANGA18FX })
            before.change(listed.last(), true, null)
            val detail = catalog.loadDetail(SAVED_COMIC_ID)
            check(detail.chapters.map { it.sort } == listOf(2, 1795, 3300))
            check(detail.chapters.map { it.id } == listOf(-2_633_547L, FIRST_CHAPTER_ID, SAVED_CHAPTER_ID))
            check(ComicSources.forChapterId(SAVED_CHAPTER_ID) === Manga18fxApi)

            val refs = Manga18fxRefIndex(driver)
            check(refs.comicIdsFor(listOf("Example.Series_2%20Name")).single() == -2_529_065)
            check(refs.comicSlugFor(-2_529_065) == "Example.Series_2%20Name")
            // The comic and chapter namespaces can keep the same legacy numeric ID independently.
            check(refs.comicIdsFor(listOf("namespace-2193", "separate-fixture")).first() == -2_477_902)
            check(refs.chapterIdsFor("separate-fixture", listOf(380)).single() == -2_477_902L)
            check(refs.comicSlugFor(-2_477_902) == "namespace-2193")
            check(refs.chapterRefFor(-2_477_902L) == Manga18fxChapterRef("separate-fixture", 380))
            check(refs.comicSlugFor(42) == null && refs.chapterRefFor(Long.MIN_VALUE) == null)
            check(runCatching { refs.comicIdsFor(listOf("../not-a-slug")) }.isFailure)
        }

        JdbcSqliteDriver(jdbc).use { reopened ->
            val requests = mutableListOf<String>()
            val catalog = fixtureCatalog(reopened, requests)
            val saved = LocalFavoriteStore(reopened).load(null, ComicSources.MANGA18FX).associateBy(JmComic::id)
            check(saved.keys == setOf(SAVED_COMIC_ID, OLD_UNINDEXED_ID))
            check(runCatching { catalog.loadDetail(checkNotNull(saved[OLD_UNINDEXED_ID]).id) }.isFailure)
            check(runCatching { catalog.loadChapterImages(-2_000_007L) }.isFailure)
            check(requests.isEmpty()) // No reverse reference: no guessing and no request.

            // Reader can resolve an already indexed chapter before any list or detail is fetched.
            check(catalog.loadChapterImages(SAVED_CHAPTER_ID) == listOf("$MANGA18FX_BASE/chapters/fixture/page.webp"))
            val detail = catalog.loadDetail(checkNotNull(saved[SAVED_COMIC_ID]).id)
            check(detail.id == SAVED_COMIC_ID && detail.name == "Saved fixture")
            check(detail.chapters.map { it.id } == listOf(-2_633_547L, FIRST_CHAPTER_ID, SAVED_CHAPTER_ID))
            check(requests == listOf("$MANGA18FX_BASE/manga/$SAVED_SLUG/chapter-3300", "$MANGA18FX_BASE/manga/$SAVED_SLUG"))

            val newCard = Manga18fxCard("concurrent-fixture", "Concurrent fixture", "")
            coroutineScope {
                val left = async { catalog.toComics(cards + newCard) }
                val right = async { catalog.toComics(listOf(newCard) + cards.reversed()) }
                val first = left.await()
                val second = right.await()
                check(first.take(2).map { it.id } == listOf(FIRST_COMIC_ID, SAVED_COMIC_ID))
                check(second.drop(1).map { it.id } == listOf(SAVED_COMIC_ID, FIRST_COMIC_ID))
                check(first.last().id == second.first().id)
            }
            val refs = Manga18fxRefIndex(reopened)
            check(refs.comicSlugFor(FIRST_COMIC_ID) == FIRST_SLUG)
            check(refs.comicSlugFor(SAVED_COMIC_ID) == SAVED_SLUG)
            check(refs.chapterRefFor(FIRST_CHAPTER_ID) == Manga18fxChapterRef(SAVED_SLUG, 1795))
            check(refs.chapterRefFor(SAVED_CHAPTER_ID) == Manga18fxChapterRef(SAVED_SLUG, 3300))
        }

        println("Manga18FX reference migration, collision stability and cold bookshelf / reader checks passed")
    } finally {
        Files.deleteIfExists(file)
    }
}
