package com.liar.jmcomicplus.data.local

import app.cash.sqldelight.db.SqlDriver
import com.liar.jmcomicplus.data.local.db.AppDatabase
import com.liar.jmcomicplus.data.local.db.SelectAllEntries
import com.liar.jmcomicplus.data.model.BookshelfGroup
import com.liar.jmcomicplus.data.model.BookshelfSortMode
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class BookshelfStore(
    private val driver: SqlDriver,
) {
    private val queries = AppDatabase(driver).appDatabaseQueries
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun groups(): List<BookshelfGroup> = try {
        queries.selectGroupsAll().executeAsList().map { row ->
            BookshelfGroup(
                id = row.id,
                name = row.groupName,
                sortMode = BookshelfSortMode.entries
                    .firstOrNull { it.name == row.sortMode }
                    ?: BookshelfSortMode.UPDATED,
                sortReversed = row.sortReversed != 0L,
                createdAt = row.createdAt,
                updatedAt = row.updatedAt,
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun group(id: Long): BookshelfGroup? = groups().firstOrNull { it.id == id }

    fun createGroup(name: String, sortMode: BookshelfSortMode, sortReversed: Boolean = false): Long? = try {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        if (queries.groupNameExists(trimmed).executeAsOne() > 0) return null
        val now = currentEpochSeconds()
        queries.insertGroup(trimmed, sortMode.name, if (sortReversed) 1L else 0L, now, now)
        queries.selectGroupIdByName(trimmed).executeAsOneOrNull()
    } catch (e: Exception) {
        null
    }

    fun updateGroup(id: Long, name: String, sortMode: BookshelfSortMode, sortReversed: Boolean = false): Boolean = try {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        if (queries.groupNameExistsExcept(trimmed, id).executeAsOne() > 0) return false
        queries.updateGroup(trimmed, sortMode.name, if (sortReversed) 1L else 0L, currentEpochSeconds(), id)
        true
    } catch (e: Exception) {
        false
    }

    fun deleteGroup(id: Long) = try {
        queries.deleteMembersByGroup(id)
        queries.deleteGroup(id)
        cleanupOrphanEntries()
    } catch (e: Exception) {
        Unit
    }

    fun groupIdsOfComic(comicId: Int): Set<Long> = try {

        queries.selectGroupIdsByComic(comicId.toLong()).executeAsList().toSet()
    } catch (e: Exception) {
        emptySet()
    }

    fun comicIdsInGroup(groupId: Long): Set<Long> = try {
        queries.selectComicIdsByGroup(groupId).executeAsList().toSet()
    } catch (e: Exception) {
        emptySet()
    }

    fun entriesInGroup(
        groupId: Long,
        sortMode: BookshelfSortMode,
        sortReversed: Boolean = false,
    ): List<JmComic> = try {
        val memberIds = comicIdsInGroup(groupId)
        val base = queries.selectAllEntries().executeAsList()
            .map { it.toJmComic() }
            .filter { it.id.toLong() in memberIds }
            .sortedWith(bookshelfComparator(sortMode))
        if (sortReversed) base.asReversed() else base
    } catch (e: Exception) {
        emptyList()
    }

    fun readAtMap(): Map<Int, Long> = try {
        queries.selectAllEntries().executeAsList().associate { it.comicId.toInt() to it.lastReadAt }
    } catch (e: Exception) {
        emptyMap()
    }

    fun addComicsToGroups(comics: List<JmComic>, groupIds: Set<Long>) {
        if (comics.isEmpty() || groupIds.isEmpty()) return
        val validGroupIds = groupIds.intersect(groups().mapTo(HashSet()) { it.id })
        if (validGroupIds.isEmpty()) return
        val now = currentEpochSeconds()
        comics.distinctBy { it.id }.forEach { comic ->
            upsertEntry(comic, now)
            validGroupIds.forEach { groupId ->
                queries.insertMember(groupId, comic.id.toLong(), now)
            }
        }
    }

    fun setComicMembership(comic: JmComic, wanted: Set<Long>) {
        val validWanted = wanted.intersect(groups().mapTo(HashSet()) { it.id })
        val current = groupIdsOfComic(comic.id)
        val toAdd = validWanted - current
        val toRemove = current - validWanted
        if (toAdd.isNotEmpty()) {
            addComicsToGroups(listOf(comic), toAdd)
        }
        toRemove.forEach { groupId -> removeComicFromGroup(comic.id, groupId) }
    }

    fun removeComicFromGroup(comicId: Int, groupId: Long) = try {
        queries.deleteMember(groupId, comicId.toLong())
        cleanupOrphanEntries()
    } catch (e: Exception) {
        Unit
    }

    fun removeComicFromAllGroups(comicId: Int) = try {
        queries.deleteMembersByComic(comicId.toLong())
        queries.deleteEntry(comicId.toLong())
    } catch (e: Exception) {
        Unit
    }

    fun previousUpdateAtOf(comicId: Int): Long = try {
        queries.selectEntry(comicId.toLong()).executeAsOneOrNull()?.updateAt ?: 0L
    } catch (e: Exception) {
        0L
    }

    fun updateEntryUpdateAt(comic: JmComic) = try {
        queries.upsertEntry(
            comic.id.toLong(),
            comic.name,
            json.encodeToString(comic.authorList),
            comic.coverUrl,
            comic.updateAt,
            queries.selectEntry(comic.id.toLong()).executeAsOneOrNull()?.lastReadAt ?: 0L,
            queries.selectEntry(comic.id.toLong()).executeAsOneOrNull()?.addedAt
                ?: currentEpochSeconds(),
        )
    } catch (e: Exception) {
        Unit
    }

    fun recordRead(comicId: Int) = try {
        queries.updateEntryReadAt(currentEpochSeconds(), comicId.toLong())
    } catch (e: Exception) {
        Unit
    }

    private fun upsertEntry(comic: JmComic, now: Long) {
        queries.upsertEntry(
            comic.id.toLong(),
            comic.name,
            json.encodeToString(comic.authorList),
            comic.coverUrl,
            comic.updateAt,
            0L,
            now,
        )
    }

    private fun cleanupOrphanEntries() = try {

        val used = queries.selectAllMemberComicIds().executeAsList().toSet()
        queries.selectAllEntries().executeAsList().forEach { row ->
            if (row.comicId !in used) {
                queries.deleteEntry(row.comicId)
            }
        }
    } catch (e: Exception) {
        Unit
    }

    private fun bookshelfComparator(
        sortMode: BookshelfSortMode,
    ): Comparator<JmComic> = when (sortMode) {
        BookshelfSortMode.NAME -> compareBy<JmComic> { it.name.lowercase() }.thenBy { it.id }
        BookshelfSortMode.UPDATED -> compareByDescending<JmComic> { it.updateAt }
            .thenByDescending { it.addedAt }
            .thenBy { it.id }
        BookshelfSortMode.RECENTLY_READ -> compareByDescending<JmComic> {
            if (it.lastReadAt > 0) it.lastReadAt else Long.MIN_VALUE
        }.thenByDescending { it.addedAt }.thenBy { it.id }
    }
}

private fun SelectAllEntries.toJmComic(): JmComic = JmComic(
    id = comicId.toInt(),
    name = name,
    authorList = runCatching {
        Json { ignoreUnknownKeys = true }.decodeFromString<List<String>>(authorList)
    }.getOrDefault(emptyList()),
    coverUrl = coverUrl,
    isFavorite = true,
    updateAt = updateAt,
    addedAt = addedAt,
    lastReadAt = lastReadAt,
)
