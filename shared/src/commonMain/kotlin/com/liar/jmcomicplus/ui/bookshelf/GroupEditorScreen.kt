package com.liar.jmcomicplus.ui.bookshelf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.BookshelfSortMode
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.common_back
import com.liar.jmcomicplus.generated.resources.common_selected
import com.liar.jmcomicplus.generated.resources.group_editor_create
import com.liar.jmcomicplus.generated.resources.group_editor_edit
import com.liar.jmcomicplus.generated.resources.group_editor_save
import com.liar.jmcomicplus.generated.resources.group_error_name_duplicate
import com.liar.jmcomicplus.generated.resources.group_error_name_empty
import com.liar.jmcomicplus.generated.resources.group_name
import com.liar.jmcomicplus.generated.resources.group_name_placeholder
import com.liar.jmcomicplus.generated.resources.group_sort_mode
import com.liar.jmcomicplus.generated.resources.group_sort_reversed
import com.liar.jmcomicplus.generated.resources.group_sort_reversed_hint
import com.liar.jmcomicplus.generated.resources.sort_mode_name
import com.liar.jmcomicplus.generated.resources.sort_mode_updated
import com.liar.jmcomicplus.generated.resources.sort_mode_recently_read
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.wallpaper.wallpaperPageColor
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.ui.widget.enhanced.EnhancedTopAppBar
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceItem
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceRowSwitch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupEditorScreen(
    groupId: Long?,
    onBack: () -> Unit,
    viewModel: GroupEditorViewModel = viewModel(key = "group-editor-${groupId ?: -1}") {
        GroupEditorViewModel(groupId, AppContainer.repository)
    },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = wallpaperPageColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            EnhancedTopAppBar(
                title = { Text(if (uiState.isEditing) stringResource(Res.string.group_editor_edit) else stringResource(Res.string.group_editor_create)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {

            if (!uiState.isFavorites) {
                OutlinedTextField(
                    value = uiState.name,
                    onValueChange = viewModel::setName,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    label = { Text(stringResource(Res.string.group_name)) },
                    placeholder = { Text(stringResource(Res.string.group_name_placeholder)) },
                    singleLine = true,
                    isError = uiState.error != null,
                )
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                PreferenceItem(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { sortMenuExpanded = true },
                    title = stringResource(Res.string.group_sort_mode),
                    subtitle = uiState.sortMode.sortModeLabel(),
                    startIcon = Icons.Outlined.Sort,
                    shape = ShapeDefaults.center,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    endContent = {
                        Icon(
                            imageVector = Icons.Outlined.ArrowDropDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                ) {
                    BookshelfSortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.sortModeLabel()) },
                            trailingIcon = {
                                if (mode == uiState.sortMode) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = stringResource(Res.string.common_selected),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                            onClick = {
                                viewModel.setSortMode(mode)
                                sortMenuExpanded = false
                            },
                        )
                    }
                }
            }

            PreferenceRowSwitch(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(Res.string.group_sort_reversed),
                subtitle = stringResource(Res.string.group_sort_reversed_hint),
                startIcon = Icons.Outlined.SwapVert,
                shape = ShapeDefaults.center,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                checked = uiState.sortReversed,
                onCheckedChange = viewModel::setSortReversed,
            )

            uiState.error?.let { error ->
                Text(
                    text = when (error) {
                        GroupEditorError.EmptyName -> stringResource(Res.string.group_error_name_empty)
                        GroupEditorError.DuplicateName -> stringResource(Res.string.group_error_name_duplicate)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }

            Button(
                onClick = {
                    if (viewModel.save()) {
                        onBack()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                Text(if (uiState.isEditing) {
                    stringResource(Res.string.group_editor_save)
                } else {
                    stringResource(Res.string.group_editor_create)
                })
            }
        }
    }
}

@Composable
private fun BookshelfSortMode.sortModeLabel(): String = when (this) {
    BookshelfSortMode.NAME -> stringResource(Res.string.sort_mode_name)
    BookshelfSortMode.UPDATED -> stringResource(Res.string.sort_mode_updated)
    BookshelfSortMode.RECENTLY_READ -> stringResource(Res.string.sort_mode_recently_read)
}
