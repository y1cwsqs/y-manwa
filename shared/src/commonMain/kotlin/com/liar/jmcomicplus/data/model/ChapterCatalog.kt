package com.liar.jmcomicplus.data.model

private val chapterNumber = Regex(
    """^\s*(?:第\s*|(?:chapter|ch\.?)\s*)?(\d+(?:\.\d+)?)(?=\s|[话話章回：:、]|$)""",
    RegexOption.IGNORE_CASE,
)

/** Display order only. Keep the source order of special chapters; never sort by transport IDs. */
internal fun List<ComicChapter>.inCatalogOrder(descending: Boolean): List<ComicChapter> {
    val sourceDescending = monotonicDescending(mapNotNull { it.sort.takeIf { sort -> sort > 0 }?.toDouble() })
        ?: monotonicDescending(mapNotNull { chapterNumber.find(it.title)?.groupValues?.get(1)?.toDoubleOrNull() })
        ?: false
    return if (descending == sourceDescending) this else asReversed()
}

private fun monotonicDescending(numbers: List<Double>): Boolean? {
    var rising = false
    var falling = false
    for (index in 1..numbers.lastIndex) {
        rising = rising || numbers[index] > numbers[index - 1]
        falling = falling || numbers[index] < numbers[index - 1]
        if (rising && falling) return null
    }
    return if (rising || falling) falling else null
}
