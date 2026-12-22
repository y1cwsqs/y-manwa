package com.liar.jmcomicplus.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.liar.jmcomicplus.data.model.AppLanguage
import com.liar.jmcomicplus.data.model.MAX_DOWNLOAD_CHAPTERS
import com.liar.jmcomicplus.data.model.MAX_DOWNLOAD_IMAGES_PER_CHAPTER
import com.liar.jmcomicplus.data.model.NO_DOWNLOAD_SPEED_LIMIT
import com.liar.jmcomicplus.data.model.NightMode
import com.liar.jmcomicplus.data.model.ThemeDefaults
import com.liar.jmcomicplus.data.network.JmApiConstants
import com.liar.jmcomicplus.data.network.httpClient
import com.liar.jmcomicplus.data.repository.ComicRepository
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.head
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

data class SettingsUiState(
    val nightMode: NightMode = NightMode.System,
    val dynamicColors: Boolean = false,
    val themeColor: Long = ThemeDefaults.PurpleSeed,
    val amoledMode: Boolean = false,
    val useFullscreenSettings: Boolean = false,
    val fontSize: Float = 1f,
    val borderWidth: Float = 0f,

    val apiBaseUrl: String = "",
    val apiHosts: List<String> = JmApiConstants.DefaultApiHosts,

    val imageSource: String = "",

    val imageHostCandidates: List<String> = emptyList(),
    val remoteImageHost: String = "",
    val isLoggedIn: Boolean = false,

    val autoCheckUpdate: Boolean = true,

    val language: AppLanguage = AppLanguage.System,

    val autoResumeReading: Boolean = true,

    val autoCheckIn: Boolean = true,

    val downloadPath: String = "",

    val maxConcurrentDownloads: Int = MAX_DOWNLOAD_CHAPTERS,
    val imageConcurrency: Int = MAX_DOWNLOAD_IMAGES_PER_CHAPTER,

    val downloadSpeedLimit: Int = NO_DOWNLOAD_SPEED_LIMIT,

    val hostDelays: Map<String, Int> = emptyMap(),

    val measuringHosts: Boolean = false,
)

class SettingsViewModel(
    private val repository: ComicRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.settings,
        _uiState,
    ) { settings, local ->
        local.copy(
            nightMode = settings.nightMode,
            dynamicColors = settings.dynamicColors,
            themeColor = settings.themeColor,
            amoledMode = settings.amoledMode,
            useFullscreenSettings = settings.useFullscreenSettings,
            fontSize = settings.fontSize,
            borderWidth = settings.borderWidth,
            apiBaseUrl = settings.apiBaseUrl,
            imageSource = settings.imageSource,
            remoteImageHost = settings.remoteImageHost,
            isLoggedIn = settings.isLoggedIn,
            autoCheckUpdate = settings.autoCheckUpdate,
            language = settings.language,
            autoResumeReading = settings.autoResumeReading,
            autoCheckIn = settings.autoCheckIn,
            downloadPath = settings.downloadPath,
            maxConcurrentDownloads = settings.maxConcurrentDownloads,
            imageConcurrency = settings.imageConcurrency,
            downloadSpeedLimit = settings.downloadSpeedLimit,
            imageHostCandidates = buildList {
                if (settings.remoteImageHost.isNotBlank()) add(settings.remoteImageHost)
                addAll(JmApiConstants.DefaultImageHosts)
            }.distinct(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(
            apiBaseUrl = repository.settings.value.apiBaseUrl,
            imageSource = repository.settings.value.imageSource,
            remoteImageHost = repository.settings.value.remoteImageHost,
            imageHostCandidates = buildList {
                if (repository.settings.value.remoteImageHost.isNotBlank()) {
                    add(repository.settings.value.remoteImageHost)
                }
                addAll(JmApiConstants.DefaultImageHosts)
            }.distinct(),
        ),
    )

    fun setNightMode(mode: NightMode) {
        repository.updateSettings { it.copy(nightMode = mode) }
    }

    fun setDynamicColors(enabled: Boolean) {
        repository.updateSettings { it.copy(dynamicColors = enabled) }
    }

    fun setThemeColor(argb: Long) {
        repository.updateSettings { it.copy(themeColor = argb) }
    }

    fun setAmoledMode(enabled: Boolean) {
        repository.updateSettings { it.copy(amoledMode = enabled) }
    }

    fun setUseFullscreenSettings(enabled: Boolean) {
        repository.updateSettings { it.copy(useFullscreenSettings = enabled) }
    }

    fun setFontSize(value: Float) {
        repository.updateSettings { it.copy(fontSize = value) }
    }

    fun setBorderWidth(value: Float) {
        repository.updateSettings { it.copy(borderWidth = value) }
    }

    fun setApiBaseUrl(url: String) {
        repository.setApiBaseUrl(url)
    }

    fun setImageSource(source: String) {
        repository.setImageSource(source)
    }

    fun setAutoCheckUpdate(enabled: Boolean) {
        repository.updateSettings { it.copy(autoCheckUpdate = enabled) }
    }

    fun setLanguage(language: AppLanguage) {
        repository.updateSettings { it.copy(language = language) }
    }

    fun setAutoResumeReading(enabled: Boolean) {
        repository.updateSettings { it.copy(autoResumeReading = enabled) }
    }

    fun setAutoCheckIn(enabled: Boolean) {
        repository.updateSettings { it.copy(autoCheckIn = enabled) }
    }

    fun setDownloadPath(path: String) {
        repository.updateSettings { it.copy(downloadPath = path) }
    }

    fun setMaxConcurrentDownloads(count: Int) {
        repository.updateSettings { it.copy(maxConcurrentDownloads = count.coerceIn(1, MAX_DOWNLOAD_CHAPTERS)) }
    }

    fun setImageConcurrency(count: Int) {
        repository.updateSettings { it.copy(imageConcurrency = count.coerceIn(1, MAX_DOWNLOAD_IMAGES_PER_CHAPTER)) }
    }

    fun setDownloadSpeedLimit(limitKBPerSecond: Int) {
        repository.updateSettings { it.copy(downloadSpeedLimit = limitKBPerSecond.coerceAtLeast(0)) }
    }

    fun measureHosts() {
        if (_uiState.value.measuringHosts) return
        viewModelScope.launch {
            _uiState.update { it.copy(measuringHosts = true) }
            val client = httpClient {
                install(HttpTimeout) {
                    requestTimeoutMillis = 6_000
                    connectTimeoutMillis = 6_000
                    socketTimeoutMillis = 6_000
                }
            }
            try {
                val state = uiState.value
                val targets = (state.apiHosts + state.imageHostCandidates).distinct()
                val results = coroutineScope {
                    targets.map { host ->
                        async(Dispatchers.Default) { host to pingHost(client, host) }
                    }.awaitAll().toMap()
                }
                _uiState.update {
                    it.copy(hostDelays = it.hostDelays + results, measuringHosts = false)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(measuringHosts = false) }
            } finally {
                runCatching { client.close() }
            }
        }
    }

    private suspend fun pingHost(client: HttpClient, host: String): Int {
        val base = host.trim()
        if (base.isBlank()) return -1
        val url = if (base.startsWith("http://") || base.startsWith("https://")) {
            base.trimEnd('/') + "/"
        } else {
            "https://$base/"
        }
        return try {
            val mark = TimeSource.Monotonic.markNow()
            client.head(url)
            mark.elapsedNow().inWholeMilliseconds.toInt().coerceAtLeast(1)
        } catch (e: Exception) {
            -1
        }
    }

    fun logout() {
        repository.logout()
    }
}

fun SettingsUiState.themeColorName(): String =
    ThemeDefaults.themeColors.firstOrNull { it.argb == themeColor }?.name
        ?: "#" + (themeColor and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()
