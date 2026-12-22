package com.liar.jmcomicplus.ui.manwa

/** Only labels are translated; website search uses the original spelling and tag type. */
private val nhentaiTagTranslations = mapOf(
    "language:chinese" to "中文", "language:english" to "英文", "language:japanese" to "日文",
    "language:korean" to "韩文", "language:spanish" to "西班牙文", "language:thai" to "泰文",
    "language:russian" to "俄文", "language:french" to "法文", "language:indonesian" to "印尼文",
    "language:vietnamese" to "越南文", "language:translated" to "已翻译",
    "category:doujinshi" to "同人志", "category:manga" to "漫画", "category:artist cg" to "画师插画集",
    "category:game cg" to "游戏插画集", "category:western" to "欧美作品", "category:non-h" to "非成人向",
    "category:image set" to "图片集", "category:cosplay" to "角色扮演", "category:misc" to "其他",
    "full color" to "全彩", "colorized" to "上色版", "monochrome" to "黑白", "original" to "原创",
    "anthology" to "合集", "compilation" to "汇编", "rewrite" to "改写", "text cleaned" to "去字版",
    "story arc" to "系列故事", "multi-work series" to "多部曲", "uncensored" to "无码",
    "decensored" to "去码版", "femdom" to "女性主导", "gender bender" to "性别转换", "crossdressing" to "异性装扮",
    "romance" to "恋爱", "school life" to "校园", "fantasy" to "奇幻", "isekai" to "异世界",
    "sci-fi" to "科幻", "comedy" to "喜剧", "horror" to "恐怖", "sport" to "运动", "sports" to "体育",
    "cosplay" to "角色扮演", "harem" to "后宫", "netorare" to "NTR", "yuri" to "百合", "yaoi" to "耽美",
    "elf" to "精灵", "vampire" to "吸血鬼", "monster girl" to "魔物娘", "catgirl" to "猫娘",
    "kemonomimi" to "兽耳", "glasses" to "眼镜", "school uniform" to "校服", "swimsuit" to "泳装",
    "maid" to "女仆", "teacher" to "教师", "nurse" to "护士", "waitress" to "女招待", "office lady" to "办公室女性",
    "magical girl" to "魔法少女", "military" to "军旅", "gym" to "健身房",
)

internal fun nhentaiTagLabel(tag: String): String =
    nhentaiTagTranslations[tag.trim().lowercase()]
        ?: tag.removePrefix("language:").removePrefix("category:")

internal fun nhentaiTagQuery(tag: String): String {
    val type = tag.substringBefore(':').takeIf { it == "language" || it == "category" } ?: "tag"
    val name = if (type == "tag") tag else tag.substringAfter(':')
    return "$type:\"${name.replace("\\", "\\\\").replace("\"", "\\\"")}\""
}

private val chineseSearchTerms = nhentaiTagTranslations.entries.groupBy { it.value }

internal fun nhentaiNormalizeQuery(query: String): String =
    chineseSearchTerms[query.trim()]?.singleOrNull()?.key?.let(::nhentaiTagQuery) ?: query.trim()

private val exactNhentaiFilter = Regex("""^(tag|language|category):"([^"\\]+)"$""")

internal fun nhentaiQueryLabel(query: String): String {
    val match = exactNhentaiFilter.matchEntire(query) ?: return query
    val (type, term) = match.destructured
    return when (type) {
        "tag" -> nhentaiTagLabel(term)
        else -> nhentaiTagLabel("$type:$term")
    }
}
