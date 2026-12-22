package com.liar.jmcomicplus

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.data.update.UpdateState
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.ui.navigation.AppNavHost
import com.liar.jmcomicplus.ui.platform.SystemBarStyleEffect
import com.liar.jmcomicplus.ui.platform.applyAppLocale
import com.liar.jmcomicplus.ui.sourcepicker.ContentSourcePickerScreen
import com.liar.jmcomicplus.ui.startup.StartupLineScreen
import com.liar.jmcomicplus.ui.theme.JMComicPlusTheme
import com.liar.jmcomicplus.ui.theme.resolveDarkTheme
import com.liar.jmcomicplus.ui.navigation.BAOZI_MANGA_SOURCE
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
        // Drop legacy mirrors before the source picker can perform any Manwa request.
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
            LocalAppWallpaper provides settings.appWallpaper?.takeIf { supportsAppWallpaper && it.isLocalDocument() },
            LocalWallpaperScrim provides settings.wallpaperScrim,
        ) {

            SystemBarStyleEffect(isDark = darkTheme)

            var stage by remember { mutableStateOf(if (supportsProxy) StartupStage.Node else StartupStage.Source) }
            var startupProxyVerified by remember { mutableStateOf(!supportsProxy) }
            fun enterSource(id: String) {
                AppContainer.repository.updateSettings { it.copy(activeSource = id) }
                stage = StartupStage.Home
            }

            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                if (stage != StartupStage.Home) AppWallpaperLayer(Modifier.matchParentSize())
                when (stage) {
                    StartupStage.Node -> StartupLineScreen(
                        onEnter = { startupProxyVerified = true; stage = StartupStage.Source },
                        onEnterBaozi = { enterSource(BAOZI_MANGA_SOURCE) },
                    )
                    StartupStage.Source -> ContentSourcePickerScreen(
                        currentSourceId = settings.activeSource.ifBlank { "manwa" },
                        usage = settings.sourceUsageSeconds,
                        sourceOrder = settings.sourceOrder,
                        onSourceOrderChange = { order -> AppContainer.repository.updateSettings { it.copy(sourceOrder = order) } },
                        onDismiss = if (supportsProxy) ({ stage = StartupStage.Node }) else null,
                        onChooseProxyNode = if (supportsProxy) ({ stage = StartupStage.Node }) else null,
                        onConfirm = { id ->
                            if (startupProxyVerified || id == BAOZI_MANGA_SOURCE) enterSource(id)
                            else stage = StartupStage.Node
                        },
                    )
                    StartupStage.Home -> AppNavHost(
                        onReturnToSourcePicker = { stage = StartupStage.Source },
                        modifier = Modifier.fillMaxSize(),
                        updateState = if (automaticUpdateAnnounced) UpdateState.Idle else updateState,
                        onAutomaticUpdateAnnounced = { automaticUpdateAnnounced = true },
                    )
                }
            }
        }
    }
}

private enum class StartupStage { Node, Source, Home }
