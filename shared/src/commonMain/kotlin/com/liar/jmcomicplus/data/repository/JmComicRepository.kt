package com.liar.jmcomicplus.data.repository

import androidx.compose.ui.graphics.ImageBitmap
import com.liar.jmcomicplus.data.local.AppSettingsStorage
import com.liar.jmcomicplus.data.local.BookshelfStore
import com.liar.jmcomicplus.data.local.HomeCacheStore
import com.liar.jmcomicplus.data.local.LocalFavoriteStore
import com.liar.jmcomicplus.data.local.LocalWatchHistoryStore
import com.liar.jmcomicplus.data.local.SourceAccount
import com.liar.jmcomicplus.data.local.SourceAccountStore
import com.liar.jmcomicplus.ui.bookshelf.ShelfCoverPrefetch
import com.liar.jmcomicplus.data.local.ReadingProgressStore
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.BookshelfGroup
import com.liar.jmcomicplus.data.model.BookshelfSortMode
import com.liar.jmcomicplus.data.model.CheckInRecord
import com.liar.jmcomicplus.data.model.CommentPage
import com.liar.jmcomicplus.data.model.DailyCheckInfo
import com.liar.jmcomicplus.data.model.FavoritePage
import com.liar.jmcomicplus.data.model.ComicCategories
import com.liar.jmcomicplus.data.model.ComicPage
import com.liar.jmcomicplus.data.model.HomeCategory
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.ReadingProgress
import com.liar.jmcomicplus.data.model.SearchDiscovery
import com.liar.jmcomicplus.data.model.UserProfile
import com.liar.jmcomicplus.data.model.currentLocalDate
import com.liar.jmcomicplus.data.model.SearchResult
import com.liar.jmcomicplus.data.model.WeekCategory
import com.liar.jmcomicplus.data.model.WeekData
import com.liar.jmcomicplus.data.model.WeekType
import com.liar.jmcomicplus.data.model.WatchHistoryPage
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ChapterImageDecoder
import com.liar.jmcomicplus.data.network.ChapterImages
import com.liar.jmcomicplus.data.network.JmApiClient
import com.liar.jmcomicplus.data.network.JmApiService
import com.liar.jmcomicplus.data.network.createDatabaseDriver
import com.liar.jmcomicplus.data.network.currentEpochSeconds
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.data.network.dto.toComment
import com.liar.jmcomicplus.data.network.dto.toComicCategories
import com.liar.jmcomicplus.data.network.dto.toJmComic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class JmComicRepository : ComicRepository {

    private val _settings = MutableStateFlow(AppSettings())
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _favoritesVersion = MutableStateFlow(0)
    override val favoritesVersion: StateFlow<Int> = _favoritesVersion.asStateFlow()

    private val _bookshelfVersion = MutableStateFlow(0)
    override val bookshelfVersion: StateFlow<Int> = _bookshelfVersion.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    override val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _historyVersion = MutableStateFlow(0)
    override val historyVersion: StateFlow<Int> = _historyVersion.asStateFlow()

    private val _sourceAccounts = MutableStateFlow<List<SourceAccount>>(emptyList())
    override val sourceAccounts: StateFlow<List<SourceAccount>> = _sourceAccounts.asStateFlow()

    private val databaseDriver = createDatabaseDriver()
    private val storage = AppSettingsStorage(databaseDriver)
    private val localFavoriteStore = LocalFavoriteStore(databaseDriver)
    private val bookshelfStore = BookshelfStore(databaseDriver)
    private val homeCacheStore = HomeCacheStore(databaseDriver)
    private val readingProgressStore = ReadingProgressStore(databaseDriver)
    private val localWatchHistoryStore = LocalWatchHistoryStore(databaseDriver)
    private val sourceAccountStore = SourceAccountStore(databaseDriver)
    private val apiClient = JmApiClient(
        baseUrlProvider = { _settings.value.apiBaseUrl },

        onCookiesChanged = { cookies -> storage.saveCookies(cookies) },
    )
    private val apiService = JmApiService(apiClient)
    private val chapterImageDecoder = ChapterImageDecoder(apiClient)

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {

        _settings.value = storage.load()
        migrateLegacyApiHost()
        migrateLegacySubscriptionUrl()
        _searchHistory.value = storage.loadSearchHistory()

        apiClient.restoreCookies(storage.loadCookies())

        _sourceAccounts.value = sourceAccountStore.loadAll()
        _sourceAccounts.value.forEach { applySourceSession(it.source, it.credential) }
    }

    /**
     * 旧版内置订阅链接已更换，升级后把持久化的旧默认链接自动迁移到新默认，
     * 避免代理继续用失效订阅。
     */
    private fun migrateLegacySubscriptionUrl() {
        val current = _settings.value
        val url = current.proxySubscriptionUrl.trim()
        // 只要持久化的订阅不等于当前默认，就迁移到默认（订阅不可自定义，统一走内置订阅）。
        if (url.isNotBlank() && url != com.liar.jmcomicplus.proxy.ProxyDefaults.SUBSCRIPTION_URL) {
            val migrated = current.copy(
                proxySubscriptionUrl = com.liar.jmcomicplus.proxy.ProxyDefaults.SUBSCRIPTION_URL,
            )
            _settings.value = migrated
            storage.save(migrated)
        }
    }

    /**
     * 旧版本把 API 分流域名写死为已失效域名（含 xxx 占位域名），
     * 升级后自动迁移到当前可用的默认分流，避免「服务器响应不是有效的 JSON」。
     */
    private fun migrateLegacyApiHost() {
        val current = _settings.value
        val host = current.apiBaseUrl.substringAfter("//").substringBefore("/").trim()
            .removePrefix("www.")
        val legacyHosts = setOf(
            "cdnhth.club",
            "cdnmhwscc.vip",
            "jmapiproxyxxx.vip",
            "cdnxxx-proxy.xyz",
            "jmeadpoolcdn.life",
        )
        if (host.isNotBlank() && host in legacyHosts) {
            val migrated = current.copy(
                apiBaseUrl = com.liar.jmcomicplus.data.network.JmApiConstants.DefaultApiHosts.first(),
            )
            _settings.value = migrated
            storage.save(migrated)
        }
    }

    private fun persist(transform: (AppSettings) -> AppSettings) {
        val newValue = transform(_settings.value)
        _settings.value = newValue
        storage.save(newValue)
    }

    private suspend fun <T> safeCall(block: suspend () -> ApiResult<T>): ApiResult<T> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Error(e.message ?: "网络错误")
    }

    override suspend fun loadHome(): ApiResult<List<HomeCategory>> = safeCall {
        refreshRemoteImageHost()
        val imageHost = effectiveImageHost()
        when (val result = apiService.getHomeSections()) {
            is ApiResult.Success -> {
                val categories = result.data
                    .filter { it.type != "library" && it.type != "novels" }
                    .mapNotNull { section ->
                        val comics = section.content.map { it.toJmComic(imageHost) }
                        if (comics.isEmpty()) {
                            null
                        } else {
                            HomeCategory(
                                id = section.id.ifBlank { section.type },
                                title = section.title.ifBlank { "推荐" },
                                comics = comics,
                            )
                        }
                    }
                ApiResult.Success(categories)
            }
            is ApiResult.Error -> result
        }
    }

    override fun loadHomeCache(): List<HomeCategory>? = homeCacheStore.load()

    override fun saveHomeCache(categories: List<HomeCategory>) {
        homeCacheStore.save(categories)
    }

    override suspend fun loadSchedule(): ApiResult<WeekData> = safeCall {
        when (val week = apiService.getWeekData()) {
            is ApiResult.Error -> week
            is ApiResult.Success -> ApiResult.Success(
                WeekData(
                    types = week.data.type.map { WeekType(id = it.id, title = it.title) },
                    categories = week.data.categories.map { category ->
                        WeekCategory(
                            id = category.id,
                            title = category.time.ifBlank { category.title }.ifBlank { "推荐" },
                        )
                    },
                )
            )
        }
    }

    override suspend fun loadMonthSchedule(): ApiResult<WeekData> = safeCall {
        when (val month = apiService.getMonthData()) {
            is ApiResult.Error -> month
            is ApiResult.Success -> ApiResult.Success(
                WeekData(
                    types = month.data.type.map { WeekType(id = it.id, title = it.title) },
                    categories = month.data.categories.map { category ->
                        WeekCategory(
                            id = category.id,
                            title = category.time.ifBlank { category.title }.ifBlank { "推荐" },
                        )
                    },
                )
            )
        }
    }

    override suspend fun loadScheduleComics(
        categoryId: String,
        typeId: String,
        page: Int,
    ): ApiResult<ComicPage> = safeCall {
        val imageHost = effectiveImageHost()
        when (val list = apiService.getWeekComics(page, categoryId, typeId)) {
            is ApiResult.Success -> ApiResult.Success(
                ComicPage(
                    comics = list.data.list.map { it.toJmComic(imageHost) },
                    total = list.data.total,
                )
            )
            is ApiResult.Error -> list
        }
    }

    override suspend fun loadMonthComics(
        categoryId: String,
        typeId: String,
        page: Int,
    ): ApiResult<ComicPage> = safeCall {
        val imageHost = effectiveImageHost()
        when (val list = apiService.getMonthComics(page, categoryId, typeId)) {
            is ApiResult.Success -> ApiResult.Success(
                ComicPage(
                    comics = list.data.list.map { it.toJmComic(imageHost) },
                    total = list.data.total,
                )
            )
            is ApiResult.Error -> list
        }
    }

    override suspend fun loadCategories(): ApiResult<ComicCategories> = safeCall {
        when (val result = apiService.getCategoryList()) {
            is ApiResult.Success -> ApiResult.Success(result.data.toComicCategories())
            is ApiResult.Error -> result
        }
    }

    override suspend fun loadCategoryComics(
        categoryId: String,
        order: String,
        page: Int,
    ): ApiResult<ComicPage> = safeCall {
        val imageHost = effectiveImageHost()
        when (val result = apiService.getComicFilterList(page, categoryId, order)) {
            is ApiResult.Success -> ApiResult.Success(
                ComicPage(
                    comics = result.data.content.map { it.toJmComic(imageHost) },
                    total = result.data.total.toIntOrNull() ?: 0,
                )
            )
            is ApiResult.Error -> result
        }
    }

    override suspend fun loadComicDetail(id: Int): ApiResult<JmComic> = safeCall {
        when (val result = apiService.getComicDetail(id)) {
            is ApiResult.Success -> {
                val comic = result.data.toJmComic(effectiveImageHost())

                val isLocalFavorite = try {
                    !_settings.value.isLoggedIn && localFavoriteStore.contains(id, localProfileKey())
                } catch (e: Exception) {
                    false
                }
                ApiResult.Success(if (isLocalFavorite) comic.copy(isFavorite = true) else comic)
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun loadFavorites(page: Int): ApiResult<FavoritePage> {
        if (!_settings.value.isLoggedIn) {
            return ApiResult.Error("请先登录")
        }
        return safeCall {
            when (val result = apiService.getFavorites(page)) {
                is ApiResult.Success -> {
                    ApiResult.Success(
                        FavoritePage(
                            comics = result.data.list.map { it.toJmComic(effectiveImageHost()) },
                            total = result.data.total,
                        ),
                    )
                }
                is ApiResult.Error -> result
            }
        }
    }

    override suspend fun loadWatchHistory(page: Int): ApiResult<WatchHistoryPage> {
        if (!_settings.value.isLoggedIn) return ApiResult.Error("请先登录")
        return safeCall {
            when (val result = apiService.getWatchHistory(page)) {
                is ApiResult.Success -> ApiResult.Success(
                    WatchHistoryPage(
                        comics = result.data.list.map { it.toJmComic(effectiveImageHost()) },
                        total = result.data.total,
                    ),
                )
                is ApiResult.Error -> result
            }
        }
    }

    override suspend fun loadDailyCheckInfo(): ApiResult<DailyCheckInfo> {
        val userId = _settings.value.userProfile?.id ?: return ApiResult.Error("请先登录")
        return safeCall {
            when (val result = apiService.getDailyCheckInfo(userId)) {
                is ApiResult.Success -> {
                    val dto = result.data
                    ApiResult.Success(
                        DailyCheckInfo(
                            dailyId = dto.daily_id,
                            eventName = dto.event_name,
                            threeDaysCoin = dto.three_days_coin.toIntOrNull() ?: 0,
                            threeDaysExperience = dto.three_days_exp.toIntOrNull() ?: 0,
                            sevenDaysCoin = dto.seven_days_coin.toIntOrNull() ?: 0,
                            sevenDaysExperience = dto.seven_days_exp.toIntOrNull() ?: 0,

                            currentProgress = dto.currentProgress
                                .filter { it.isDigit() }
                                .toIntOrNull()
                                ?.let { (it * 7 / 100).coerceIn(0, 7) }
                                ?: 0,
                            records = dto.record.flatten().map {
                                CheckInRecord(it.date, it.signed, it.bonus)
                            },
                        ),
                    )
                }
                is ApiResult.Error -> result
            }
        }
    }

    override suspend fun checkIn(dailyId: Int): ApiResult<String> {
        val userId = _settings.value.userProfile?.id ?: return ApiResult.Error("请先登录")
        return safeCall {
            when (val result = apiService.checkIn(userId, dailyId)) {
                is ApiResult.Success -> ApiResult.Success(result.data.msg.ifBlank { "签到成功" })
                is ApiResult.Error -> result
            }
        }
    }

    override fun loadLocalFavorites(): List<JmComic> =
        localFavoriteStore.load(localProfileKey())

    override fun toggleLocalFavorite(comic: JmComic) {
        val profileKey = localProfileKey()

        if (localFavoriteStore.contains(comic.id, profileKey)) {
            localFavoriteStore.remove(comic.id, profileKey)
        } else {
            localFavoriteStore.save(comic.copy(isFavorite = true), profileKey)
        }
        _favoritesVersion.update { it + 1 }
    }

    override fun loadBookshelfGroups(): List<BookshelfGroup> = bookshelfStore.groups()

    override fun createBookshelfGroup(
        name: String,
        sortMode: BookshelfSortMode,
        sortReversed: Boolean,
    ): Long? =
        bookshelfStore.createGroup(name, sortMode, sortReversed)?.also {
            _bookshelfVersion.update { it + 1 }
        }

    override fun updateBookshelfGroup(
        id: Long,
        name: String,
        sortMode: BookshelfSortMode,
        sortReversed: Boolean,
    ): Boolean {
        val updated = bookshelfStore.updateGroup(id, name, sortMode, sortReversed)
        if (updated) _bookshelfVersion.update { it + 1 }
        return updated
    }

    override fun deleteBookshelfGroup(id: Long) {
        bookshelfStore.deleteGroup(id)
        _bookshelfVersion.update { it + 1 }
    }

    override fun bookshelfEntries(
        groupId: Long,
        sortMode: BookshelfSortMode,
        sortReversed: Boolean,
    ): List<JmComic> = bookshelfStore.entriesInGroup(groupId, sortMode, sortReversed)

    override fun bookshelfReadAtMap(): Map<Int, Long> = bookshelfStore.readAtMap()

    override fun bookshelfPreviousUpdateAt(comicId: Int): Long =
        bookshelfStore.previousUpdateAtOf(comicId)

    override fun recordBookshelfUpdateAt(comic: JmComic) {
        bookshelfStore.updateEntryUpdateAt(comic)
    }

    override fun bookshelfGroupIdsOfComic(comicId: Int): Set<Long> =
        bookshelfStore.groupIdsOfComic(comicId)

    override fun addComicsToGroups(comics: List<JmComic>, groupIds: Set<Long>) {
        bookshelfStore.addComicsToGroups(comics, groupIds)
        _bookshelfVersion.update { it + 1 }
    }

    override fun applyComicGroupSelection(comic: JmComic, wantFavorite: Boolean, groupIds: Set<Long>) {
        val loggedIn = _settings.value.isLoggedIn
        val currentFavorite = if (loggedIn) {
            comic.isFavorite
        } else {
            localFavoriteStore.contains(comic.id, localProfileKey())
        }
        when {
            loggedIn && wantFavorite != currentFavorite -> {

                repositoryScope.launch {
                    toggleFavorite(comic.id)
                }
            }
            !loggedIn && wantFavorite -> {
                localFavoriteStore.save(comic.copy(isFavorite = true), localProfileKey())
                _favoritesVersion.update { it + 1 }
            }
            !loggedIn -> {
                localFavoriteStore.remove(comic.id, localProfileKey())
                _favoritesVersion.update { it + 1 }
            }
        }
        bookshelfStore.setComicMembership(comic, groupIds)
        if (!wantFavorite) {

            bookshelfStore.removeComicFromAllGroups(comic.id)
        }
        _bookshelfVersion.update { it + 1 }
    }

    override fun removeBookshelfComics(comics: List<JmComic>) {
        if (comics.isEmpty()) return
        val loggedIn = _settings.value.isLoggedIn
        comics.distinctBy { it.id }.forEach { comic ->
            if (loggedIn) {
                repositoryScope.launch { toggleFavorite(comic.id) }
            } else {
                localFavoriteStore.remove(comic.id, localProfileKey())
            }
            bookshelfStore.removeComicFromAllGroups(comic.id)
        }
        _favoritesVersion.update { it + 1 }
        _bookshelfVersion.update { it + 1 }
    }

    override fun recordComicRead(comicId: Int) {
        bookshelfStore.recordRead(comicId)
    }

    override fun saveReadingProgress(comicId: Int, chapterId: Long, pageIndex: Int) {
        readingProgressStore.save(comicId, chapterId, pageIndex)
    }

    override fun loadLatestReadingProgress(comicId: Int): ReadingProgress? =
        readingProgressStore.loadLatest(comicId)

    override fun loadChapterProgress(comicId: Int, chapterId: Long): Int? =
        readingProgressStore.loadChapter(comicId, chapterId)?.pageIndex

    override fun readChapterIds(comicId: Int): Set<Long> =
        readingProgressStore.readChapterIds(comicId)

    override fun recordLocalWatchHistory(comic: JmComic) {
        localWatchHistoryStore.record(localProfileKey(), comic)
        ShelfCoverPrefetch.kick(comic.id, comic.coverUrl)
        _historyVersion.update { it + 1 }
    }

    override fun loadLocalWatchHistory(): List<JmComic> =
        localWatchHistoryStore.load(localProfileKey())

    override fun removeLocalWatchHistory(comicIds: Set<Int>) {
        localWatchHistoryStore.remove(localProfileKey(), comicIds)
        _historyVersion.update { it + 1 }
    }

    override fun clearLocalWatchHistory() {
        localWatchHistoryStore.clear(localProfileKey())
        _historyVersion.update { it + 1 }
    }

    override fun sourceAccount(source: String): SourceAccount? =
        _sourceAccounts.value.firstOrNull { it.source == source }

    override fun saveSourceAccount(source: String, username: String, credential: String) {
        sourceAccountStore.save(
            SourceAccount(
                source = source,
                username = username,
                credential = credential,
                updatedAt = currentEpochSeconds(),
            ),
        )
        _sourceAccounts.value = sourceAccountStore.loadAll()
        applySourceSession(source, credential)
    }

    override fun clearSourceAccount(source: String) {
        sourceAccountStore.delete(source)
        _sourceAccounts.value = sourceAccountStore.loadAll()
        applySourceSession(source, null)
    }

    /** 把已保存的源会话注入对应 API 客户端(启动时与登录/退出后调用)。 */
    private fun applySourceSession(source: String, credential: String?) = when (source) {
        "manwa" -> ManwaApi.configureSession(credential)
        else -> Unit
    }

    override suspend fun autoCheckInIfNeeded(): Boolean {
        val settings = _settings.value
        if (!settings.autoCheckIn || !settings.isLoggedIn) return false
        val today = currentLocalDate()
        if (settings.lastCheckInDate == today) return false
        val userId = settings.userProfile?.id ?: return false
        val info = when (val result = loadDailyCheckInfo()) {
            is ApiResult.Success -> result.data
            is ApiResult.Error -> return false
        }
        return when (val result = checkIn(info.dailyId)) {
            is ApiResult.Success -> {
                persist { it.copy(lastCheckInDate = today) }
                true
            }
            is ApiResult.Error -> false
        }
    }

    override fun searchDiscovery(): SearchDiscovery = SearchDiscovery()

    override suspend fun loadChapterImages(chapterId: Long): ApiResult<ChapterImages> =
        safeCall { apiService.getChapterImages(chapterId) }

    override suspend fun decodeChapterImage(
        url: String,
        photoId: Int,
        scrambleId: Int,
        needsUnscramble: Boolean,
    ): ApiResult<ImageBitmap> =
        safeCall { chapterImageDecoder.decode(url, photoId, scrambleId, needsUnscramble) }

    override suspend fun fetchImageBytes(url: String): ByteArray =
        if (isManwaImageUrl(url)) {
            // 漫蛙图片的 UA/Referer 与禁漫不同，且可能加密，必须走漫蛙客户端。
            ManwaApi.downloadImageBytes(url)
        } else {
            apiClient.downloadBytes(url)
        }

    /** 判断图片 URL 是否属于漫蛙（镜像域名或含 manwa 字样）。 */
    private fun isManwaImageUrl(url: String): Boolean {
        val host = Regex("^https?://([^/]+)").find(url)?.groupValues?.get(1) ?: return false
        if (host.contains("manwa", ignoreCase = true)) return true
        return ManwaApi.lines.any { line ->
            line.baseUrl.removePrefix("https://").removePrefix("http://").trimEnd('/') == host
        }
    }

    override suspend fun decodeChapterBytes(
        bytes: ByteArray,
        photoId: Int,
        scrambleId: Int,
        fileName: String,
        needsUnscramble: Boolean,
    ): ApiResult<ImageBitmap> =
        safeCall {
            chapterImageDecoder.decodeFromBytes(bytes, photoId, scrambleId, fileName, needsUnscramble)
        }

    override suspend fun loadChapterImagesOrThrow(chapterId: Long): ChapterImages? =
        (loadChapterImages(chapterId) as? ApiResult.Success)?.data

    override suspend fun searchComics(
        page: Int,
        query: String,
        order: String,
        category: Int,
        type: String,
    ): ApiResult<SearchResult> = safeCall {
        val imageHost = effectiveImageHost()
        when (val result = apiService.searchComics(page, order, query, category, type)) {
            is ApiResult.Success -> {
                val dto = result.data

                val redirectComic = dto.redirect_aid?.toIntOrNull()?.let { aid ->
                    when (val detail = apiService.getComicDetail(aid)) {
                        is ApiResult.Success -> detail.data.toJmComic(imageHost)
                        is ApiResult.Error -> null
                    }
                }
                ApiResult.Success(
                    SearchResult(
                        comics = dto.content.map { it.toJmComic(imageHost) },
                        total = dto.total.toIntOrNull() ?: 0,
                        redirectComic = redirectComic,
                    ),
                )
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun loadComments(comicId: Int, page: Int): ApiResult<CommentPage> = safeCall {
        val imageHost = effectiveImageHost()
        when (val result = apiService.getComments(page, comicId)) {
            is ApiResult.Success -> ApiResult.Success(
                CommentPage(
                    comments = result.data.list.map { it.toComment(imageHost) },
                    total = result.data.total.toIntOrNull() ?: 0,
                )
            )
            is ApiResult.Error -> result
        }
    }

    override suspend fun postComment(
        comicId: Int,
        content: String,
        replyCommentId: Int?,
    ): ApiResult<Unit> = safeCall { apiService.postComment(content, comicId, replyCommentId) }

    override suspend fun toggleFavorite(id: Int): ApiResult<Unit> {
        if (!_settings.value.isLoggedIn) {
            return ApiResult.Error("未登录时请从详情页添加到本地书架")
        }
        val result = safeCall { apiService.favoriteComic(id) }
        if (result is ApiResult.Success) {
            _favoritesVersion.update { it + 1 }
        }
        return result
    }

    override suspend fun toggleLike(id: Int): ApiResult<Unit> =
        safeCall { apiService.likeComic(id) }

    override suspend fun login(username: String, password: String): ApiResult<Unit> =
        safeCall {
            when (val result = apiService.login(username, password)) {
                is ApiResult.Success -> {
                    val user = result.data
                    persist {
                        it.copy(
                            isLoggedIn = true,
                            username = user.username,
                            userProfile = UserProfile(
                                id = user.uid,
                                username = user.username,
                                avatar = user.photo,
                                level = user.level,
                                levelName = user.level_name,
                                jCoins = user.coin.toIntOrNull() ?: 0,
                                experience = user.exp,
                                nextLevelExperience = user.nextLevelExp,

                                experiencePercent = (user.expPercent / 100.0).toFloat(),
                                favoriteCount = user.album_favorites,
                                favoriteCapacity = user.album_favorites_max,
                            ),
                        )
                    }
                    ApiResult.Success(Unit)
                }
                is ApiResult.Error -> result
            }
        }

    override fun logout() {

        repositoryScope.launch { apiClient.clearCookies() }
        persist { it.copy(isLoggedIn = false, username = "", userProfile = null, lastCheckInDate = "") }
    }

    override fun updateSettings(transform: (AppSettings) -> AppSettings) {
        persist(transform)
    }

    override fun setApiBaseUrl(url: String) {
        persist { it.copy(apiBaseUrl = url) }
    }

    override fun setImageSource(source: String) {
        persist { it.copy(imageSource = source) }
    }

    override fun effectiveImageHost(): String {
        val configured = _settings.value.imageSource.ifBlank { _settings.value.remoteImageHost }
        return configured
            .trim()
            .trimEnd('/')
            .takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: com.liar.jmcomicplus.data.network.JmApiConstants.DefaultImageHosts.first()
    }

    override fun addSearchHistory(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val updated = (listOf(trimmed) + _searchHistory.value.filter { it != trimmed })
            .take(ComicRepository.SEARCH_HISTORY_LIMIT)
        _searchHistory.value = updated
        storage.saveSearchHistory(updated)
    }

    override fun clearSearchHistory() {
        _searchHistory.value = emptyList()
        storage.saveSearchHistory(emptyList())
    }

    private suspend fun refreshRemoteImageHost() {
        if (_settings.value.remoteImageHost.isNotBlank()) return
        when (val result = apiService.getRemoteSetting()) {
            is ApiResult.Success -> {
                val host = result.data.img_host.trimEnd('/')
                if (host.isNotBlank()) {
                    persist { it.copy(remoteImageHost = host) }
                }
            }
            is ApiResult.Error -> Unit
        }
    }

    private fun localProfileKey(): String =
        _settings.value.username.trim().ifBlank { "guest" }

}
