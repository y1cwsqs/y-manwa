package com.liar.jmcomicplus.data.network.baozi

import io.ktor.http.Url

internal data class BaoziCard(val slug: String, val title: String, val cover: String)
internal data class BaoziListing(val cards: List<BaoziCard>, val hasMore: Boolean)
internal data class BaoziChapterLink(val chapter: BaoziChapterRef, val title: String, val entryUrl: Url)
internal data class BaoziDetail(
    val title: String,
    val authors: List<String>,
    val description: String,
    val tags: List<String>,
    val cover: String,
    val chapters: List<BaoziChapterLink>,
)
internal data class BaoziReaderPart(val images: List<String>, val next: Url?)

private val emptySearch = Regex("""(?:沒有找到|没有找到|未找到|找不到|無搜尋結果|无搜索结果|暫無相關|暂无相关)""")
private const val CLASSIFY_PAGE_SIZE = 36

internal fun parseBaoziListing(html: String, address: Url, page: Int): BaoziListing {
    val doc = BaoziHtml(html)
    val cardElements = doc.tags.filter { it.isClass("comics-card") && it.name == "div" }
    val cards = cardElements.mapNotNull { card ->
        val items = doc.inside(card)
        val poster = items.firstOrNull { it.isClass("comics-card__poster") } ?: return@mapNotNull null
        val slug = poster["href"]?.let { baoziPageUrl(it, address) }?.baoziComicSlug() ?: return@mapNotNull null
        val title = items.firstOrNull { it.isClass("comics-card__title") }?.let(doc::text)
            ?.takeIf { it.isNotBlank() && "{{" !in it } ?: return@mapNotNull null
        val cover = items.firstNotNullOfOrNull { it.image(address) }.orEmpty()
        BaoziCard(slug, title, cover)
    }.distinctBy(BaoziCard::slug)
    val search = address.baoziPath == "/search"
    val recognizedEmpty = search && doc.tags.any { it.name == "form" && it.isClass("search-form") } &&
        emptySearch.containsMatchIn(doc.visibleText())
    check(cards.isNotEmpty() || recognizedEmpty) { "未识别包子漫画的公开列表内容" }
    val next = address.baoziPath == "/classify" && page < Int.MAX_VALUE && cards.isNotEmpty() && (
        cards.size >= CLASSIFY_PAGE_SIZE || doc.tags.any { tag ->
            tag.name == "a" && tag["href"]?.let { href ->
                val target = baoziPageUrl(href, address)
                target?.baoziPath == "/classify" && target.parameters["page"]?.toIntOrNull() == page + 1
            } == true
        })
    return BaoziListing(cards, next)
}

internal fun parseBaoziDetail(html: String, address: Url, slug: String): BaoziDetail {
    val doc = BaoziHtml(html)
    val title = doc.firstClassText("comics-detail__title")?.takeIf(String::isNotBlank)
        ?: error("未识别包子漫画的公开作品详情")
    val cover = doc.tags.firstNotNullOfOrNull { tag ->
        if (tag.name == "meta" && (tag["property"] ?: tag["name"]) in setOf("og:image", "og:image:secure_url")) {
            tag["content"]?.let { baoziImageUrl(it, address) }?.toString()
        } else if (tag.isClass("comics-detail__poster")) {
            tag.image(address) ?: doc.inside(tag).firstNotNullOfOrNull { it.image(address) }
        } else null
    }.orEmpty()
    val chapters = doc.tags.asSequence().filter { tag ->
        tag.name == "a" && tag.isClass("comics-chapters__item") &&
            listOf("locked", "paid", "disabled").none(tag::isClass) && tag["aria-disabled"] != "true"
    }.mapNotNull { link ->
        val entryUrl = link["href"]?.let { baoziPageUrl(it, address) } ?: return@mapNotNull null
        val ref = entryUrl.baoziChapterRef()?.takeIf { it.slug == slug } ?: return@mapNotNull null
        val chapterTitle = doc.text(link).ifBlank { "第${ref.slot + 1}话" }
        BaoziChapterLink(ref, chapterTitle, entryUrl)
    }.distinctBy { it.chapter }.sortedWith(compareBy({ it.chapter.section }, { it.chapter.slot })).toList()
    check(chapters.isNotEmpty()) { "包子漫画官网未提供可公开读取的章节" }
    val tags = doc.tags.filter { it.isClass("tag-list") }.flatMap { list ->
        doc.inside(list).filter { it.isClass("tag") }.map(doc::text)
    }.filter(String::isNotBlank).distinct()
    return BaoziDetail(
        title = title,
        authors = doc.firstClassText("comics-detail__author").orEmpty().split(',', '，')
            .map(String::trim).filter(String::isNotBlank),
        description = doc.firstClassText("comics-detail__desc").orEmpty(),
        tags = tags,
        cover = cover,
        chapters = chapters,
    )
}

private val chapterImageId = Regex("""chapter-img-\d+(?:-\d+)*""")
private val nextPartText = setOf("下一页", "下一頁", "下页", "下頁")

internal fun parseBaoziReaderPart(html: String, address: Url, chapter: BaoziChapterRef): BaoziReaderPart {
    val doc = BaoziHtml(html)
    val images = doc.tags.filter { chapterImageId.matches(it["id"].orEmpty()) }
        .mapNotNull { it.image(address, chapter = true) }.distinct()
    check(images.isNotEmpty()) { "包子漫画未在公开网页提供该章节的正文图片" }

    val next = doc.tags.asSequence().filter { it.name == "a" && doc.text(it) in nextPartText }
        .mapNotNull { it["href"]?.let { href -> baoziPageUrl(href, address) } }
        .firstOrNull { it != address && it.baoziChapterRef() == chapter }
    return BaoziReaderPart(images, next)
}

private fun BaoziTag.image(address: Url, chapter: Boolean = false): String? {
    if (name != "img" && name != "amp-img") return null
    return sequenceOf(this["data-src"], this["src"]).filterNotNull()
        .firstNotNullOfOrNull { baoziImageUrl(it, address, chapter)?.toString() }
}

private val ignoredHtml = Regex("""<!--.*?-->|<(script|style|template)\b[^>]*>.*?</\1\s*>""", htmlOptions)
private val tagPattern = Regex("""<(/?)([a-z][\w:-]*)(?=[\s/>])((?:"[^"]*"|'[^']*'|[^"'<>]++)*+)>""", htmlOptions)
private val attrPattern = Regex("""(?:^|\s)([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""")
private val entities = Regex("""&(#(?:[0-9]+|[xX][0-9a-fA-F]+)|[a-zA-Z]+);""")
private val whitespace = Regex("\\s+")
private val voidTags = setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr")
private val htmlOptions get() = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)

/** Bounded, inert extraction of server-rendered elements; never runs scripts or reads templates. */
private class BaoziHtml(html: String) {
    private val source = ignoredHtml.replace(html, " ")
    val tags = buildList {
        val open = mutableListOf<BaoziTag>()
        for (match in tagPattern.findAll(source)) {
            val name = match.groupValues[2].lowercase()
            if (match.groupValues[1].isEmpty()) {
                val fields = match.groupValues[3]
                val tag = BaoziTag(name, fields, size, match.range.last + 1)
                add(tag)
                if (name !in voidTags && open.size < 128 && !fields.trimEnd().endsWith('/')) open += tag
            } else {
                val position = open.indexOfLast { it.name == name }
                if (position >= 0) while (open.lastIndex >= position) {
                    val tag = open.removeAt(open.lastIndex)
                    tag.endsBefore = match.range.first
                    tag.lastChild = lastIndex
                }
            }
        }
    }

    fun inside(tag: BaoziTag): List<BaoziTag> = if (tag.lastChild > tag.index) {
        tags.subList(tag.index + 1, tag.lastChild + 1)
    } else emptyList()

    fun text(tag: BaoziTag): String = plainText(source.substring(tag.start, tag.endsBefore))
    fun visibleText(): String = plainText(source)
    fun firstClassText(name: String): String? = tags.firstOrNull { it.isClass(name) }?.let(::text)
}

private class BaoziTag(val name: String, fields: String, val index: Int, val start: Int) {
    var endsBefore = start
    var lastChild = index
    private val attrs by lazy(LazyThreadSafetyMode.NONE) {
        attrPattern.findAll(fields).associate { match ->
            match.groupValues[1].lowercase() to (match.groups[2] ?: match.groups[3] ?: match.groups[4])!!.value
        }
    }
    private val classes by lazy(LazyThreadSafetyMode.NONE) { this["class"].orEmpty().split(whitespace) }
    operator fun get(key: String): String? = attrs[key]?.let(::unescape)
    fun isClass(name: String): Boolean = name in classes
}

private fun plainText(value: String): String = unescape(tagPattern.replace(value, ""))
    .replace('\u00a0', ' ').replace(whitespace, " ").trim()

private fun unescape(value: String): String = entities.replace(value) { match ->
    val item = match.groupValues[1]
    when (item.lowercase()) {
        "amp" -> "&"
        "lt" -> "<"
        "gt" -> ">"
        "quot" -> "\""
        "apos" -> "'"
        "nbsp" -> " "
        else -> if (item.startsWith('#')) {
            val codePoint = (if (item.startsWith("#x", ignoreCase = true)) item.substring(2).toIntOrNull(16)
            else item.substring(1).toIntOrNull()) ?: return@replace match.value
            when (codePoint) {
                in 1..0xd7ff, in 0xe000..0xffff -> codePoint.toChar().toString()
                in 0x10000..0x10ffff -> {
                    val point = codePoint - 0x10000
                    "${(0xd800 + (point shr 10)).toChar()}${(0xdc00 + (point and 0x3ff)).toChar()}"
                }
                else -> match.value
            }
        } else match.value
    }
}
