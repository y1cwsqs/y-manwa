package com.liar.jmcomicplus.data.repository

import androidx.compose.ui.graphics.ImageBitmap
import com.liar.jmcomicplus.data.local.SourceAccount
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.BookshelfGroup
import com.liar.jmcomicplus.data.model.BookshelfSortMode
import com.liar.jmcomicplus.data.model.CommentPage
import com.liar.jmcomicplus.data.model.DailyCheckInfo
import com.liar.jmcomicplus.data.model.FavoritePage
import com.liar.jmcomicplus.data.model.ComicCategories
import com.liar.jmcomicplus.data.model.ComicPage
import com.liar.jmcomicplus.data.model.HomeCategory
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.ReadingProgress
import com.liar.jmcomicplus.data.model.SearchDiscovery
import com.liar.jmcomicplus.data.model.SearchResult
import com.liar.jmcomicplus.data.model.WeekData
import com.liar.jmcomicplus.data.model.WatchHistoryPage
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ChapterImages
import kotlinx.coroutines.flow.StateFlow

interface ComicRepository {
    val settings: StateFlow<AppSettings>

    val favoritesVersion: StateFlow<Int>

    val bookshelfVersion: StateFlow<Int>

    val searchHistory: StateFlow<List<String>>

    suspend fun loadHome(): ApiResult<List<HomeCategory>>

    fun loadHomeCache(): List<HomeCategory>?

    fun saveHomeCache(categories: List<HomeCategory>)

    suspend fun loadSchedule(): ApiResult<WeekData>

    suspend fun loadMonthSchedule(): ApiResult<WeekData>

    suspend fun loadScheduleComics(
        categoryId: String,
        typeId: String,
        page: Int,
    ): ApiResult<ComicPage>

    suspend fun loadMonthComics(
        categoryId: String,
        typeId: String,
        page: Int,
    ): ApiResult<ComicPage>

    suspend fun loadComicDetail(id: Int): ApiResult<JmComic>

    suspend fun loadCategories(): ApiResult<ComicCategories>

    suspend fun loadCategoryComics(
        categoryId: String,
        order: String,
        page: Int,
    ): ApiResult<ComicPage>

    suspend fun loadFavorites(page: Int = 1): ApiResult<FavoritePage>

    suspend fun loadWatchHistory(page: Int = 1): ApiResult<WatchHistoryPage>

    suspend fun loadDailyCheckInfo(): ApiResult<DailyCheckInfo>

    suspend fun checkIn(dailyId: Int): ApiResult<String>

    fun loadLocalFavorites(sourceId: String): List<JmComic>

    fun isLocalFavorite(comicId: Int): Boolean

    suspend fun refreshBookshelfFavorites(): ApiResult<Unit>

    fun loadBookshelfGroups(): List<BookshelfGroup>

    fun createBookshelfGroup(
        name: String,
        sortMode: BookshelfSortMode,
        sortReversed: Boolean = false,
    ): Long?

    fun updateBookshelfGroup(
        id: Long,
        name: String,
        sortMode: BookshelfSortMode,
        sortReversed: Boolean = false,
    ): Boolean

    fun deleteBookshelfGroup(id: Long)

    fun bookshelfEntries(groupId: Long, sortMode: BookshelfSortMode, sortReversed: Boolean = false): List<JmComic>

    fun bookshelfReadAtMap(): Map<Int, Long>

    fun bookshelfPreviousUpdateAt(comicId: Int): Long

    fun recordBookshelfUpdateAt(comic: JmComic)

    fun bookshelfGroupIdsOfComic(comicId: Int): Set<Long>

    fun addComicsToGroups(comics: List<JmComic>, groupIds: Set<Long>)

    fun applyComicGroupSelection(comic: JmComic, wantFavorite: Boolean, groupIds: Set<Long>)

    fun removeBookshelfComics(comics: List<JmComic>)

    fun recordComicRead(comicId: Int)

    fun saveReadingProgress(comicId: Int, chapterId: Long, pageIndex: Int)

    fun loadLatestReadingProgress(comicId: Int): ReadingProgress?

    fun loadChapterProgress(comicId: Int, chapterId: Long): Int?

    fun readChapterIds(comicId: Int): Set<Long>

    fun recordLocalWatchHistory(comic: JmComic)

    fun loadLocalWatchHistory(): List<JmComic>

    /** 本地阅读历史版本号：每次写入 +1，历史页据此自动刷新。 */
    val historyVersion: StateFlow<Int>

    fun removeLocalWatchHistory(comicIds: Set<Int>)

    fun clearLocalWatchHistory()

    /** 各内容源在 App 内的登录态列表(漫蛙/MangaBall/Hanime1 等)。 */
    val sourceAccounts: StateFlow<List<SourceAccount>>

    fun sourceAccount(source: String): SourceAccount?

    fun saveSourceAccount(source: String, username: String, credential: String)

    fun clearSourceAccount(source: String)

    suspend fun autoCheckInIfNeeded(): Boolean

    fun searchDiscovery(): SearchDiscovery

    suspend fun loadChapterImages(chapterId: Long): ApiResult<ChapterImages>

    suspend fun decodeChapterImage(
        url: String,
        photoId: Int,
        scrambleId: Int,
        needsUnscramble: Boolean,
    ): ApiResult<ImageBitmap>

    suspend fun fetchImageBytes(url: String): ByteArray

    suspend fun decodeChapterBytes(
        bytes: ByteArray,
        photoId: Int,
        scrambleId: Int,
        fileName: String,
        needsUnscramble: Boolean,
    ): ApiResult<ImageBitmap>

    suspend fun loadChapterImagesOrThrow(chapterId: Long): ChapterImages?

    suspend fun searchComics(
        page: Int,
        query: String,
        order: String,
        category: Int = 0,
        type: String = "photos",
    ): ApiResult<SearchResult>

    suspend fun loadComments(comicId: Int, page: Int): ApiResult<CommentPage>

    suspend fun postComment(comicId: Int, content: String, replyCommentId: Int? = null): ApiResult<Unit>

    suspend fun toggleLike(id: Int): ApiResult<Unit>

    suspend fun login(username: String, password: String): ApiResult<Unit>

    fun logout()

    fun updateSettings(transform: (AppSettings) -> AppSettings)

    fun setApiBaseUrl(url: String)

    fun setImageSource(source: String)

    fun effectiveImageHost(): String

    fun addSearchHistory(query: String)

    fun clearSearchHistory()

    companion object {
        const val SEARCH_HISTORY_LIMIT = 10
    }
}
