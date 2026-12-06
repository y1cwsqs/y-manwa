package com.liar.jmcomicplus.data.update

object AtomFeedParser {

    fun parseLatestRelease(feed: String): ReleaseInfo? {
        val entryStart = feed.indexOf(ENTRY_OPEN)
        val entryEnd = feed.indexOf(ENTRY_CLOSE, startIndex = entryStart)
        if (entryStart < 0 || entryEnd < 0) return null
        val entry = feed.substring(entryStart, entryEnd)

        val tag = tagText(entry, "title")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return ReleaseInfo(
            tag = tag,
            notes = tagText(entry, "content").orEmpty().htmlToPlainText(),
            publishedAt = tagText(entry, "updated").orEmpty(),
            releaseUrl = alternateLinkHref(entry) ?: UpdateConstants.releaseHtmlUrl(tag),
            apkUrl = UpdateConstants.downloadUrl(tag),
        )
    }

    private fun tagText(entry: String, tag: String): String? {
        val contentStart = entry.indexOf("<$tag")
        if (contentStart < 0) return null
        val contentBegin = entry.indexOf('>', contentStart) + 1
        val contentEnd = entry.indexOf("</$tag>", contentBegin)
        if (contentBegin <= 0 || contentEnd < 0) return null
        return entry.substring(contentBegin, contentEnd)
    }

    private fun alternateLinkHref(entry: String): String? {
        var searchFrom = 0
        while (true) {
            val linkStart = entry.indexOf("<link", startIndex = searchFrom)
            if (linkStart < 0) return null
            val linkEnd = entry.indexOf('>', linkStart)
            if (linkEnd < 0) return null
            val attrs = entry.substring(linkStart, linkEnd)
            if (attrs.contains(ALTERNATE_MARKER)) {
                val href = HREF_PATTERN.find(attrs)?.groupValues?.get(1)
                if (href != null) return href
            }
            searchFrom = linkStart + 1
        }
    }

    private fun String.htmlToPlainText(): String =
        decodeXmlEntities()
            .replace(TAG_PATTERN, "")
            .replace(LINE_TRAILING_SPACES_PATTERN, "\n")
            .replace(BLANK_LINE_PATTERN, "\n\n")
            .trim()

    private fun String.decodeXmlEntities(): String {
        var result = this
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")

        result = DECIMAL_ENTITY_PATTERN.replace(result) { match ->
            match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: match.value
        }
        result = HEX_ENTITY_PATTERN.replace(result) { match ->
            match.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: match.value
        }
        return result.replace("&amp;", "&")
    }

    private const val ENTRY_OPEN = "<entry>"
    private const val ENTRY_CLOSE = "</entry>"
    private const val ALTERNATE_MARKER = "rel=\"alternate\""
    private val HREF_PATTERN = Regex("""href\s*=\s*"([^"]*)""")
    private val TAG_PATTERN = Regex("<[^>]+>")
    private val LINE_TRAILING_SPACES_PATTERN = Regex("[ \t]+\n")
    private val BLANK_LINE_PATTERN = Regex("\n{2,}")
    private val DECIMAL_ENTITY_PATTERN = Regex("""&#(\d+);""")
    private val HEX_ENTITY_PATTERN = Regex("&#[xX]([0-9a-fA-F]+);")
}
