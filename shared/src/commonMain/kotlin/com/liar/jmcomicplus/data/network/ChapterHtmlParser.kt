package com.liar.jmcomicplus.data.network

data class ChapterImages(
    val urls: List<String>,

    val scrambleId: Int,
    val speed: String,
) {
    fun needsUnscramble(photoId: Int): Boolean = photoId > scrambleId
}

object ChapterHtmlParser {

    const val SCRAMBLE_ID_FALLBACK = 220980

    private val imagesArrayRegex = Regex("""images\s*:\s*\[([\s\S]*?)\]""")

    private val quotedStringRegex = Regex("""['"]([^'"]*)['"]""")

    fun parse(html: String): ChapterImages? {
        val resultJson = extractAssignedObject(html, "result") ?: return null
        val configJson = extractAssignedObject(html, "config") ?: return null

        val images = extractImageFileNames(resultJson)
        if (images.isEmpty()) return null

        val imgHost = extractConfigValue(configJson, "imghost") ?: return null
        val jmId = extractConfigValue(configJson, "jmid") ?: return null
        val cache = extractConfigValue(configJson, "cache") ?: return null

        val scrambleId = findAssignedInt(html, "scramble_id") ?: SCRAMBLE_ID_FALLBACK
        val speed = findAssignedString(html, "speed").orEmpty()

        val urls = images.map { "${imgHost.trimEnd('/')}/media/photos/$jmId/$it$cache" }
        return ChapterImages(urls = urls, scrambleId = scrambleId, speed = speed)
    }

    /** 诊断解析失败的具体原因，返回 null 表示无异常。 */
    fun diagnose(html: String): String? {
        if (html.isBlank()) return "章节页面返回为空"
        if (html.length < 200) return "章节页面内容异常（${html.length} 字节）"
        val resultJson = extractAssignedObject(html, "result")
            ?: return "章节页面缺少 result 数据（可能被反爬拦截）"
        val images = extractImageFileNames(resultJson)
        if (images.isEmpty()) return "章节图片列表为空（相册可能已下架）"
        val configJson = extractAssignedObject(html, "config")
            ?: return "章节页面缺少 config 数据"
        if (extractConfigValue(configJson, "imghost") == null) return "章节页面缺少图片服务器地址（imghost）"
        if (extractConfigValue(configJson, "jmid") == null) return "章节页面缺少图片目录（jmid）"
        return null
    }

    private fun extractImageFileNames(resultJson: String): List<String> {
        val arrayMatch = imagesArrayRegex.find(resultJson) ?: return emptyList()
        return quotedStringRegex.findAll(arrayMatch.groupValues[1])
            .mapNotNull { match -> match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() } }
            .toList()
    }

    private fun extractConfigValue(configJson: String, key: String): String? {
        val regex = Regex("""["']?${Regex.escape(key)}["']?\s*:\s*['"]([^'"]*)['"]""")
        return regex.find(configJson)?.groupValues?.getOrNull(1)
    }

    private fun extractAssignedObject(html: String, name: String): String? {
        val assignment = assignmentRegex(name).find(html) ?: return null
        val start = html.indexOf('{', assignment.range.last + 1).takeIf { it >= 0 } ?: return null

        var depth = 0
        var inString: Char? = null
        var escaping = false
        for (index in start until html.length) {
            val char = html[index]
            if (inString != null) {
                if (escaping) {
                    escaping = false
                } else if (char == '\\') {
                    escaping = true
                } else if (char == inString) {
                    inString = null
                }
                continue
            }
            when (char) {
                '\'', '"' -> inString = char
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return html.substring(start, index + 1)
                }
            }
        }
        return null
    }

    private fun findAssignedInt(html: String, name: String): Int? =
        Regex("""(?:^|[^\w$])(?:const|let|var)\s+${Regex.escape(name)}\b\s*=\s*(\d+)\s*;?""")
            .find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()

    private fun findAssignedString(html: String, name: String): String? =
        Regex("""(?:^|[^\w$])(?:const|let|var)\s+${Regex.escape(name)}\b\s*=\s*['"]([^'"]*)['"]\s*;?""")
            .find(html)?.groupValues?.getOrNull(1)

    private fun assignmentRegex(name: String): Regex =
        Regex("""(?:^|[^\w$])(?:const|let|var)\s+${Regex.escape(name)}\b\s*=""")
}
