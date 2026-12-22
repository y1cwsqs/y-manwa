package com.liar.jmcomicplus.data.network.mangaball

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal const val MANGABALL_MAX_IMAGES = 2_000
private const val MAX_CHAPTERS = 40_000

internal data class MangaBallCard(val remoteId: String, val title: String, val coverUrl: String)
internal data class MangaBallListing(val cards: List<MangaBallCard>, val hasMore: Boolean)
internal data class MangaBallDetail(
    val card: MangaBallCard,
    val authors: List<String>,
    val description: String,
    val tags: List<String>,
)

internal data class MangaBallChapterRef(val remoteId: String, val titleId: String) {
    init { require(isMangaBallRemoteId(remoteId) && isMangaBallRemoteId(titleId)) }
}

internal data class MangaBallChapter(val ref: MangaBallChapterRef, val label: String)

internal fun parseMangaBallListing(body: String, requestedPage: Int): MangaBallListing {
    val root = publicResponse(body)
    val data = root.array("data") ?: incompleteResponse()
    val pagination = root.obj("pagination") ?: incompleteResponse()
    val page = pagination.number("page") ?: incompleteResponse()
    val total = pagination.number("total_pages") ?: incompleteResponse()
    check(page == requestedPage && total >= 0 && data.size <= MANGABALL_PAGE_SIZE) { "MangaBall 列表分页响应无效" }
    val cards = data.mapNotNull { (it as? JsonObject)?.card() }.distinctBy(MangaBallCard::remoteId)
    check(data.isEmpty() || cards.isNotEmpty()) { "MangaBall 列表中没有可识别的作品" }
    return MangaBallListing(cards, data.isNotEmpty() && page < total)
}

internal fun parseMangaBallDetail(body: String, titleId: String): MangaBallDetail {
    val data = publicResponse(body).obj("data") ?: incompleteResponse()
    val card = data.card() ?: incompleteResponse()
    check(card.remoteId == titleId) { "MangaBall 返回了其他作品的详情" }
    return MangaBallDetail(
        card = card,
        authors = data.names("author"),
        description = data.array("description").orEmpty().mapNotNull(JsonElement::textValue).joinToString("\n\n"),
        tags = data.names("tags"),
    )
}

internal fun parseMangaBallChapters(body: String, titleId: String, checkCancelled: () -> Unit = {}): List<MangaBallChapter> {
    val items = publicResponse(body).array("data") ?: incompleteResponse()
    check(items.size <= MAX_CHAPTERS) { "MangaBall 章节目录超过应用的大小限制" }
    val chapters = items.mapNotNull { item ->
        checkCancelled()
        val entry = item as? JsonObject ?: return@mapNotNull null
        if (entry.text("title_id") != titleId || entry.text("status") != "published") return@mapNotNull null
        val id = entry.text("id")?.takeIf(::isMangaBallRemoteId) ?: return@mapNotNull null
        val language = entry.text("lang").orEmpty().lowercase()
        val languageName = when (language) {
            "cn", "zh", "zh-cn", "zh-sg" -> "中文"
            "zh-tw", "zh-hk", "zh-mo" -> "繁体中文"
            "en" -> "英语"
            "ja", "jp" -> "日语"
            "ko", "kr" -> "韩语"
            else -> language
        }
        val group = entry.obj("group")?.text("name") ?: entry.text("group_name")
        val numberText = entry["number"].numberValue()
        val volume = entry["volume"].numberValue()?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val label = buildString {
            if (volume > 0.0) append("卷 ", entry["volume"].numberValue()?.removeSuffix(".0"), " · ")
            append(entry.text("name") ?: numberText?.let { "第${it.removeSuffix(".0")}话" } ?: "未命名章节")
            val edition = listOfNotNull(languageName.takeIf(String::isNotBlank), group).joinToString(" · ")
            if (edition.isNotEmpty()) append(" [", edition, "]")
        }
        RankedChapter(MangaBallChapter(MangaBallChapterRef(id, titleId), label), language, volume, numberText?.toDoubleOrNull())
    }.distinctBy { it.chapter.ref.remoteId }

    // Keep independent published releases, grouped by language to avoid alternating translations in the reader.
    return chapters.sortedWith(compareBy<RankedChapter>(
        { if (it.language == "cn" || it.language == "zh" || it.language.startsWith("zh-")) 0 else if (it.language == "en") 1 else 2 },
        { it.language }, { it.volume }, { it.number ?: Double.MAX_VALUE },
    )).map(RankedChapter::chapter)
}

internal fun parseMangaBallPages(body: String, ref: MangaBallChapterRef, checkCancelled: () -> Unit = {}): List<String> {
    val chapter = publicResponse(body).obj("data")?.obj("chapter") ?: incompleteResponse()
    check(chapter.text("id") == ref.remoteId && chapter.text("title_id") == ref.titleId) {
        "MangaBall 返回了其他章节的图片"
    }
    val pages = chapter.array("pages") ?: incompleteResponse()
    check(pages.isNotEmpty() && pages.size <= MANGABALL_MAX_IMAGES) { "MangaBall 未提供公开图片或图片数量超过限制" }
    // One response is the entire chapter. Do not treat prev_chapter/next_chapter as pagination.
    val ordered = LinkedHashMap<String, String>()
    for (item in pages) {
        checkCancelled()
        val url = item.textValue()?.let(::mangaBallImageUrl)?.takeIf { it.isMangaBallChapterImage(ref.titleId) }
            ?: error("MangaBall 章节中有不受支持的图片地址")
        if (url.encodedPath !in ordered) ordered[url.encodedPath] = url.toString()
    }
    return ordered.values.toList()
}

private data class RankedChapter(val chapter: MangaBallChapter, val language: String, val volume: Double, val number: Double?)

private fun publicResponse(body: String): JsonObject {
    val root = Json.parseToJsonElement(body) as? JsonObject ?: incompleteResponse()
    check(root.text("status") == "success" && ("code" !in root || root.number("code") == 200)) {
        "MangaBall 未返回成功的公开响应"
    }
    return root
}

private fun incompleteResponse(): Nothing = error("MangaBall 返回的数据不完整")
private fun JsonObject.obj(key: String) = this[key] as? JsonObject
private fun JsonObject.array(key: String) = this[key] as? JsonArray
private fun JsonObject.text(key: String) = this[key]?.textValue()
private fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
private fun JsonElement.textValue(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }
    ?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)

private fun JsonElement?.numberValue(): String? = (this as? JsonPrimitive)?.contentOrNull?.takeIf {
    it.length <= 20 && it.toDoubleOrNull()?.let { n -> n.isFinite() && n in -1e9..1e9 } == true
}

private fun JsonObject.names(key: String): List<String> = array(key).orEmpty()
    .mapNotNull { (it as? JsonObject)?.text("name") }.distinct()

private fun JsonObject.card(): MangaBallCard? {
    val id = text("id")?.takeIf(::isMangaBallRemoteId) ?: return null
    val name = text("name") ?: return null
    val image = obj("image")
    val own = image?.obj("cover")?.text("path")?.let { mangaBallOwnCover(it, id) }
    val cover = own ?: sequenceOf("file", "cdn_mangadex", "cdn_mangaupdate", "cdn_mangaupdates")
        .mapNotNull { image?.text(it)?.let(::mangaBallImageUrl) }
        .firstOrNull { !it.encodedPath.startsWith("/storage/") }
    return MangaBallCard(id, name, cover?.toString().orEmpty())
}
