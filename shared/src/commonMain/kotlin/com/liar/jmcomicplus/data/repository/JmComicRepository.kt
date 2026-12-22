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
import com.liar.jmcomicplus.di.AppContainer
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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class JmComicRepository : ComicRepository {

    private val _settings = MutableStateFlow(AppSettings())
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()
    private val settingsLock = Mutex()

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

    private val databaseDriver = AppContainer.databaseDriver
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
    private val jmSessionLock = Mutex()
    private class JmSession(val accountId: Int?)
    private val jmSession = MutableStateFlow(JmSession(null))

    init {

        _settings.value = storage.load()
        jmSession.value = JmSession(_settings.value.jmAccountId())
        jmSession.value.accountId?.let { accountId ->
            runCatching { localFavoriteStore.migrateLegacyAccountFavorites(accountId, _settings.value.username) }
        }
        migrateLegacyApiHost()
        _searchHistory.value = storage.loadSearchHistory()

        apiClient.restoreCookies(storage.loadCookies())

        _sourceAccounts.value = sourceAccountStore.loadAll()
        _sourceAccounts.value.forEach { applySourceSession(it.source, it.credential) }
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
        runBlocking {
            settingsLock.withLock {
                val newValue = transform(_settings.value)
                storage.save(newValue)
                _settings.value = newValue
            }
        }
    }

    private suspend fun <T> safeCall(errorMessage: String? = null, block: suspend () -> ApiResult<T>): ApiResult<T> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ApiResult.Error(errorMessage ?: e.message ?: "网络错误")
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
        val session = jmSession.value
        val startRevision = _favoritesVersion.value
        when (val result = apiService.getComicDetail(id)) {
            is ApiResult.Success -> {
                val comic = result.data.toJmComic(effectiveImageHost())
                val account = session.accountId
                if (account != null && jmSession.value === session && _favoritesVersion.value == startRevision &&
                    comic.id == id && comic.isFavorite &&
                    !localFavoriteStore.contains(id, account)
                ) {
                    localFavoriteStore.cacheDetailFavorite(account, comic)
                    _favoritesVersion.update { it + 1 }
                }
                ApiResult.Success(comic.copy(isFavorite = isLocalFavorite(id)))
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun loadFavorites(page: Int): ApiResult<FavoritePage> = jmSessionLock.withLock {
        val session = jmSession.value
        val account = session.accountId ?: return@withLock ApiResult.Error("请先登录")
        safeCall {
            val result = favoritePage(page, account)
            if (jmSession.value === session) result else ApiResult.Error("JM 账号已切换")
        }
    }

    private suspend fun favoritePage(page: Int, accountId: Int): ApiResult<FavoritePage> =
        apiService.getFavorites(page, effectiveImageHost(), accountId)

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
        return jmSessionLock.withLock {
            val session = jmSession.value
            val userId = session.accountId ?: return@withLock ApiResult.Error("请先登录")
            val info = dailyCheckInfo(userId)
            if (jmSession.value === session) info else ApiResult.Error("禁漫账号已切换")
        }
    }

    private suspend fun dailyCheckInfo(userId: Int): ApiResult<DailyCheckInfo> {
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

    override suspend fun checkIn(dailyId: Int): ApiResult<String> = jmSessionLock.withLock {
        val session = jmSession.value
        if (session.accountId == null) return@withLock ApiResult.Error("请先登录")
        val today = currentLocalDate()
        if (_settings.value.lastCheckInDate == today) return@withLock ApiResult.Success("今日已签到")
        submitDailyCheck(session, dailyId, today)
    }

    private suspend fun submitDailyCheck(session: JmSession, dailyId: Int, today: String): ApiResult<String> {
        val userId = session.accountId ?: return ApiResult.Error("请先登录")
        if (dailyId <= 0) return ApiResult.Error("禁漫没有返回有效的签到活动")
        return safeCall {
            if (jmSession.value !== session || !apiClient.hasCookies()) return@safeCall ApiResult.Error("请重新登录禁漫")
            when (val result = apiService.checkIn(userId, dailyId)) {
                is ApiResult.Success -> {
                    if (!rememberJmCheckIn(session, today)) return@safeCall ApiResult.Error("禁漫账号已切换")
                    ApiResult.Success(result.data.msg.ifBlank { "签到成功" })
                }
                is ApiResult.Error -> result
            }
        }
    }

    private fun rememberJmCheckIn(session: JmSession, date: String): Boolean {
        if (jmSession.value !== session) return false
        persist { settings ->
            if (jmSession.value === session && settings.jmAccountId() == session.accountId) settings.copy(lastCheckInDate = date)
            else settings
        }
        return jmSession.value === session
    }

    override fun loadLocalFavorites(sourceId: String): List<JmComic> = localFavoriteStore.load(jmSession.value.accountId, sourceId)

    override fun isLocalFavorite(comicId: Int): Boolean = localFavoriteStore.contains(comicId, jmSession.value.accountId)

    override suspend fun refreshBookshelfFavorites(): ApiResult<Unit> = jmSessionLock.withLock {
        val session = jmSession.value
        val accountId = session.accountId ?: return@withLock if (_settings.value.isLoggedIn) {
            ApiResult.Error("请重新登录 JM 以同步收藏")
        } else ApiResult.Success(Unit)

        safeCall(errorMessage = "禁漫收藏暂时无法同步，请检查网络和代理；本地收藏已保留") {
            if (!apiClient.hasCookies()) return@safeCall ApiResult.Error("禁漫登录会话已失效，请重新登录；本地收藏已保留")
            val firstAddedAt = currentEpochSeconds()
            var imported = 0
            when (val remote = fetchJmFavoriteSnapshot(
                isCurrent = { jmSession.value === session },
                onVerifiedPage = { comics ->
                    if (apiClient.hasCookies() && jmSession.value === session) {
                        localFavoriteStore.mergeCloudFavorites(accountId, comics, firstAddedAt - imported)
                        imported += comics.size
                        _favoritesVersion.update { it + 1 }
                    }
                },
                loadPage = { page -> favoritePage(page, accountId) },
            )) {
                is ApiResult.Success -> {
                    if (!apiClient.hasCookies() || jmSession.value !== session) {
                        return@safeCall ApiResult.Error("禁漫登录会话已变更，本地收藏已保留")
                    }
                    localFavoriteStore.replaceCloudFavorites(accountId, remote.data)
                    _favoritesVersion.update { it + 1 }
                    // Pending writes do not get in the way of displaying the account's downloaded list.
                    flushFavoriteIntents(session)
                }
                is ApiResult.Error -> remote
            }
        }
    }

    private fun scheduleFavoriteSync(session: JmSession) {
        if (session.accountId == null) return
        repositoryScope.launch {
            jmSessionLock.withLock {
                if (jmSession.value === session && apiClient.hasCookies()) safeCall { flushFavoriteIntents(session) }
            }
        }
    }

    private suspend fun flushFavoriteIntents(session: JmSession): ApiResult<Unit> {
        val account = session.accountId ?: return ApiResult.Success(Unit)
        var retryNeeded = false
        for ((comicId, desired) in localFavoriteStore.pending(account)) {
            if (jmSession.value !== session) return ApiResult.Error("JM 账号已切换")
            if (!apiClient.hasCookies()) return ApiResult.Error("JM 登录会话已失效，本地收藏已保留")
            if (localFavoriteStore.intent(account, comicId) != desired) continue
            val synced = syncJmFavorite(
                desired = desired,
                isCurrent = { jmSession.value === session && localFavoriteStore.intent(account, comicId) == desired },
                readFavorite = { safeCall { apiService.getExplicitFavoriteStatus(comicId) } },
                toggleOnce = {
                    if (apiClient.hasCookies() && jmSession.value === session && localFavoriteStore.intent(account, comicId) == desired) {
                        safeCall { apiService.favoriteComic(comicId) }
                    } else ApiResult.Error("JM 登录或收藏状态已变更，本地记录已保留")
                },
            )
            when (synced) {
                is ApiResult.Success -> if (jmSession.value === session) localFavoriteStore.confirmIntent(account, comicId, desired)
                is ApiResult.Error -> retryNeeded = true
            }
        }
        return if (retryNeeded) ApiResult.Error("部分 JM 收藏尚未同步，已保存在书架；可稍后刷新重试") else ApiResult.Success(Unit)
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
        if (comic.id == 0) return
        val session = jmSession.value
        val hasFavorite = localFavoriteStore.contains(comic.id, session.accountId)
        if (hasFavorite != wantFavorite) {
            localFavoriteStore.change(comic, wantFavorite, session.accountId)
            _favoritesVersion.update { it + 1 }
            if (comic.id > 0) scheduleFavoriteSync(session)
        }
        if (wantFavorite) bookshelfStore.setComicMembership(comic, groupIds)
        else bookshelfStore.removeComicFromAllGroups(comic.id)
        _bookshelfVersion.update { it + 1 }
    }

    override fun removeBookshelfComics(comics: List<JmComic>) {
        if (comics.isEmpty()) return
        val session = jmSession.value
        var changedJm = false
        comics.distinctBy { it.id }.forEach { comic ->
            if (!localFavoriteStore.contains(comic.id, session.accountId)) return@forEach
            localFavoriteStore.change(comic, false, session.accountId)
            if (comic.id > 0) changedJm = true
            bookshelfStore.removeComicFromAllGroups(comic.id)
        }
        _favoritesVersion.update { it + 1 }
        _bookshelfVersion.update { it + 1 }
        if (changedJm) scheduleFavoriteSync(session)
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

    override suspend fun autoCheckInIfNeeded(): Boolean = jmSessionLock.withLock {
        val session = jmSession.value
        val userId = session.accountId ?: return@withLock false
        val settings = _settings.value
        val today = currentLocalDate()
        runJmAutomaticCheckIn(
            enabled = settings.autoCheckIn && settings.jmAccountId() == userId,
            today = today,
            lastDate = settings.lastCheckInDate,
            canContinue = { jmSession.value === session && _settings.value.autoCheckIn && currentLocalDate() == today },
            loadInfo = {
                if (apiClient.hasCookies()) dailyCheckInfo(userId) else ApiResult.Error("请重新登录禁漫")
            },
            recordExisting = { rememberJmCheckIn(session, today) },
            submit = { dailyId -> submitDailyCheck(session, dailyId, today) },
        )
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

    override suspend fun fetchImageBytes(url: String): ByteArray {
        val isManwa = ManwaApi.isImageUrl(url)
        val bytes = if (isManwa) {
            // 漫蛙图片的 UA/Referer 与禁漫不同，且可能加密，必须走漫蛙客户端。
            ManwaApi.downloadImageBytes(url)
        } else {
            apiClient.downloadBytes(url)
        }
        // 兜底：漫蛙图片常走 CDN 域名（不含 "manwa"），会被判定成非漫蛙而跳过解密，
        // 导致存进 CBZ 的是密文、离线阅读全黑。这里发现"不是图片"就强制解一次。
        if (!ManwaApi.looksLikeImageBytes(bytes)) {
            val decrypted = ManwaApi.decryptImageBytesIfNeeded(bytes)
            if (ManwaApi.looksLikeImageBytes(decrypted)) return decrypted
        }
        return bytes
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

    override suspend fun toggleLike(id: Int): ApiResult<Unit> =
        safeCall { apiService.likeComic(id) }

    override suspend fun login(username: String, password: String): ApiResult<Unit> = jmSessionLock.withLock {
        if (_settings.value.isLoggedIn) return@withLock ApiResult.Error("请先退出当前 JM 账号")
        val started = jmSession.value
        safeCall {
            apiClient.clearCookies()
            when (val result = apiService.login(username, password)) {
                is ApiResult.Success -> {
                    val user = result.data
                    if (jmSession.value !== started || user.uid <= 0 || !apiClient.hasCookies()) {
                        apiClient.clearCookies()
                        return@safeCall ApiResult.Error("未能确认新的 JM 登录会话，请重试")
                    }
                    apiClient.sealCookies()
                    if (jmSession.value !== started) {
                        apiClient.clearCookies()
                        return@safeCall ApiResult.Error("JM 登录已取消")
                    }
                    val session = JmSession(user.uid)
                    localFavoriteStore.claimGuestFavorites(user.uid, user.username)
                    if (!jmSession.compareAndSet(started, session)) {
                        apiClient.clearCookies()
                        return@safeCall ApiResult.Error("JM 登录已取消")
                    }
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
                    _favoritesVersion.update { it + 1 }
                    ApiResult.Success(Unit)
                }
                is ApiResult.Error -> result
            }
        }
    }

    override fun logout() {
        val ended = JmSession(null)
        jmSession.value = ended
        persist { it.copy(isLoggedIn = false, username = "", userProfile = null, lastCheckInDate = "") }
        _favoritesVersion.update { it + 1 }
        repositoryScope.launch {
            jmSessionLock.withLock { if (jmSession.value === ended) apiClient.clearCookies() }
        }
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

    private fun AppSettings.jmAccountId(): Int? = userProfile?.id?.takeIf { isLoggedIn && it > 0 }

}
