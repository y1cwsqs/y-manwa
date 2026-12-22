package com.liar.jmcomicplus.data.network.baozi

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.local.db.FindBaoziRef
import io.ktor.http.Url

private const val ID_OFFSET = 500_000_000L
private const val ID_LIMIT = 99_999_999L
private const val COMIC = 0L
private const val CHAPTER = 1L

internal fun isBaoziId(id: Long): Boolean = id in (-ID_OFFSET - ID_LIMIT)..(-ID_OFFSET - 1)

/** SQLite owns both directions of the mapping. A chapter ID cannot overlap a work ID. */
internal class BaoziRefIndex(driver: SqlDriver) {
    private val queries = AppDatabase(driver).baoziRefsQueries

    fun comicIdsFor(slugs: List<String>): List<Int> = assign(COMIC, slugs.map {
        require(isBaoziSlug(it))
        it to null
    }).map(Long::toInt)

    fun chapterIdsFor(chapters: List<BaoziChapterLink>): List<Long> = assign(CHAPTER, chapters.map { link ->
        require(link.entryUrl.baoziChapterRef() == link.chapter)
        link.chapter.key to link.entryUrl.toString()
    })

    fun comicSlugFor(id: Int): String? = find(COMIC, id.toLong())?.ref?.takeIf(::isBaoziSlug)

    fun chapterFor(id: Long): Pair<BaoziChapterRef, Url>? {
        val stored = find(CHAPTER, id) ?: return null
        val chapter = BaoziChapterRef.fromKey(stored.ref) ?: return null
        val url = stored.entryUrl?.let { baoziPageUrl(it) }?.takeIf { it.baoziChapterRef() == chapter } ?: return null
        return chapter to url
    }

    private fun assign(kind: Long, refs: List<Pair<String, String?>>): List<Long> {
        if (refs.isEmpty()) return emptyList()
        return queries.transactionWithResult {
            refs.map { (ref, entry) ->
                val existing = queries.findBaoziId(kind, ref).executeAsOneOrNull()
                val id = existing ?: run {
                    queries.putBaoziRef(kind, ref, entry)
                    queries.findBaoziId(kind, ref).executeAsOneOrNull() ?: error("包子漫画本地索引空间不足")
                }
                if (entry != null && existing != null) queries.updateBaoziChapterEntry(entry, id, entry)
                -ID_OFFSET - id
            }
        }
    }

    private fun find(kind: Long, id: Long): FindBaoziRef? = if (isBaoziId(id)) {
        queries.findBaoziRef(kind, -id - ID_OFFSET).executeAsOneOrNull()
    } else null
}
