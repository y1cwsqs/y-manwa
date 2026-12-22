package com.liar.jmcomicplus.data.network

import com.liar.jmcomicplus.data.model.FavoritePage
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.dto.buildCoverUrl
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

internal fun jmFavoriteQuery(page: Int): Map<String, String> = mapOf(
    "page" to page.toString(), "folder_id" to "0", "o" to "mr",
)

/** Only decode fields used by the shelf. Optional category/description data must not break it. */
internal fun parseJmFavoritePage(data: JsonElement?, imageHost: String, accountId: Int): ApiResult<FavoritePage> {
    val payload = data as? JsonObject ?: return ApiResult.Error("禁漫返回了无法识别的收藏页面")
    // Folder ownership is optional on the wire; reject a definite mismatch before displaying or saving anything.
    val folders = payload["folder_list"] as? JsonArray
    if (folders.orEmpty().any { folder ->
        val owner = ((folder as? JsonObject)?.get("UID") as? JsonPrimitive)?.intOrNull
        owner != null && owner > 0 && owner != accountId
    }) return ApiResult.Error("禁漫返回了其他账号的收藏，请重新登录；本地收藏已保留")
    val rows = payload["list"] as? JsonArray ?: return ApiResult.Error("禁漫未返回收藏列表，请确认登录状态后重试")
    val total = (payload["total"] as? JsonPrimitive)?.intOrNull?.takeIf { it >= 0 }
    val comics = rows.mapNotNull { entry ->
        val row = entry as? JsonObject ?: return@mapNotNull null
        val id = (row["id"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 } ?: return@mapNotNull null
        val name = row["name"].favoriteText() ?: row["title"].favoriteText() ?: "JM$id"
        val authors = when (val author = row["author"]) {
            is JsonArray -> author.mapNotNull { it.favoriteText() }.distinct().take(32)
            else -> listOfNotNull(author.favoriteText())
        }
        JmComic(id = id, name = name, authorList = authors, isFavorite = true,
            coverUrl = buildCoverUrl(imageHost, id.toString()))
    }
    if (rows.isNotEmpty() && comics.isEmpty()) return ApiResult.Error("禁漫收藏编号格式异常，已保留书架记录")
    return ApiResult.Success(FavoritePage(
        comics = comics,
        total = total ?: comics.size,
        reportedTotal = total,
        completeRows = comics.size == rows.size,
    ))
}

private fun JsonElement?.favoriteText(): String? = (this as? JsonPrimitive)
    ?.takeIf { it !== JsonNull && it.isString }?.content?.trim()?.take(512)?.takeIf { it.isNotEmpty() }
