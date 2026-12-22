package com.liar.jmcomicplus.ui.download

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.download.ArchiveRemoval
import com.liar.jmcomicplus.data.download.DownloadEngine
import com.liar.jmcomicplus.data.download.DownloadOverview
import com.liar.jmcomicplus.data.download.DownloadRemovalResult
import com.liar.jmcomicplus.data.download.DownloadTaskUi
import com.liar.jmcomicplus.data.download.DownloadedComic
import com.liar.jmcomicplus.data.download.DownloadedSnapshot
import com.liar.jmcomicplus.di.AppContainer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okio.Path

data class DownloadUiState(
    val downloaded: List<DownloadedComic> = emptyList(),
    val expanded: Boolean = true,
    val editMode: Boolean = false,
    val selectedComicIds: Set<Int> = emptySet(),
    val removing: Boolean = false,
    internal val downloadRoot: Path? = null,
) {
    internal fun removalRequest(comicIds: Set<Int>): DownloadedSnapshot? {
        val root = downloadRoot ?: return null
        val comics = downloaded.filter { it.comicId in comicIds }
        return if (comics.isEmpty()) null else DownloadedSnapshot(root, comics)
    }
}

class DownloadViewModel(
    private val engine: DownloadEngine = AppContainer.downloadEngine,
) : ViewModel() {

    val tasks: StateFlow<List<DownloadTaskUi>> = engine.taskList
    val overview: StateFlow<DownloadOverview> = engine.overview

    private val _uiState = MutableStateFlow(DownloadUiState())
    val uiState: StateFlow<DownloadUiState> = _uiState.asStateFlow()

    private val refreshRequests = MutableStateFlow(0L)
    private val _removalMessages = Channel<String>(Channel.BUFFERED)
    internal val removalMessages = _removalMessages.receiveAsFlow()

    init {
        viewModelScope.launch {
            combine(engine.downloadedChanges, refreshRequests) { _, _ -> Unit }.collectLatest {
                val snapshot = engine.scanDownloaded()
                val visibleIds = snapshot.comics.mapTo(HashSet()) { it.comicId }
                _uiState.update { state ->
                    val selection = state.selectedComicIds.intersect(visibleIds)
                    state.copy(
                        downloaded = snapshot.comics,
                        downloadRoot = snapshot.root,
                        selectedComicIds = selection,
                        editMode = state.editMode && selection.isNotEmpty(),
                    )
                }
            }
        }
    }

    fun refreshDownloaded() {
        refreshRequests.update { it + 1 }
    }

    fun toggleExpanded() {
        _uiState.update { it.copy(expanded = !it.expanded) }
    }

    fun toggleSelect(comicId: Int) {
        _uiState.update {
            val next = if (comicId in it.selectedComicIds) {
                it.selectedComicIds - comicId
            } else {
                it.selectedComicIds + comicId
            }
            it.copy(selectedComicIds = next)
        }
    }

    fun enterEditMode(comicId: Int) {
        _uiState.update { if (it.removing || it.editMode) it else it.copy(editMode = true, selectedComicIds = setOf(comicId)) }
    }

    fun exitEditMode() {
        _uiState.update { it.copy(editMode = false, selectedComicIds = emptySet()) }
    }

    internal fun removeDownloaded(request: DownloadedSnapshot) {
        if (_uiState.value.removing) return
        _uiState.update { it.copy(removing = true) }
        viewModelScope.launch {
            try {
                val result = engine.removeDownloaded(request)
                exitEditMode()
                _removalMessages.trySend(result.removalMessage())
            } finally {
                _uiState.update { it.copy(removing = false) }
            }
        }
    }

    fun pauseAll() = engine.pauseAll()

    fun resumeAll() = engine.resumeAll()
}

private fun DownloadRemovalResult.removalMessage(): String {
    if (directoryChanged) return "下载目录已变更或不可访问，未删除章节"
    return buildList {
        if (get(ArchiveRemoval.Removed) > 0) add("已删除 ${get(ArchiveRemoval.Removed)} 个本机章节")
        if (get(ArchiveRemoval.Busy) > 0) add("${get(ArchiveRemoval.Busy)} 个章节有未完成的下载任务，未删除")
        if (get(ArchiveRemoval.Failed) > 0) add("${get(ArchiveRemoval.Failed)} 个章节删除失败，请重试")
    }.joinToString("；").ifEmpty { "所选章节已不存在" }
}
