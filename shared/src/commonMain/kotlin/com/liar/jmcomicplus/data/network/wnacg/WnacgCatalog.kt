package com.liar.jmcomicplus.data.network.wnacg

internal val wnacgDoujinCategories = listOf(5, 1, 12, 16, 2, 37, 22, 23, 24, 3)
internal val wnacgVolumeCategories = listOf(6, 9, 13, 17)
internal val wnacgShortCategories = listOf(7, 10, 14, 18)
internal val wnacgPublicCategories = (wnacgDoujinCategories + wnacgVolumeCategories + wnacgShortCategories).toSet()
internal val wnacgRankPeriods = listOf("day", "week", "month", "year")

internal fun wnacgCatalogPath(page: Int, tag: String, sort: String): String? {
    if (page < 1) return null
    if (tag == "home") return "/".takeIf { page == 1 }
    val period = sort.removePrefix("rank-")
    if (sort.startsWith("rank-") && period in wnacgRankPeriods) {
        val category = tag.toIntOrNull()?.takeIf { it in wnacgPublicCategories }
        if (tag.isNotEmpty() && category == null) return null
        if (page == 1 && period == "week" && category == null) return "/albums-favorite_ranking.html"
        val pagePart = if (page > 1) "-page-$page" else ""
        val categoryPart = category?.let { "-cate-$it" }.orEmpty()
        return "/albums-favorite_ranking$pagePart-type-$period$categoryPart.html"
    }
    if (tag.isEmpty()) return if (page == 1) "/albums.html" else "/albums-index-page-$page.html"
    val category = tag.toIntOrNull()?.takeIf { it in wnacgPublicCategories } ?: return null
    return wnacgCategoryPage(category, page)
}
