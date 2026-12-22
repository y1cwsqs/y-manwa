package com.liar.jmcomicplus.data.network.manga18fx

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase

private const val COMIC = 0L
private const val CHAPTER = 1L
private const val NO_CHAPTER = -1L
private const val FIRST_ID = -2_000_000L
private const val LEGACY_BUCKETS = 900_000
private const val COLLISION_BUCKETS = 100_000
private val sourceIds = (FIRST_ID - (LEGACY_BUCKETS + COLLISION_BUCKETS - 1))..FIRST_ID

internal data class Manga18fxChapterRef(val slug: String, val number: Int)

/** Keeps both directions of each assignment in the device database; nothing for old hash-only rows can be inferred. */
internal class Manga18fxRefIndex(driver: SqlDriver) {
    private val queries = AppDatabase(driver).manga18fxRefsQueries

    fun comicIdsFor(slugs: List<String>): List<Int> {
        if (slugs.isEmpty()) return emptyList()
        return queries.transactionWithResult {
            slugs.map { slug ->
                require(isManga18fxSlug(slug))
                idFor(COMIC, slug, NO_CHAPTER, slug).toInt()
            }
        }
    }

    fun chapterIdsFor(slug: String, numbers: List<Int>): List<Long> {
        if (numbers.isEmpty()) return emptyList()
        require(isManga18fxSlug(slug))
        return queries.transactionWithResult {
            numbers.map { number ->
                require(number >= 0)
                idFor(CHAPTER, slug, number.toLong(), "$slug#$number")
            }
        }
    }

    fun comicSlugFor(id: Int): String? = refFor(COMIC, id.toLong())?.slug

    fun chapterRefFor(id: Long): Manga18fxChapterRef? = refFor(CHAPTER, id)?.let {
        Manga18fxChapterRef(it.slug, it.chapterNumber.toInt())
    }

    private fun refFor(kind: Long, id: Long) = if (id !in sourceIds) null else
        queries.findManga18fxRef(kind, id).executeAsOneOrNull()?.takeIf { isManga18fxSlug(it.slug) }

    // Checked and inserted in a single writer transaction. Both uniqueness constraints are enforced
    // by SQLite, and an occupied ID is never replaced, even on a simultaneous catalog refresh.
    private fun idFor(kind: Long, slug: String, number: Long, hashInput: String): Long {
        fun assigned() = queries.findManga18fxId(kind, slug, number).executeAsOneOrNull()
        fun claim(bucket: Int): Long? {
            queries.putManga18fxRef(kind, FIRST_ID - bucket, slug, number)
            return assigned()
        }

        assigned()?.let { return it }
        val preferred = ((fnv1a(hashInput).toLong() and 0x7fffffff) % LEGACY_BUCKETS).toInt()
        claim(preferred)?.let { return it }

        // Probe the formerly unused part of the routed ID range first, so another slug can still
        // claim its own historical hash. If it fills up, try the remaining range without eviction.
        val start = preferred % COLLISION_BUCKETS
        for (step in 0 until COLLISION_BUCKETS) {
            claim(LEGACY_BUCKETS + (start + step) % COLLISION_BUCKETS)?.let { return it }
        }
        for (step in 1 until LEGACY_BUCKETS) {
            claim((preferred + step) % LEGACY_BUCKETS)?.let { return it }
        }
        error("Manga18FX 本地索引空间不足")
    }

    private fun fnv1a(s: String): Int {
        var hash = -2128831035 // 0x811c9dc5
        for (c in s) {
            hash = (hash xor c.code) * 16777619
        }
        return hash
    }
}
