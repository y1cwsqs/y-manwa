package com.liar.jmcomicplus

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.network.ComicSources
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.data.update.UpdateState
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.ui.navigation.AppNavHost
import com.liar.jmcomicplus.ui.navigation.PICA_WEB_SOURCE
import com.liar.jmcomicplus.ui.navigation.contentSourceName
import com.liar.jmcomicplus.ui.platform.SystemBarStyleEffect
import com.liar.jmcomicplus.ui.platform.applyAppLocale
import com.liar.jmcomicplus.ui.sourcepicker.ContentSourcePickerScreen
import com.liar.jmcomicplus.ui.startup.StartupLineScreen
import com.liar.jmcomicplus.ui.theme.JMComicPlusTheme
import com.liar.jmcomicplus.ui.theme.resolveDarkTheme
import com.liar.jmcomicplus.ui.wallpaper.AppWallpaperLayer
import com.liar.jmcomicplus.ui.wallpaper.LocalAppWallpaper
import com.liar.jmcomicplus.ui.wallpaper.LocalWallpaperScrim
import com.liar.jmcomicplus.ui.wallpaper.supportsAppWallpaper

@Composable
fun App(
    modifier: Modifier = Modifier,
    appViewModel: AppViewModel = viewModel {
        AppViewModel(AppContainer.repository, AppContainer.updateRepository)
    },
) {
    val startupNavigation = viewModel { StartupNavigation() }
    val settings by appViewModel.settings.collectAsStateWithLifecycle()
    val updateState = appViewModel.updateState.collectAsStateWithLifecycle().value
    var automaticUpdateAnnounced by rememberSaveable { mutableStateOf(false) }
    val darkTheme = settings.resolveDarkTheme(isSystemInDarkTheme())
    val density = LocalDensity.current

    LaunchedEffect(settings.language) {
        applyAppLocale(settings.language.languageTag)
    }

    val supportsProxy = ProxyController.state.value.supported
    LaunchedEffect(Unit) {
        // Keep legacy mirrors out of Manwa requests when that source opens.
        val official = ManwaApi.lines.first().baseUrl
        AppContainer.repository.updateSettings {
            it.copy(
                manwaHost = official,
                manwaUseProxy = supportsProxy,
                proxyEnabled = it.proxyEnabled && supportsProxy,
            )
        }
        ManwaApi.configure(official, supportsProxy)
        if (supportsProxy) ProxyController.ensureStarted()
    }

    val scaledDensity = Density(
        density = density.density,
        fontScale = density.fontScale * settings.fontSize,
    )

    JMComicPlusTheme(settings = settings, darkTheme = darkTheme) {
        CompositionLocalProvider(
            LocalDensity provides scaledDensity,
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
            LocalAppWallpaper provides settings.appWallpaper?.takeIf { supportsAppWallpaper && it.isLocalDocument() },
            LocalWallpaperScrim provides settings.wallpaperScrim,
        ) {

            SystemBarStyleEffect(isDark = darkTheme)

            var stage by startupNavigation.stage
            fun enterSource(id: String) {
                AppContainer.repository.updateSettings { it.copy(activeSource = id) }
                stage = StartupStage.Home
            }
            fun selectSource(id: String) {
                if (supportsProxy || id in sourcesRequiringBuiltInProxy) {
                    stage = StartupStage.Node(id)
                } else {
                    enterSource(id)
                }
            }

            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                if (stage != StartupStage.Home) AppWallpaperLayer(Modifier.matchParentSize())
                when (val currentStage = stage) {
                    is StartupStage.Node -> key(currentStage) {
                        StartupLineScreen(
                            sourceName = contentSourceName(currentStage.sourceId),
                            onBack = { if (stage === currentStage) stage = StartupStage.Source },
                            onVerified = {
                                if (stage === currentStage) enterSource(currentStage.sourceId)
                            },
                        )
                    }
                    StartupStage.Source -> ContentSourcePickerScreen(
                        currentSourceId = settings.activeSource.ifBlank { ComicSources.MANWA },
                        usage = settings.sourceUsageSeconds,
                        sourceOrder = settings.sourceOrder,
                        onSourceOrderChange = { order -> AppContainer.repository.updateSettings { it.copy(sourceOrder = order) } },
                        onConfirm = ::selectSource,
                    )
                    StartupStage.Home -> AppNavHost(
                        onReturnToSourcePicker = { stage = StartupStage.Source },
                        onSelectSource = ::selectSource,
                        modifier = Modifier.fillMaxSize(),
                        updateState = if (automaticUpdateAnnounced) UpdateState.Idle else updateState,
                        onAutomaticUpdateAnnounced = { automaticUpdateAnnounced = true },
                    )
                }
            }
        }
    }
}

// Keep the stage across Activity recreation, not across process death: a new process must
// pass through the startup gate again before any proxy-required source opens.
private class StartupNavigation : ViewModel() {
    val stage = mutableStateOf<StartupStage>(StartupStage.Source)
}

private sealed interface StartupStage {
    data object Source : StartupStage
    class Node(val sourceId: String) : StartupStage
    data object Home : StartupStage
}

// These sources' existing clients cannot operate without the built-in proxy.
private val sourcesRequiringBuiltInProxy = setOf(
    ComicSources.BAOZI,
    ComicSources.HIPMH,
    ComicSources.MANGABALL,
    ComicSources.MANGA18FX,
    ComicSources.WNACG,
    ComicSources.NICECAT,
    ComicSources.NOYMANGA,
    PICA_WEB_SOURCE,
)
