package com.liar.jmcomicplus.data.network.hipmh

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

internal data class HipmhCard(val workKey: String, val title: String, val cover: String)
internal data class HipmhList(val cards: List<HipmhCard>, val hasMore: Boolean)
internal data class HipmhChapter(val ref: HipmhChapterRef, val title: String)
internal data class HipmhChapterPage(val chapters: List<HipmhChapter>, val totalPages: Int)

internal fun parseHipmhCatalog(body: String, page: Int, format: HipmhListFormat): HipmhList {
    check(format != HipmhListFormat.HTML)
    val data = catalogData(body, acceptBareResult = format == HipmhListFormat.SEARCH)
    val paging = pagination(data, page)
    val keyField = if (format == HipmhListFormat.SEARCH) "id" else "mid"
    val rows = data.rows(if (format == HipmhListFormat.SEARCH) "data" else "items", 20)
    val cards = rows.mapNotNull { item ->
        val work = item.string(keyField)?.let(::hipmhWorkKey) ?: return@mapNotNull null
        val title = item.string("title")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        val cover = sequenceOf(item.string("vertical_image_url"), item.string("cover_image_url"))
            .filterNotNull().firstNotNullOfOrNull(::hipmhCover)
        HipmhCard(work, title, cover?.toString().orEmpty())
    }.distinctBy(HipmhCard::workKey)
    check(rows.isEmpty() || cards.isNotEmpty()) { "无法识别嬉皮漫画作品列表" }
    return HipmhList(cards, cards.isNotEmpty() && page < minOf(paging, HIPMH_MAX_LIST_PAGE))
}

internal fun parseHipmhChapterCatalog(body: String, workKey: String, page: Int): HipmhChapterPage {
    val data = catalogData(body)
    val totalPages = pagination(data, page)
    val rows = data.rows("items", HIPMH_CHAPTER_PAGE_SIZE)
    val chapters = rows.mapNotNull { item ->
        val hid = item.string("hid") ?: return@mapNotNull null
        val ref = HipmhChapterRef.parse(workKey, hid) ?: return@mapNotNull null
        val title = item.string("title")?.takeIf(String::isNotBlank)
            ?: item.primitive("chapter_number")?.contentOrNull?.let { "第${it}话" }
            ?: return@mapNotNull null
        HipmhChapter(ref, title)
    }.distinctBy(HipmhChapter::ref)
    check(rows.isEmpty() || chapters.isNotEmpty()) { "无法识别该作品的嬉皮漫画章节目录" }
    return HipmhChapterPage(chapters, totalPages)
}

internal suspend fun loadHipmhChapterCatalog(fetch: suspend (Int) -> HipmhChapterPage): List<HipmhChapter> {
    val chapters = linkedMapOf<HipmhChapterRef, HipmhChapter>()
    var page = 1
    while (page <= HIPMH_MAX_CHAPTER_PAGES) {
        currentCoroutineContext().ensureActive()
        val slice = fetch(page)
        check(slice.totalPages <= HIPMH_MAX_CHAPTER_PAGES) { "嬉皮漫画章节目录超出读取上限" }
        val before = chapters.size
        slice.chapters.forEach { chapter -> if (chapter.ref !in chapters) chapters[chapter.ref] = chapter }
        check(slice.chapters.isEmpty() || chapters.size > before) { "嬉皮漫画章节目录分页重复，无法继续读取" }
        if (page >= slice.totalPages) break
        check(slice.chapters.isNotEmpty()) { "嬉皮漫画章节目录分页不完整，无法继续读取" }
        page++
    }
    check(chapters.isNotEmpty()) { "嬉皮漫画暂无公开章节目录" }
    return chapters.values.toList()
}

private fun catalogData(body: String, acceptBareResult: Boolean = false): JsonObject {
    val root = try {
        Json.parseToJsonElement(body) as? JsonObject ?: error("无法识别嬉皮漫画数据格式")
    } catch (_: IllegalArgumentException) {
        error("无法识别嬉皮漫画数据格式")
    }
    if (acceptBareResult && root["code"] == null && root["total"] != null) return root
    check(root.primitive("code")?.intOrNull == 200) { "嬉皮漫画未返回公开目录" }
    return root["data"] as? JsonObject ?: error("嬉皮漫画目录数据为空")
}

private fun pagination(data: JsonObject, requestedPage: Int): Int {
    check(data.primitive("page")?.intOrNull == requestedPage) { "嬉皮漫画返回了不同的目录页码" }
    return data.primitive("total_pages")?.intOrNull?.takeIf { it >= 0 }
        ?: error("嬉皮漫画缺少目录分页信息")
}

private fun JsonObject.rows(name: String, limit: Int): List<JsonObject> {
    val entries = this[name] as? JsonArray ?: error("无法识别嬉皮漫画目录条目")
    check(entries.size <= limit) { "嬉皮漫画目录条目超出读取上限" }
    return entries.mapNotNull { it as? JsonObject }.also {
        check(entries.isEmpty() || it.isNotEmpty()) { "无法识别嬉皮漫画目录条目" }
    }
}

private fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
private fun JsonObject.string(key: String): String? = primitive(key)?.takeIf { it.isString }?.contentOrNull?.trim()
