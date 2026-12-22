package com.liar.jmcomicplus.ui.bookshelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.BookshelfGroup
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class BookshelfAccount(
    val isJmLoggedIn: Boolean,
    val jmAccountId: Int?,
    val historyProfile: String,
)

internal sealed interface FavoritesRefresh {
    data object Idle : FavoritesRefresh
    data object Refreshing : FavoritesRefresh
    data class Failed(val message: String) : FavoritesRefresh
}

internal data class BookshelfUiState(
    val account: BookshelfAccount,
    val favoritesSource: String,
    val favorites: List<JmComic> = emptyList(),
    val history: List<JmComic> = emptyList(),
    val groups: List<BookshelfGroup> = emptyList(),
    val selectedGroupId: Long? = null,
    val favoritesRefresh: FavoritesRefresh = FavoritesRefresh.Idle,
)

/** 收藏始终读取当前可见的本地快照；云端刷新只更新仓库，不替换现有列表。 */
internal class BookshelfViewModel(
    private val repository: ComicRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        repository.settings.value.let { settings ->
            BookshelfUiState(
                account = settings.bookshelfAccount(),
                favoritesSource = settings.activeSource,
                favorites = repository.loadLocalFavorites(settings.activeSource),
                history = repository.loadLocalWatchHistory(),
                groups = repository.loadBookshelfGroups(),
            )
        },
    )
    val uiState: StateFlow<BookshelfUiState> = _uiState.asStateFlow()
    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                repository.settings.map { it.bookshelfAccount() to it.activeSource }.distinctUntilChanged(),
                repository.favoritesVersion,
                repository.bookshelfVersion,
            ) { _, _, _ -> Unit }.collect { reloadFavorites() }
        }
        viewModelScope.launch {
            repository.historyVersion.collect {
                val account = repository.settings.value.bookshelfAccount()
                _uiState.update { state ->
                    if (state.account == account) state.copy(history = repository.loadLocalWatchHistory())
                    else state // 账号变化时由收藏观察者一并加载新账号的历史。
                }
            }
        }
    }

    fun selectGroup(groupId: Long?) = reloadFavorites(groupId)

    private fun reloadFavorites(groupId: Long? = _uiState.value.selectedGroupId) {
        val state = _uiState.value
        val settings = repository.settings.value
        val account = settings.bookshelfAccount()
        val source = settings.activeSource
        val sourceChanged = source != state.favoritesSource
        val accountChanged = state.account != account
        val jmAccountChanged = state.account.isJmLoggedIn != account.isJmLoggedIn ||
            state.account.jmAccountId != account.jmAccountId
        if (sourceChanged || jmAccountChanged) {
            refreshJob?.cancel()
            refreshJob = null
        }
        val allFavorites = repository.loadLocalFavorites(source)
        val groups = repository.loadBookshelfGroups()
        val group = groups.firstOrNull { !sourceChanged && !accountChanged && it.id == groupId }
        val favorites = if (group == null) {
            allFavorites
        } else {
            // 分组是设备上的集合，只按其成员 ID 筛选当前收藏，不展示分组中的旧账号条目。
            val currentFavorites = allFavorites.associateBy { it.id }
            repository.bookshelfEntries(group.id, group.sortMode, group.sortReversed)
                .mapNotNull { currentFavorites[it.id] }
        }
        _uiState.value = state.copy(
            account = account,
            favoritesSource = source,
            favorites = favorites,
            history = if (accountChanged) repository.loadLocalWatchHistory() else state.history,
            groups = groups,
            selectedGroupId = group?.id,
            favoritesRefresh = if (sourceChanged || jmAccountChanged) FavoritesRefresh.Idle else state.favoritesRefresh,
        )
    }

    fun refreshFavorites() {
        val settings = repository.settings.value
        val account = settings.bookshelfAccount()
        if (settings.activeSource != ComicSources.JM || _uiState.value.favoritesSource != ComicSources.JM ||
            !account.isJmLoggedIn || account != _uiState.value.account || refreshJob?.isActive == true
        ) return

        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(favoritesRefresh = FavoritesRefresh.Refreshing) }
            val result = try {
                repository.refreshBookshelfFavorites()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ApiResult.Error("禁漫收藏暂时无法同步，本地收藏已保留")
            }
            val current = repository.settings.value
            if (current.activeSource != ComicSources.JM || current.bookshelfAccount() != account) return@launch
            reloadFavorites()
            _uiState.update {
                it.copy(favoritesRefresh = when (result) {
                    is ApiResult.Success -> FavoritesRefresh.Idle
                    is ApiResult.Error -> FavoritesRefresh.Failed(result.message)
                })
            }
        }
    }

    fun removeFavorites(account: BookshelfAccount, source: String, comicIds: Set<Int>) {
        val settings = repository.settings.value
        if (comicIds.isEmpty() || source != settings.activeSource || account != settings.bookshelfAccount()) return
        repository.removeBookshelfComics(
            repository.loadLocalFavorites(source).filter { it.id in comicIds },
        )
    }

    fun removeHistory(account: BookshelfAccount, comicIds: Set<Int>) {
        if (comicIds.isEmpty() || account != repository.settings.value.bookshelfAccount()) return
        repository.removeLocalWatchHistory(comicIds)
    }

    fun clearHistory(account: BookshelfAccount) {
        if (account == repository.settings.value.bookshelfAccount()) {
            repository.clearLocalWatchHistory()
        }
    }
}

private fun AppSettings.bookshelfAccount(): BookshelfAccount = BookshelfAccount(
    isJmLoggedIn = isLoggedIn,
    jmAccountId = userProfile?.id?.takeIf { isLoggedIn && it > 0 },
    historyProfile = username.trim(),
)
