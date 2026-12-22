package com.liar.jmcomicplus.ui.settings
import com.liar.jmcomicplus.generated.resources.common_done
import com.liar.jmcomicplus.generated.resources.common_selected

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.BorderStyle
import androidx.compose.material.icons.outlined.Brightness2
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.model.AppLanguage
import com.liar.jmcomicplus.data.model.MAX_DOWNLOAD_CHAPTERS
import com.liar.jmcomicplus.data.model.MAX_DOWNLOAD_IMAGES_PER_CHAPTER
import com.liar.jmcomicplus.data.model.NO_DOWNLOAD_SPEED_LIMIT
import com.liar.jmcomicplus.data.model.NightMode
import com.liar.jmcomicplus.data.model.ThemeDefaults
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.language_en
import com.liar.jmcomicplus.generated.resources.language_system
import com.liar.jmcomicplus.generated.resources.language_zhcn
import com.liar.jmcomicplus.generated.resources.language_zhtw
import com.liar.jmcomicplus.generated.resources.night_dark
import com.liar.jmcomicplus.generated.resources.night_light
import com.liar.jmcomicplus.generated.resources.night_system
import com.liar.jmcomicplus.generated.resources.palette_amber
import com.liar.jmcomicplus.generated.resources.palette_blue
import com.liar.jmcomicplus.generated.resources.palette_bluegray
import com.liar.jmcomicplus.generated.resources.palette_brown
import com.liar.jmcomicplus.generated.resources.palette_cyan
import com.liar.jmcomicplus.generated.resources.palette_green
import com.liar.jmcomicplus.generated.resources.palette_indigo
import com.liar.jmcomicplus.generated.resources.palette_magenta
import com.liar.jmcomicplus.generated.resources.palette_orange
import com.liar.jmcomicplus.generated.resources.palette_pink
import com.liar.jmcomicplus.generated.resources.palette_purple
import com.liar.jmcomicplus.generated.resources.palette_red
import com.liar.jmcomicplus.generated.resources.palette_teal
import com.liar.jmcomicplus.generated.resources.settings_amoled
import com.liar.jmcomicplus.generated.resources.settings_amoled_hint
import com.liar.jmcomicplus.generated.resources.settings_api_endpoint
import com.liar.jmcomicplus.generated.resources.settings_appearance
import com.liar.jmcomicplus.generated.resources.settings_auto_check_in
import com.liar.jmcomicplus.generated.resources.settings_auto_check_in_hint
import com.liar.jmcomicplus.generated.resources.settings_auto_resume_reading
import com.liar.jmcomicplus.generated.resources.settings_auto_resume_reading_hint
import com.liar.jmcomicplus.generated.resources.settings_auto_check_update
import com.liar.jmcomicplus.generated.resources.settings_auto_check_update_hint
import com.liar.jmcomicplus.generated.resources.settings_border_width
import com.liar.jmcomicplus.generated.resources.settings_check_update
import com.liar.jmcomicplus.generated.resources.settings_check_update_hint
import com.liar.jmcomicplus.generated.resources.settings_concurrent_downloads
import com.liar.jmcomicplus.generated.resources.settings_current_format
import com.liar.jmcomicplus.generated.resources.settings_display
import com.liar.jmcomicplus.generated.resources.settings_download
import com.liar.jmcomicplus.generated.resources.settings_download_path
import com.liar.jmcomicplus.generated.resources.settings_download_path_default
import com.liar.jmcomicplus.generated.resources.settings_export_downloads
import com.liar.jmcomicplus.generated.resources.settings_export_downloads_hint
import com.liar.jmcomicplus.generated.resources.settings_export_done
import com.liar.jmcomicplus.generated.resources.settings_export_failed
import com.liar.jmcomicplus.generated.resources.settings_dynamic_color
import com.liar.jmcomicplus.generated.resources.settings_dynamic_color_hint
import com.liar.jmcomicplus.generated.resources.settings_font_size
import com.liar.jmcomicplus.generated.resources.settings_follow_server
import com.liar.jmcomicplus.generated.resources.settings_follow_server_hint
import com.liar.jmcomicplus.generated.resources.settings_fullscreen_layout
import com.liar.jmcomicplus.generated.resources.settings_fullscreen_off
import com.liar.jmcomicplus.generated.resources.settings_fullscreen_on
import com.liar.jmcomicplus.generated.resources.settings_image_source
import com.liar.jmcomicplus.generated.resources.settings_language
import com.liar.jmcomicplus.generated.resources.settings_language_hint
import com.liar.jmcomicplus.generated.resources.settings_network
import com.liar.jmcomicplus.generated.resources.settings_network_delay_format
import com.liar.jmcomicplus.generated.resources.settings_network_host_delay
import com.liar.jmcomicplus.generated.resources.settings_network_host_timeout
import com.liar.jmcomicplus.generated.resources.settings_network_measure
import com.liar.jmcomicplus.generated.resources.settings_network_measuring
import com.liar.jmcomicplus.generated.resources.settings_network_timeout
import com.liar.jmcomicplus.generated.resources.settings_night_dark_hint
import com.liar.jmcomicplus.generated.resources.settings_night_light_hint
import com.liar.jmcomicplus.generated.resources.settings_night_mode
import com.liar.jmcomicplus.generated.resources.settings_night_system_hint
import com.liar.jmcomicplus.generated.resources.settings_proxy
import com.liar.jmcomicplus.generated.resources.settings_reading
import com.liar.jmcomicplus.generated.resources.settings_recommended
import com.liar.jmcomicplus.generated.resources.settings_speed_limit
import com.liar.jmcomicplus.generated.resources.settings_speed_unlimited
import com.liar.jmcomicplus.generated.resources.settings_images_per_chapter
import com.liar.jmcomicplus.generated.resources.settings_text
import com.liar.jmcomicplus.generated.resources.settings_theme_color
import com.liar.jmcomicplus.generated.resources.settings_theme_color_hint
import com.liar.jmcomicplus.generated.resources.settings_update
import com.liar.jmcomicplus.generated.resources.theme_auto
import com.liar.jmcomicplus.generated.resources.theme_black
import com.liar.jmcomicplus.generated.resources.theme_gray
import com.liar.jmcomicplus.generated.resources.theme_white
import com.liar.jmcomicplus.data.network.appVersion
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.ui.widget.LocalContainerColor
import com.liar.jmcomicplus.ui.widget.LocalSettingsState
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.widget.color_picker.ThemeColorPalette
import com.liar.jmcomicplus.ui.widget.container
import com.liar.jmcomicplus.ui.widget.enhanced.EnhancedModalBottomSheet
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceItem
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceRowSwitch
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceSlider
import com.liar.jmcomicplus.ui.widget.rememberSettingsVisualState
import com.liar.jmcomicplus.ui.widget.text.TitleItem

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
private typealias ShapeResolver = @Composable (index: Int, size: Int) -> Shape

private class GroupSpec(
    val icon: ImageVector,
    val title: String,
    val initiallyExpanded: Boolean,
    val content: @Composable ColumnScope.(
        containerColor: Color,
        shapeResolver: ShapeResolver,
    ) -> Unit
)

@Composable
fun SettingsScreen(
    onCheckUpdate: () -> Unit = {},
    onOpenWallpaper: (() -> Unit)? = null,
    viewModel: SettingsViewModel = viewModel { SettingsViewModel(AppContainer.repository) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()

    val visualState = rememberSettingsVisualState(
        drawContainerShadows = true,
        borderWidth = uiState.borderWidth.dp,
    )

    val surfaceContainerLow = MaterialTheme.colorScheme.surfaceContainerLow
    val surface = MaterialTheme.colorScheme.surface

    val groups = buildList {
        if (settings.activeSource == com.liar.jmcomicplus.data.network.ComicSources.JM) {
            add(GroupSpec(Icons.Outlined.Settings, "禁漫账号", false) { color, resolver ->
                PreferenceRowSwitch(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    title = stringResource(Res.string.settings_auto_check_in),
                    subtitle = stringResource(Res.string.settings_auto_check_in_hint),
                    startIcon = Icons.Outlined.Settings,
                    shape = resolver(0, 1), containerColor = color,
                    checked = uiState.autoCheckIn, onCheckedChange = viewModel::setAutoCheckIn,
                )
            })
        }
        addAll(listOf(
        GroupSpec(Icons.Outlined.Palette, stringResource(Res.string.settings_appearance), true) { color, resolver ->
            AppearanceItems(color, resolver, uiState, viewModel, onOpenWallpaper)
        },
        GroupSpec(Icons.Outlined.DarkMode, stringResource(Res.string.settings_night_mode), false) { color, resolver ->
            NightModeItems(color, resolver, uiState, viewModel)
        },
        GroupSpec(Icons.Outlined.Settings, stringResource(Res.string.settings_display), false) { color, resolver ->
            DisplayItems(color, resolver, uiState, viewModel)
        },
        GroupSpec(Icons.Outlined.SettingsEthernet, stringResource(Res.string.settings_proxy), true) { color, resolver ->
            EmbeddedProxyItems(color, resolver)
        },
        GroupSpec(Icons.Outlined.MenuBook, stringResource(Res.string.settings_reading), false) { color, resolver ->
            ReadingItems(color, resolver, uiState, viewModel)
        },
        GroupSpec(Icons.Outlined.CloudDownload, stringResource(Res.string.settings_download), false) { color, resolver ->
            DownloadItems(color, resolver, uiState, viewModel)
        },
        GroupSpec(Icons.Outlined.SystemUpdate, stringResource(Res.string.settings_update), false) { color, resolver ->
            UpdateItems(color, resolver, uiState, viewModel, onCheckUpdate)
        },
        GroupSpec(Icons.Outlined.Translate, stringResource(Res.string.settings_text), false) { color, resolver ->
            TextItems(color, resolver, uiState, viewModel)
        },
        ))
    }

    CompositionLocalProvider(
        LocalSettingsState provides visualState,
        LocalContainerColor provides MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val listState = rememberLazyListState()
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .mouseDragScroll(Orientation.Vertical, listState),
                state = listState,
                contentPadding = PaddingValues(
                    start = 8.dp,
                    end = 8.dp,
                    top = 8.dp,
                    bottom = 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(
                    if (uiState.useFullscreenSettings) 8.dp else 2.dp,
                ),
            ) {
                if (uiState.useFullscreenSettings) {
                    groups.forEach { group ->
                        item {
                            FullscreenGroup(
                                icon = group.icon,
                                title = group.title,
                            ) {
                                group.content(this, surfaceContainerLow, ::byIndexShape)
                            }
                        }
                    }
                } else {
                    groups.forEachIndexed { index, group ->
                        item {
                            SettingGroupItem(
                                groupKey = index,
                                icon = group.icon,
                                text = group.title,
                                initialState = group.initiallyExpanded,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    group.content(this, surface, ::byIndexShape)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun byIndexShape(index: Int, size: Int): Shape = ShapeDefaults.byIndex(index, size)

@Composable
private fun FullscreenGroup(
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TitleItem(
            icon = icon,
            text = title,
            modifier = Modifier.padding(
                start = 8.dp,
                end = 8.dp,
                top = 12.dp,
                bottom = 12.dp,
            ),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun ColumnScope.AppearanceItems(
    containerColor: Color,
    shapeResolver: ShapeResolver,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onOpenWallpaper: (() -> Unit)?,
) {
    var showThemeSheet by rememberSaveable { mutableStateOf(false) }
    val size = if (onOpenWallpaper == null) 3 else 4

    PreferenceRowSwitch(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_dynamic_color),
        subtitle = stringResource(Res.string.settings_dynamic_color_hint),
        startIcon = Icons.Outlined.InvertColors,
        shape = shapeResolver(0, size),
        containerColor = containerColor,
        checked = uiState.dynamicColors,
        onCheckedChange = viewModel::setDynamicColors,
    )

    PreferenceItem(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_theme_color),
        subtitle = if (uiState.dynamicColors) {
            stringResource(Res.string.settings_theme_color_hint)
        } else {
            stringResource(Res.string.settings_current_format, localizedThemeColorName(uiState.themeColor))
        },
        enabled = !uiState.dynamicColors,
        startIcon = Icons.Outlined.Palette,
        shape = shapeResolver(1, size),
        containerColor = containerColor,
        onClick = { showThemeSheet = true },
        endContent = {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .background(
                        color = Color(uiState.themeColor),
                        shape = CircleShape,
                    )
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                    ),
            )
        },
    )

    PreferenceRowSwitch(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_amoled),
        subtitle = stringResource(Res.string.settings_amoled_hint),
        startIcon = Icons.Outlined.Brightness2,
        shape = shapeResolver(2, size),
        containerColor = containerColor,
        checked = uiState.amoledMode,
        onCheckedChange = viewModel::setAmoledMode,
    )

    if (onOpenWallpaper != null) PreferenceItem(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = "应用壁纸",
        subtitle = "使用本地图片或视频作为界面背景",
        startIcon = Icons.Outlined.Palette,
        shape = shapeResolver(3, size),
        containerColor = containerColor,
        onClick = onOpenWallpaper,
    )

    EnhancedModalBottomSheet(
        visible = showThemeSheet,
        onDismiss = { showThemeSheet = it },
        title = {
            TitleItem(
                text = stringResource(Res.string.settings_theme_color),
                icon = Icons.Outlined.Palette,
            )
        },
        confirmButton = {
            TextButton(onClick = { showThemeSheet = false }) {
                Text(stringResource(Res.string.common_done))
            }
        },
    ) {
        ThemeColorPalette(
            selectedArgb = uiState.themeColor,
            onSelect = viewModel::setThemeColor,
        )
    }
}

@Composable
private fun ColumnScope.NightModeItems(
    containerColor: Color,
    shapeResolver: ShapeResolver,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
) {
    val modes = listOf(NightMode.System, NightMode.Light, NightMode.Dark)
    modes.forEachIndexed { index, mode ->
        OptionItem(
            title = mode.nightModeLabel(),
            subtitle = when (mode) {
                NightMode.System -> stringResource(Res.string.settings_night_system_hint)
                NightMode.Light -> stringResource(Res.string.settings_night_light_hint)
                NightMode.Dark -> stringResource(Res.string.settings_night_dark_hint)
            },
            startIcon = when (mode) {
                NightMode.System -> Icons.Outlined.Devices
                NightMode.Light -> Icons.Outlined.LightMode
                NightMode.Dark -> Icons.Outlined.DarkMode
            },
            selected = uiState.nightMode == mode,
            shape = shapeResolver(index, modes.size),
            containerColor = containerColor,
            onClick = { viewModel.setNightMode(mode) },
        )
    }
}

@Composable
private fun ColumnScope.DisplayItems(
    containerColor: Color,
    shapeResolver: ShapeResolver,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
) {
    PreferenceRowSwitch(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_fullscreen_layout),
        subtitle = if (uiState.useFullscreenSettings) {
            stringResource(Res.string.settings_fullscreen_on)
        } else {
            stringResource(Res.string.settings_fullscreen_off)
        },
        startIcon = Icons.Outlined.Fullscreen,
        shape = shapeResolver(0, 3),
        containerColor = containerColor,
        checked = uiState.useFullscreenSettings,
        onCheckedChange = viewModel::setUseFullscreenSettings,
    )
    PreferenceSlider(
        modifier = Modifier.padding(horizontal = 8.dp),
        value = uiState.borderWidth,
        title = stringResource(Res.string.settings_border_width),
        icon = Icons.Outlined.BorderStyle,
        valueSuffix = " Dp",
        valueRange = 0f..1.5f,
        steps = 14,
        shape = shapeResolver(1, 2),
        containerColor = containerColor,
        onValueChange = viewModel::setBorderWidth,
    )
}

@Composable
private fun ColumnScope.UpdateItems(
    containerColor: Color,
    shapeResolver: ShapeResolver,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onCheckUpdate: () -> Unit,
) {
    PreferenceRowSwitch(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_auto_check_update),
        subtitle = stringResource(Res.string.settings_auto_check_update_hint),
        startIcon = Icons.Outlined.Update,
        shape = shapeResolver(0, 2),
        containerColor = containerColor,
        checked = uiState.autoCheckUpdate,
        onCheckedChange = viewModel::setAutoCheckUpdate,
    )
    PreferenceItem(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_check_update),
        subtitle = stringResource(Res.string.settings_check_update_hint, appVersion()),
        startIcon = Icons.Outlined.SystemUpdate,
        shape = shapeResolver(1, 2),
        containerColor = containerColor,
        onClick = onCheckUpdate,
    )
}

@Composable
private fun ColumnScope.TextItems(
    containerColor: Color,
    shapeResolver: ShapeResolver,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
) {
    var showLanguageSheet by rememberSaveable { mutableStateOf(false) }

    PreferenceItem(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_language),
        subtitle = uiState.language.languageLabel(),
        startIcon = Icons.Outlined.Language,
        shape = shapeResolver(0, 2),
        containerColor = containerColor,
        onClick = { showLanguageSheet = true },
        endContent = {
            Icon(
                imageVector = Icons.Outlined.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )

    PreferenceSlider(
        modifier = Modifier.padding(horizontal = 8.dp),
        value = uiState.fontSize,
        title = stringResource(Res.string.settings_font_size),
        icon = Icons.Outlined.FormatSize,
        valueSuffix = "x",
        valueRange = 0.8f..1.4f,
        steps = 5,
        shape = shapeResolver(1, 2),
        containerColor = containerColor,
        onValueChange = viewModel::setFontSize,
    )

    EnhancedModalBottomSheet(
        visible = showLanguageSheet,
        onDismiss = { showLanguageSheet = it },
        title = {
            TitleItem(
                text = stringResource(Res.string.settings_language),
                icon = Icons.Outlined.Language,
            )
        },
        confirmButton = {
            TextButton(onClick = { showLanguageSheet = false }) {
                Text(stringResource(Res.string.common_done))
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(
                count = AppLanguage.entries.size,
                key = { AppLanguage.entries[it].name },
            ) { index ->
                val language = AppLanguage.entries[index]
                SelectableOptionRow(
                    title = language.languageLabel(),
                    subtitle = if (language == AppLanguage.System) {
                        stringResource(Res.string.settings_language_hint)
                    } else {
                        null
                    },
                    selected = uiState.language == language,
                    shape = ShapeDefaults.byIndex(index, AppLanguage.entries.size),
                    icon = Icons.Outlined.Language,
                    onClick = {
                        viewModel.setLanguage(language)
                        showLanguageSheet = false
                    },
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.ReadingItems(
    containerColor: Color,
    shapeResolver: ShapeResolver,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
) {
    PreferenceRowSwitch(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_auto_resume_reading),
        subtitle = stringResource(Res.string.settings_auto_resume_reading_hint),
        startIcon = Icons.Outlined.MenuBook,
        shape = shapeResolver(0, 1),
        containerColor = containerColor,
        checked = uiState.autoResumeReading,
        onCheckedChange = viewModel::setAutoResumeReading,
    )
}

@Composable
private fun ColumnScope.DownloadItems(
    containerColor: Color,
    shapeResolver: ShapeResolver,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
) {
    val scope = rememberCoroutineScope()

    val exportDoneMessage = stringResource(Res.string.settings_export_done)
    val exportFailedMessage = stringResource(Res.string.settings_export_failed)
    val toastHost = com.liar.jmcomicplus.ui.widget.other.LocalToastHost.current

    PreferenceItem(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_download_path),
        subtitle = if (uiState.downloadPath.isBlank()) {
            stringResource(Res.string.settings_download_path_default)
        } else {
            uiState.downloadPath
        },
        startIcon = Icons.Outlined.Folder,
        shape = shapeResolver(0, 5),
        containerColor = containerColor,
        onClick = {
            scope.launch {
                val picked = com.liar.jmcomicplus.data.download.pickDownloadDirectory(uiState.downloadPath)
                if (picked != null) viewModel.setDownloadPath(picked)
            }
        },
    )

    PreferenceItem(
        modifier = Modifier.padding(horizontal = 8.dp),
        title = stringResource(Res.string.settings_export_downloads),
        subtitle = stringResource(Res.string.settings_export_downloads_hint),
        startIcon = Icons.Outlined.DriveFileMove,
        shape = shapeResolver(1, 5),
        containerColor = containerColor,
        onClick = {
            scope.launch {
                val target = com.liar.jmcomicplus.data.download.pickDownloadDirectory("")
                if (target != null) {
                    val exported = com.liar.jmcomicplus.di.AppContainer.downloadedLibrary
                        .exportAll(target)
                    toastHost.showToast(
                        message = if (exported) exportDoneMessage else exportFailedMessage,
                    )
                }
            }
        },
    )

    PreferenceSlider(
        modifier = Modifier.padding(horizontal = 8.dp),
        value = uiState.maxConcurrentDownloads.toFloat(),
        title = stringResource(Res.string.settings_concurrent_downloads),
        icon = Icons.Outlined.Collections,
        valueRange = 1f..MAX_DOWNLOAD_CHAPTERS.toFloat(),
        steps = MAX_DOWNLOAD_CHAPTERS - 2,
        shape = shapeResolver(2, 5),
        containerColor = containerColor,
        onValueChange = { value -> viewModel.setMaxConcurrentDownloads(value.toInt()) },
    )

    PreferenceSlider(
        modifier = Modifier.padding(horizontal = 8.dp),
        value = uiState.imageConcurrency.toFloat(),
        title = stringResource(Res.string.settings_images_per_chapter),
        icon = Icons.Outlined.Collections,
        valueRange = 1f..MAX_DOWNLOAD_IMAGES_PER_CHAPTER.toFloat(),
        steps = MAX_DOWNLOAD_IMAGES_PER_CHAPTER - 2,
        shape = shapeResolver(3, 5),
        containerColor = containerColor,
        onValueChange = { value -> viewModel.setImageConcurrency(value.toInt()) },
    )

    PreferenceSlider(
        modifier = Modifier.padding(horizontal = 8.dp),
        value = uiState.downloadSpeedLimit.toFloat(),
        title = stringResource(Res.string.settings_speed_limit),
        icon = Icons.Outlined.Speed,
        valueSuffix = " KB/s",
        valueLabel = if (uiState.downloadSpeedLimit == NO_DOWNLOAD_SPEED_LIMIT) {
            stringResource(Res.string.settings_speed_unlimited)
        } else null,
        valueRange = 0f..4096f,
        shape = shapeResolver(4, 5),
        containerColor = containerColor,
        onValueChange = { value -> viewModel.setDownloadSpeedLimit(value.toInt()) },
    )
}

@Composable
private fun NightMode.nightModeLabel(): String = when (this) {
    NightMode.System -> stringResource(Res.string.night_system)
    NightMode.Light -> stringResource(Res.string.night_light)
    NightMode.Dark -> stringResource(Res.string.night_dark)
}

@Composable
private fun AppLanguage.languageLabel(): String = when (this) {
    AppLanguage.System -> stringResource(Res.string.language_system)
    AppLanguage.ZhCn -> stringResource(Res.string.language_zhcn)
    AppLanguage.ZhTw -> stringResource(Res.string.language_zhtw)
    AppLanguage.En -> stringResource(Res.string.language_en)
}

@Composable
private fun localizedThemeColorName(argb: Long): String {
    val index = ThemeDefaults.themeColors.indexOfFirst { it.argb == argb }
    if (index < 0) return "#" + (argb and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()
    val names = listOf(
        Res.string.palette_purple,
        Res.string.palette_red,
        Res.string.palette_orange,
        Res.string.palette_amber,
        Res.string.palette_green,
        Res.string.palette_teal,
        Res.string.palette_cyan,
        Res.string.palette_blue,
        Res.string.palette_indigo,
        Res.string.palette_magenta,
        Res.string.palette_pink,
        Res.string.palette_brown,
        Res.string.palette_bluegray,
    )
    return stringResource(names[index])
}

@Composable
private fun SelectableOptionRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    shape: Shape = ShapeDefaults.center,
    icon: ImageVector? = null,
    delay: Int? = null,
    measuring: Boolean = false,
    onClick: () -> Unit,
) {
    val settingsState = LocalSettingsState.current
    PreferenceItem(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (settingsState.borderWidth > 0.dp) {
                    Modifier.border(
                        width = settingsState.borderWidth,
                        color = animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.5f)
                            } else {
                                Color.Transparent
                            },
                            label = "optionBorder",
                        ).value,
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            ),
        onClick = onClick,
        title = title,
        subtitle = subtitle,
        shape = shape,
        containerColor = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {

            LocalContainerColor.current ?: MaterialTheme.colorScheme.surfaceContainerLow
        },
        startIcon = icon,
        endContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HostDelayLabel(delay = delay, measuring = measuring)
                Icon(
                    imageVector = if (selected) {
                        Icons.Outlined.RadioButtonChecked
                    } else {
                        Icons.Outlined.RadioButtonUnchecked
                    },
                    contentDescription = if (selected) stringResource(Res.string.common_selected) else null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
    )
}

@Composable
private fun OptionItem(
    title: String,
    subtitle: String? = null,
    startIcon: ImageVector? = null,
    selected: Boolean,
    shape: Shape,
    containerColor: Color,
    onClick: () -> Unit,
) {
    val settingsState = LocalSettingsState.current
    PreferenceItem(
        onClick = onClick,
        title = title,
        subtitle = subtitle,
        startIcon = startIcon,
        shape = shape,
        containerColor = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer.copy(0.7f)
        } else {
            containerColor
        },
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .then(
                if (settingsState.borderWidth > 0.dp) {
                    Modifier.border(
                        width = settingsState.borderWidth,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.5f)
                        } else {
                            Color.Transparent
                        },
                        shape = shape,
                    )
                } else {
                    Modifier
                }
            ),
        endContent = {
            Icon(
                imageVector = if (selected) {
                    Icons.Outlined.RadioButtonChecked
                } else {
                    Icons.Outlined.RadioButtonUnchecked
                },
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        },
    )
}

@Composable
private fun hostDelaySubtitle(label: String, delay: Int?): String = when {
    delay == null -> label
    delay < 0 -> stringResource(Res.string.settings_network_host_timeout, label)
    else -> stringResource(Res.string.settings_network_host_delay, label, delay)
}

@Composable
private fun HostDelayLabel(delay: Int?, measuring: Boolean) {
    val text = when {
        delay == null -> if (measuring) "…" else ""
        delay < 0 -> stringResource(Res.string.settings_network_timeout)
        else -> stringResource(Res.string.settings_network_delay_format, delay)
    }
    if (text.isEmpty()) return
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = when {
            delay == null -> MaterialTheme.colorScheme.onSurfaceVariant
            delay < 0 -> MaterialTheme.colorScheme.error
            delay <= 300 -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.padding(end = 10.dp),
    )
}

private fun currentApiLabel(url: String): String =
    url.removePrefix("https://").removePrefix("http://").trimEnd('/')
