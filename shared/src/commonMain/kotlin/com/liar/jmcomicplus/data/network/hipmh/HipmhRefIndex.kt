package com.liar.jmcomicplus.data.network.hipmh

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.local.db.FindHipmhRef

private const val ID_OFFSET = 600_000_000L
private const val ID_LIMIT = 99_999_999L
private const val WORK = 0L
private const val CHAPTER = 1L

internal fun isHipmhId(id: Long): Boolean = id in (-ID_OFFSET - ID_LIMIT)..(-ID_OFFSET - 1)

/** Work and chapter rows share one local ID sequence so their IDs cannot collide. */
internal class HipmhRefIndex(driver: SqlDriver) {
    private val queries = AppDatabase(driver).hipmhRefsQueries

    fun workIdsFor(keys: List<String>): List<Int> = assign(WORK, keys.map {
        require(isHipmhMid(it))
        it to ""
    }).map(Long::toInt)

    fun chapterIdsFor(refs: List<HipmhChapterRef>): List<Long> = assign(CHAPTER, refs.map { it.hid to it.workKey })

    fun workKeyFor(id: Int): String? = find(WORK, id.toLong())?.ref?.takeIf(::isHipmhMid)

    fun chapterFor(id: Long): HipmhChapterRef? = find(CHAPTER, id)?.let { ref -> HipmhChapterRef.parse(ref.parentRef, ref.ref) }

    private fun assign(kind: Long, refs: List<Pair<String, String>>): List<Long> {
        if (refs.isEmpty()) return emptyList()
        return queries.transactionWithResult {
            refs.map { (ref, parent) ->
                val id = queries.findHipmhId(kind, ref, parent).executeAsOneOrNull() ?: run {
                    queries.putHipmhRef(kind, ref, parent)
                    queries.findHipmhId(kind, ref, parent).executeAsOneOrNull() ?: error("嬉皮漫画本地索引空间不足")
                }
                -ID_OFFSET - id
            }
        }
    }

    private fun find(kind: Long, id: Long): FindHipmhRef? = if (isHipmhId(id)) {
        queries.findHipmhRef(kind, -id - ID_OFFSET).executeAsOneOrNull()
    } else null
}
