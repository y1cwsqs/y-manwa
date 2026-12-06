package com.liar.jmcomicplus.ui.bookshelf

import androidx.lifecycle.ViewModel
import com.liar.jmcomicplus.data.model.BookshelfSortMode
import com.liar.jmcomicplus.data.repository.ComicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class GroupEditorError { EmptyName, DuplicateName }

const val GROUP_ID_FAVORITES = 0L

data class GroupEditorUiState(

    val groupId: Long? = null,
    val name: String = "",
    val sortMode: BookshelfSortMode = BookshelfSortMode.UPDATED,

    val sortReversed: Boolean = false,

    val isFavorites: Boolean = false,

    val error: GroupEditorError? = null,
) {
    val isEditing: Boolean get() = groupId != null
}

class GroupEditorViewModel(
    groupId: Long?,
    private val repository: ComicRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        when {
            groupId == null -> GroupEditorUiState(groupId = null)
            groupId == GROUP_ID_FAVORITES -> {
                val settings = repository.settings.value
                GroupEditorUiState(
                    groupId = GROUP_ID_FAVORITES,
                    name = "",
                    sortMode = settings.favoritesSortMode,
                    sortReversed = settings.favoritesSortReversed,
                    isFavorites = true,
                )
            }
            else -> {
                val group = repository.loadBookshelfGroups().firstOrNull { it.id == groupId }
                GroupEditorUiState(
                    groupId = group?.id,
                    name = group?.name.orEmpty(),
                    sortMode = group?.sortMode ?: BookshelfSortMode.UPDATED,
                    sortReversed = group?.sortReversed ?: false,
                )
            }
        },
    )
    val uiState: StateFlow<GroupEditorUiState> = _uiState.asStateFlow()

    fun setName(value: String) {
        _uiState.update { it.copy(name = value, error = null) }
    }

    fun setSortMode(mode: BookshelfSortMode) {
        _uiState.update { it.copy(sortMode = mode, error = null) }
    }

    fun setSortReversed(reversed: Boolean) {
        _uiState.update { it.copy(sortReversed = reversed, error = null) }
    }

    fun save(): Boolean {
        val state = _uiState.value
        if (state.isFavorites) {

            repository.updateSettings {
                it.copy(
                    favoritesSortMode = state.sortMode,
                    favoritesSortReversed = state.sortReversed,
                )
            }
            return true
        }
        if (state.name.trim().isEmpty()) {
            _uiState.update { it.copy(error = GroupEditorError.EmptyName) }
            return false
        }
        val id = state.groupId
        val saved = if (id == null) {
            repository.createBookshelfGroup(state.name, state.sortMode, state.sortReversed) != null
        } else {
            repository.updateBookshelfGroup(id, state.name, state.sortMode, state.sortReversed)
        }
        if (!saved) {
            _uiState.update { it.copy(error = GroupEditorError.DuplicateName) }
        }
        return saved
    }
}
