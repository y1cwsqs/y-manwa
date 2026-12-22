package com.liar.jmcomicplus.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.BookshelfGroup
import com.liar.jmcomicplus.data.model.ComicChapter
import com.liar.jmcomicplus.data.model.ReadingProgress
import com.liar.jmcomicplus.data.model.Comment
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.network.ApiResult
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailUiState(
    val isLoading: Boolean = true,
    val isError: Boolean = false,
    val errorMsg: String = "",
    val comic: JmComic? = null,
    val isLoggedIn: Boolean = false,

    val comments: List<Comment> = emptyList(),
    val commentsLoading: Boolean = false,
    val commentsError: Boolean = false,
    val commentsErrorMsg: String = "",
    val commentsPage: Int = 1,
    val commentsHasMore: Boolean = false,
    val commentInput: String = "",
    val postingComment: Boolean = false,
    val commentError: String? = null,
    val replyTarget: Comment? = null,
    val commentPostedVersion: Int = 0,
)

class DetailViewModel(
    private val comicId: Int,
    private val repository: ComicRepository,

    initialUpdateAt: Long = 0,
) : ViewModel() {

    private val fallbackUpdateAt = initialUpdateAt

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    init {
        load()

        viewModelScope.launch {
            combine(
                repository.settings.map { it.isLoggedIn to it.userProfile?.id }.distinctUntilChanged(),
                repository.favoritesVersion,
            ) { (loggedIn, _), _ -> loggedIn }
                .collect { loggedIn ->
                    val favorite = repository.isLocalFavorite(comicId)
                    _uiState.update { it.copy(isLoggedIn = loggedIn, comic = it.comic?.copy(isFavorite = favorite)) }
                }
        }
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isError = false, errorMsg = "") }
            val result = if (comicId < 0) {
                val source = com.liar.jmcomicplus.data.network.ComicSources.forComicId(comicId)
                when (val loaded = source.loadDetail(comicId)) {
                    is ApiResult.Success -> {
                        val favorite = repository.isLocalFavorite(comicId)
                        ApiResult.Success(loaded.data.copy(isFavorite = favorite))
                    }
                    is ApiResult.Error -> loaded
                }
            } else {
                repository.loadComicDetail(comicId)
            }
            when (result) {
                is ApiResult.Success -> {
                    val loaded = result.data

                    val merged = if (loaded.updateAt <= 0L && fallbackUpdateAt > 0L) {
                        loaded.copy(updateAt = fallbackUpdateAt)
                    } else {
                        loaded
                    }
                    _uiState.update {
                        it.copy(isLoading = false, isError = false, comic = merged.copy(isFavorite = repository.isLocalFavorite(comicId)))
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, isError = true, errorMsg = result.message) }
                }
            }
        }
    }

    val bookshelfGroups: StateFlow<List<BookshelfGroup>> = combine(
        repository.bookshelfVersion,
        repository.settings,
    ) { _, _ -> repository.loadBookshelfGroups() }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = repository.loadBookshelfGroups(),
    )

    fun bookshelfGroupIdsOfComic(comicId: Int): Set<Long> =
        repository.bookshelfGroupIdsOfComic(comicId)

    val chapterCatalogDescending: StateFlow<Boolean> = repository.settings
        .map { it.chapterCatalogDescending }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), repository.settings.value.chapterCatalogDescending)

    fun setChapterCatalogDescending(descending: Boolean) {
        repository.updateSettings { it.copy(chapterCatalogDescending = descending) }
    }

    val autoResumeReading: Boolean
        get() = repository.settings.value.autoResumeReading

    fun latestReadingProgress(): ReadingProgress? =
        repository.loadLatestReadingProgress(comicId)

    fun readChapterIds(): Set<Long> = repository.readChapterIds(comicId)

    fun submitDownload(comic: JmComic, chapters: List<ComicChapter>) {
        // 漫蛙 comicId 为负数是正常编码，不能用 < 0 拦截；只拦空章节。
        if (chapters.isEmpty()) return
        com.liar.jmcomicplus.di.AppContainer.downloadEngine.submit(comic, chapters)
    }

    fun applyGroupSelection(comic: JmComic, wantFavorite: Boolean, groupIds: Set<Long>) {
        repository.applyComicGroupSelection(comic, wantFavorite, groupIds)
        _uiState.update { it.copy(comic = it.comic?.copy(isFavorite = wantFavorite)) }
    }

    fun toggleLike() {
        if (comicId < 0) return
        val current = _uiState.value.comic ?: return
        val target = !current.isLiked
        _uiState.update { it.copy(comic = it.comic?.copy(isLiked = target)) }
        viewModelScope.launch {
            when (repository.toggleLike(comicId)) {
                is ApiResult.Success -> Unit
                is ApiResult.Error -> _uiState.update {
                    it.copy(comic = it.comic?.copy(isLiked = current.isLiked))
                }
            }
        }
    }

    fun ensureCommentsLoaded() {
        val state = _uiState.value
        if (state.comments.isEmpty() && !state.commentsLoading && !state.commentsError) {
            loadComments(reset = true)
        }
    }

    fun loadComments(reset: Boolean = false) {
        if (comicId < 0) return
        val state = _uiState.value
        if (state.commentsLoading) return
        if (!reset && !state.commentsHasMore) return
        val page = if (reset) 1 else state.commentsPage + 1
        viewModelScope.launch {
            _uiState.update { it.copy(commentsLoading = true, commentsError = false, commentsErrorMsg = "") }
            when (val result = repository.loadComments(comicId, page)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        val merged = if (reset) {
                            result.data.comments
                        } else {
                            (it.comments + result.data.comments).distinctBy { comment -> comment.id }
                        }
                        it.copy(
                            commentsLoading = false,
                            comments = merged,
                            commentsPage = page,
                            commentsHasMore = result.data.comments.isNotEmpty() && merged.size < result.data.total,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(commentsLoading = false, commentsError = true, commentsErrorMsg = result.message)
                    }
                }
            }
        }
    }

    fun onCommentInputChange(value: String) {
        _uiState.update { it.copy(commentInput = value, commentError = null) }
    }

    fun setReplyTarget(comment: Comment?) {
        _uiState.update { it.copy(replyTarget = comment) }
    }

    fun postComment() {
        val state = _uiState.value
        val content = state.commentInput.trim()
        if (content.isBlank() || state.postingComment) return
        val replyId = state.replyTarget?.id
        viewModelScope.launch {
            _uiState.update { it.copy(postingComment = true, commentError = null) }
            when (val result = repository.postComment(comicId, content, replyId)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            postingComment = false,
                            commentInput = "",
                            replyTarget = null,
                            commentPostedVersion = it.commentPostedVersion + 1,
                        )
                    }
                    loadComments(reset = true)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(postingComment = false, commentError = result.message)
                    }
                }
            }
        }
    }
}
