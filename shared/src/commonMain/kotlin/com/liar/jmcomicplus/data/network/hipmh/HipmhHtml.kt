package com.liar.jmcomicplus.data.network.hipmh

import io.ktor.http.Url

internal data class HipmhWorkDetail(
    val title: String,
    val cover: String,
    val description: String,
    val authors: List<String>,
    val tags: List<String>,
)

internal fun parseHipmhFrontPage(html: String, url: Url, page: Int): HipmhList {
    val body = ignored.replace(html, " ")
    val cards = anchors.findAll(body).mapNotNull { anchor ->
        val attrs = properties(anchor.groupValues[1])
        if ("manga-card-link" !in attrs["class"].orEmpty().split(whitespace)) return@mapNotNull null
        val work = attrs["href"]?.let { hipmhPageWorkKey(it, url) } ?: return@mapNotNull null
        val title = attrs["aria-label"]?.trim()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        val picture = tags(anchor.groupValues[2], "img").firstNotNullOfOrNull { props ->
            props["src"]?.let(::hipmhCover)?.toString()
        }
        HipmhCard(work, title, picture.orEmpty())
    }.distinctBy(HipmhCard::workKey).toList()
    check(cards.isNotEmpty()) { "未识别嬉皮漫画的公开首页或榜单" }
    val more = url.encodedPath in setOf("/weekly", "/popularity") && page < HIPMH_MAX_LIST_PAGE &&
        tags(body, "a").any { attrs ->
            val next = attrs["href"]?.let { hipmhResolve(it, url) } ?: return@any false
            next.host == url.host && next.encodedPath == url.encodedPath && next.parameters.names() == setOf("page") &&
                next.parameters.getAll("page") == listOf((page + 1).toString())
        }
    return HipmhList(cards, more)
}

internal fun parseHipmhWork(html: String, url: Url, workKey: String): HipmhWorkDetail {
    val body = ignored.replace(html, " ")
    val config = tags(body, "div").firstOrNull { it["id"] == "chapters-config" }
    check(config?.get("data-mid") == workKey) { "嬉皮漫画返回了不同作品或未公开详情" }
    val work = tags(body, "div").firstOrNull { it["data-manga-path"]?.let { href -> hipmhPageWorkKey(href, url) } == workKey }
        ?: error("未识别嬉皮漫画的公开作品详情")
    val title = work["data-manga-title"]?.trim()?.takeIf(String::isNotBlank) ?: error("嬉皮漫画缺少作品标题")
    val description = tags(body, "meta").firstOrNull { it["property"] == "og:description" }?.get("content").orEmpty()
    val cover = work["data-cover-url"]?.let(::hipmhCover)?.toString().orEmpty()
    val authors = mutableListOf<String>()
    val genres = mutableListOf<String>()
    for (anchor in tags(body, "a")) {
        val name = anchor["title"]?.trim()?.takeIf(String::isNotBlank) ?: continue
        val href = anchor["href"].orEmpty()
        when {
            href.startsWith("/author/") -> authors += name
            href.startsWith("/genre/") || href.startsWith("/tag/") -> genres += name
        }
    }
    return HipmhWorkDetail(title, cover, description, authors.distinct(), genres.distinct())
}

private val options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
private val ignored = Regex("""<!--.*?-->|<(script|style|template)\b[^>]*>.*?</\1\s*>""", options)
private const val ATTRS = """((?:"[^"]*"|'[^']*'|[^"'<>]++)*+)"""
private val anchors = Regex("""<a(?=[\s/>])$ATTRS>(.*?)</a\s*>""", options)
private val attributes = Regex("""(?:^|\s)([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""")
private val whitespace = Regex("\\s+")
private val entity = Regex("""&(#(?:[0-9]{1,8}|[xX][0-9a-fA-F]{1,7})|amp|quot|apos|lt|gt|nbsp);""")
private val tagPatterns = listOf("a", "div", "img", "meta").associateWith { name ->
    Regex("""<$name(?=[\s/>])$ATTRS>""", options)
}

private fun tags(html: String, name: String): Sequence<Map<String, String>> =
    tagPatterns.getValue(name).findAll(html).map { properties(it.groupValues[1]) }

private fun properties(text: String): Map<String, String> = attributes.findAll(text).associate { match ->
    match.groupValues[1].lowercase() to unescape((match.groups[2] ?: match.groups[3] ?: match.groups[4])!!.value)
}

private fun unescape(text: String): String = entity.replace(text) { match ->
    val value = match.groupValues[1]
    when (value) {
        "amp" -> "&"
        "quot" -> "\""
        "apos" -> "'"
        "lt" -> "<"
        "gt" -> ">"
        "nbsp" -> " "
        else -> {
            val hex = value.startsWith("#x", ignoreCase = true)
            val number = value.substring(if (hex) 2 else 1).toIntOrNull(if (hex) 16 else 10)
                ?: return@replace match.value
            when (number) {
                in 1..0xd7ff, in 0xe000..0xffff -> number.toChar().toString()
                in 0x10000..0x10ffff -> {
                    val offset = number - 0x10000
                    "${(0xd800 + (offset shr 10)).toChar()}${(0xdc00 + (offset and 1023)).toChar()}"
                }
                else -> match.value
            }
        }
    }
}
