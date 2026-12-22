package com.liar.jmcomicplus.ui.startup

import com.liar.jmcomicplus.proxy.ProxyNode

private val hiddenRegion = Regex(
    """🇯🇵|🇰🇷|🇰🇵|日本|[韓韩][國国]|南[韓韩]|北[韓韩]|朝[鮮鲜]|日[韓韩]|東京|东京|大阪|名古屋|福[岡冈]|埼玉|札幌|首[爾尔]|釜山|仁川|大邱|대한민국|한국|서울|부산|(?<![a-z])(?:jp|jpn|kr|kor|korea(?:n)?|japan(?:ese)?|tokyo|osaka|nagoya|fukuoka|seoul|busan|incheon)(?![a-z])""",
    RegexOption.IGNORE_CASE,
)
private val noticeWhitespace = Regex("""[\s\p{Zs}\u200b\ufeff]+""")
private val hiddenNotice = Regex("""(?:[防放]?[丟丢]失官[網网]|建[議议][:：]|感[覺觉]卡[頓顿])""")

/** Only change the startup presentation. Keep original node names for proxy selection. */
internal fun startupNodes(nodes: List<ProxyNode>, delays: Map<String, Int>): List<ProxyNode> = nodes
    .filterNot { node ->
        node.isGroup || hiddenRegion.containsMatchIn(node.name.toAsciiWidth()) ||
            hiddenNotice.containsMatchIn(noticeWhitespace.replace(node.name, ""))
    }
    .sortedBy { node ->
        val delay = delays[node.name]
        delay?.takeIf { it > 0 }?.toLong() ?: if (delay == null) Long.MAX_VALUE - 1 else Long.MAX_VALUE
    }

private fun String.toAsciiWidth(): String = map { char ->
    if (char in '\uff01'..'\uff5e') char - 0xfee0 else char
}.joinToString("")
