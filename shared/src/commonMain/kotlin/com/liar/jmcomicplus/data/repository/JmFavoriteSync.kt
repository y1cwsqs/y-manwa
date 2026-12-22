package com.liar.jmcomicplus.data.repository

import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.FavoritePage
import com.liar.jmcomicplus.data.network.ApiResult

/** JM exposes a toggle, not a set operation. Read an explicit state before and after the write. */
internal suspend fun syncJmFavorite(
    desired: Boolean,
    isCurrent: () -> Boolean,
    readFavorite: suspend () -> ApiResult<Boolean>,
    toggleOnce: suspend () -> ApiResult<Unit>,
): ApiResult<Unit> {
    fun changed() = ApiResult.Error("账号或本地收藏已更改，请重新同步")
    if (!isCurrent()) return changed()
    val previous = when (val state = readFavorite()) {
        is ApiResult.Success -> state.data
        is ApiResult.Error -> return state
    }
    if (!isCurrent()) return changed()
    if (previous == desired) return ApiResult.Success(Unit)

    val toggle = toggleOnce()
    if (!isCurrent()) return changed()
    // A lost response can still mean the server applied the change; never repeat a blind toggle.
    val confirmed = readFavorite()
    if (!isCurrent()) return changed()
    if (confirmed is ApiResult.Success && confirmed.data == desired) return ApiResult.Success(Unit)
    return if (toggle is ApiResult.Error) toggle
    else ApiResult.Error("JM 尚未确认收藏变更，已保留本地记录")
}

/** Publish verified additions as pages arrive. Only a complete, internally consistent read can remove old entries. */
internal suspend fun fetchJmFavoriteSnapshot(
    isCurrent: () -> Boolean,
    onVerifiedPage: suspend (List<JmComic>) -> Unit = {},
    loadPage: suspend (Int) -> ApiResult<FavoritePage>,
): ApiResult<List<JmComic>> {
    val comics = linkedMapOf<Int, JmComic>()
    var expected: Int? = null
    var authoritative = true
    val incomplete = ApiResult.Error("禁漫收藏分页不完整，已显示读到的收藏并保留书架记录")
    val changed = ApiResult.Error("禁漫账号已切换，已停止同步")
    for (page in 1..200) {
        if (!isCurrent()) return changed
        val loadedPage = when (val loaded = loadPage(page)) {
            is ApiResult.Success -> loaded.data
            is ApiResult.Error -> return loaded
        }
        if (!isCurrent()) return changed
        val total = loadedPage.reportedTotal
        val rows = loadedPage.comics
        if (rows.any { it.id <= 0 || it.name.isBlank() }) return incomplete
        if (page == 1) expected = total
        if (total == null || total < 0 || total != expected || !loadedPage.completeRows) authoritative = false
        val additions = rows.filter { row ->
            if (row.id in comics) { authoritative = false; false }
            else { comics[row.id] = row; true }
        }
        if (additions.isNotEmpty()) onVerifiedPage(additions)
        if (!isCurrent()) return changed
        if (total != null && comics.size > total) authoritative = false
        if (authoritative && comics.size == total) return ApiResult.Success(comics.values.toList())
        if (additions.isEmpty()) return incomplete // Empty early page or the server repeated an entire page.
    }
    return incomplete
}
