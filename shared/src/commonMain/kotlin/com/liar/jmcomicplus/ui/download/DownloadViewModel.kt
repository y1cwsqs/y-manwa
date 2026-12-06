package com.liar.jmcomicplus.ui.download

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.download.DownloadEngine
import com.liar.jmcomicplus.data.download.DownloadOverview
import com.liar.jmcomicplus.data.download.DownloadTaskUi
import com.liar.jmcomicplus.data.download.DownloadedChapter
import com.liar.jmcomicplus.data.download.DownloadedComic
import com.liar.jmcomicplus.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DownloadedComicCard(
    val comicId: Int,
    val name: String,
    val chapters: List<DownloadedChapter>,
)

data class DownloadUiState(

    val downloaded: List<DownloadedComicCard> = emptyList(),

    val expanded: Boolean = true,

    val editMode: Boolean = false,
    val selectedComicIds: Set<Int> = emptySet(),
)

class DownloadViewModel(
    private val engine: DownloadEngine = AppContainer.downloadEngine,
    private val library: com.liar.jmcomicplus.data.download.DownloadedLibrary = AppContainer.downloadedLibrary,
) : ViewModel() {

    val tasks: StateFlow<List<DownloadTaskUi>> = engine.taskList
    val overview: StateFlow<DownloadOverview> = engine.overview

    private val _uiState = MutableStateFlow(DownloadUiState())
    val uiState: StateFlow<DownloadUiState> = _uiState.asStateFlow()

    private var lastCompletedCount = 0

    init {
        refreshDownloaded()

        viewModelScope.launch {
            engine.taskList.collect { tasks ->
                val completed = tasks.count { it.state is com.liar.jmcomicplus.data.download.ChapterDownloadState.Completed }
                if (completed != lastCompletedCount) {
                    lastCompletedCount = completed
                    refreshDownloaded()
                }
            }
        }
    }

    fun refreshDownloaded() {
        val comics = library.scan().map { comic ->
            DownloadedComicCard(
                comicId = comic.comicId,
                name = library.comicTitle(comic.comicId),
                chapters = comic.chapters,
            )
        }
        _uiState.update {
            it.copy(
                downloaded = comics,

                selectedComicIds = it.selectedComicIds intersect comics.mapTo(HashSet()) { c -> c.comicId },
            )
        }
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
        _uiState.update { it.copy(editMode = true, selectedComicIds = setOf(comicId)) }
    }

    fun exitEditMode() {
        _uiState.update { it.copy(editMode = false, selectedComicIds = emptySet()) }
    }

    fun deleteSelected() {
        val ids = _uiState.value.selectedComicIds
        if (ids.isNotEmpty()) {
            library.deleteComics(ids)
        }
        exitEditMode()
        refreshDownloaded()
    }

    fun pauseAll() = engine.pauseAll()

    fun resumeAll() = engine.resumeAll()
}
