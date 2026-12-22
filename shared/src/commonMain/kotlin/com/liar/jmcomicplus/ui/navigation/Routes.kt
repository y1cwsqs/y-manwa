package com.liar.jmcomicplus.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.graphics.vector.ImageVector
import io.ktor.http.encodeURLParameter

object Routes {
    const val HOME = "home"
    const val BOOKSHELF = "bookshelf"
    const val SCHEDULE = "schedule"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val WALLPAPER = "wallpaper"
    const val LOGIN = "login"
    const val JM_REGISTER = "jm-register"
    const val MANWA_CATEGORY = "manwa-category"
    const val CATEGORY = "category"
    const val HISTORY = "history"
    const val FAVORITES = "favorites"
    const val DAILY_CHECK = "daily-check"
    const val ABOUT = "about"
    const val DOWNLOAD = "download"
    const val LICENSES = "licenses"
    const val UPDATE = "update"

    const val ARG_COMIC_ID = "comicId"
    const val ARG_CHAPTER_ID = "chapterId"
    const val ARG_GENRE = "genre"
    const val ARG_SOURCE_ID = "sourceId"
    const val ARG_QUERY = "query"
    const val ARG_OPEN_SEARCH = "openSearch"
    const val ARG_DOWNLOADED = "downloaded"

    const val SEARCH = "search?$ARG_QUERY={$ARG_QUERY}"
    const val SOURCE_BROWSE = "source-browse/{$ARG_SOURCE_ID}?$ARG_OPEN_SEARCH={$ARG_OPEN_SEARCH}&$ARG_QUERY={$ARG_QUERY}"
    const val DETAIL = "detail/{$ARG_COMIC_ID}"
    const val NICECAT_READER = "nicecat-reader/{$ARG_COMIC_ID}"
    const val NOYMANGA_READER = "noymanga-reader/{$ARG_COMIC_ID}"
    const val READER = "reader/{$ARG_COMIC_ID}/{$ARG_CHAPTER_ID}?$ARG_DOWNLOADED={$ARG_DOWNLOADED}"
    const val GROUP_EDITOR = "group-editor?groupId={groupId}"

    fun detail(comicId: Int): String = "detail/$comicId"
    fun niceCatReader(comicId: Int): String = "nicecat-reader/$comicId"
    fun noyMangaReader(comicId: Int): String = "noymanga-reader/$comicId"

    fun search(query: String? = null): String = withQuery("search", query)

    fun sourceBrowse(sourceId: String, openSearch: Boolean = false, query: String? = null): String {
        val base = "source-browse/$sourceId" + if (openSearch) "?$ARG_OPEN_SEARCH=true" else ""
        return withQuery(base, query)
    }

    private fun withQuery(route: String, query: String?): String = if (query == null) route else
        "$route${if ('?' in route) '&' else '?'}$ARG_QUERY=${query.encodeURLParameter()}"

    fun reader(comicId: Long, chapterId: Long, downloaded: Boolean = false): String =
        "reader/$comicId/$chapterId" + if (downloaded) "?$ARG_DOWNLOADED=true" else ""

    fun groupEditor(groupId: Long?): String = "group-editor?groupId=${groupId ?: -1L}"
}

enum class TopLevelDestination(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Home(Routes.HOME, Icons.Filled.Home, Icons.Outlined.Home),
    Bookshelf(Routes.BOOKSHELF, Icons.Filled.AutoStories, Icons.Outlined.AutoStories),
    Profile(Routes.PROFILE, Icons.Filled.Person, Icons.Outlined.Person),
}
