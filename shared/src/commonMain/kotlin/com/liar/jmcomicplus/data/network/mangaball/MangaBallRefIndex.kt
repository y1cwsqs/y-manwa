package com.liar.jmcomicplus.data.network.mangaball

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.local.db.FindMangaBallRef

private const val ID_OFFSET = 700_000_000L
private const val ID_LIMIT = 99_999_999L
private const val COMIC = 0L
private const val CHAPTER = 1L

internal fun isMangaBallId(id: Long): Boolean = id in (-ID_OFFSET - ID_LIMIT)..(-ID_OFFSET - 1)

/** Both directions are persistent, including the title ID needed to verify chapter responses. */
internal class MangaBallRefIndex(driver: SqlDriver) {
    private val queries = AppDatabase(driver).mangaBallRefsQueries

    fun comicIdsFor(ids: List<String>, checkCancelled: () -> Unit = {}): List<Int> = queries.transactionWithResult {
        ids.map { id ->
            checkCancelled()
            require(isMangaBallRemoteId(id))
            localId(COMIC, id, "").toInt()
        }
    }

    fun chapterIdsFor(refs: List<MangaBallChapterRef>, checkCancelled: () -> Unit = {}): List<Long> = queries.transactionWithResult {
        refs.map { ref ->
            checkCancelled()
            localId(CHAPTER, ref.remoteId, ref.titleId)
        }
    }

    fun comicFor(id: Int): String? = find(COMIC, id.toLong())?.remoteId?.takeIf(::isMangaBallRemoteId)

    fun chapterFor(id: Long): MangaBallChapterRef? {
        val stored = find(CHAPTER, id) ?: return null
        if (!isMangaBallRemoteId(stored.remoteId) || !isMangaBallRemoteId(stored.parentRef)) return null
        return MangaBallChapterRef(stored.remoteId, stored.parentRef)
    }

    private fun localId(kind: Long, remote: String, parent: String): Long {
        val row = queries.findMangaBallId(kind, remote, parent).executeAsOneOrNull() ?: run {
            queries.putMangaBallRef(kind, remote, parent)
            queries.findMangaBallId(kind, remote, parent).executeAsOneOrNull() ?: error("MangaBall 本地索引空间不足")
        }
        return -ID_OFFSET - row
    }

    private fun find(kind: Long, id: Long): FindMangaBallRef? = if (isMangaBallId(id)) {
        queries.findMangaBallRef(kind, -id - ID_OFFSET).executeAsOneOrNull()
    } else null
}
