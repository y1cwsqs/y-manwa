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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.ui.navigation.AppNavHost
import com.liar.jmcomicplus.ui.platform.SystemBarStyleEffect
import com.liar.jmcomicplus.ui.platform.applyAppLocale
import com.liar.jmcomicplus.ui.sourcepicker.ContentSourcePickerScreen
import com.liar.jmcomicplus.ui.theme.JMComicPlusTheme
import com.liar.jmcomicplus.ui.theme.resolveDarkTheme
import kotlinx.coroutines.launch

@Composable
fun App(
    modifier: Modifier = Modifier,
    appViewModel: AppViewModel = viewModel {
        AppViewModel(AppContainer.repository, AppContainer.updateRepository)
    },
) {
    val settings by appViewModel.settings.collectAsStateWithLifecycle()
    val updateState = appViewModel.updateState.collectAsStateWithLifecycle().value
    val darkTheme = settings.resolveDarkTheme(isSystemInDarkTheme())
    val density = LocalDensity.current

    LaunchedEffect(settings.language) {
        applyAppLocale(settings.language.languageTag)
    }

    // 静默初始化：默认走可用线路 + 内置代理，全程不弹出线路选择页。
    LaunchedEffect(Unit) {
        val current = AppContainer.repository.settings.value.manwaHost
        val autoSelect = AppContainer.repository.settings.value.manwaAutoSelect
        // 未设置时用首条可用线路占位（manwa.me 已不可直连，避免首屏空等超时）
        val host = current.ifBlank { ManwaApi.lines.first().baseUrl }
        AppContainer.repository.updateSettings {
            it.copy(
                manwaHost = host,
                manwaUseProxy = true,
                proxyEnabled = true,
            )
        }
        ManwaApi.configure(host, true)
        ProxyController.ensureStarted()

        // 后台静默测速：自动优选开→取最低延迟；关→从可达线路里随机挑一条。
        launch {
            val delays = ManwaApi.measureAllLines()
            val available = delays.filterValues { it > 0 }
            if (available.isNotEmpty()) {
                val pick = if (autoSelect) {
                    available.minByOrNull { it.value }?.key
                } else {
                    available.keys.random()
                }
                if (pick != null) {
                    AppContainer.repository.updateSettings { it.copy(manwaHost = pick) }
                    ManwaApi.configure(pick, true)
                }
            }
        }
    }

    // 静默选节点：代理节点列表就绪后，从香港节点中随机挑一个（无香港节点则全量随机）。
    val proxyState by ProxyController.state.collectAsStateWithLifecycle()
    var nodePicked by remember { mutableStateOf(false) }
    LaunchedEffect(proxyState.nodes) {
        if (!nodePicked && proxyState.nodes.isNotEmpty()) {
            nodePicked = true
            // 只从真实节点中随机，排除「自动选择/故障转移」这类策略组。
            val realNodes = proxyState.nodes.filter { !it.isGroup }
            val pool = realNodes
                .filter { it.name.contains("香港") }
                .ifEmpty { realNodes }
            if (pool.isNotEmpty()) {
                val pick = pool.random()
                ProxyController.selectNode(pick.name)
                AppContainer.repository.updateSettings {
                    it.copy(proxySelectedNode = pick.name, proxyDefaultApplied = true)
                }
            }
        }
    }

    val scaledDensity = Density(
        density = density.density,
        fontScale = density.fontScale * settings.fontSize,
    )

    JMComicPlusTheme(settings = settings, darkTheme = darkTheme) {
        CompositionLocalProvider(LocalDensity provides scaledDensity) {

            SystemBarStyleEffect(isDark = darkTheme)

            // 启动流程：0=选择内容（点漫蛙弹线路层）→ 1=进入主页
            var stage by remember { mutableStateOf(0) }

            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                when (stage) {
                    0 -> ContentSourcePickerScreen(
                        currentSourceId = settings.activeSource.ifBlank { "manwa" },
                        onConfirm = { id ->
                            // 记住用户选的源，主页与详情/阅读器据此分发。
                            AppContainer.repository.updateSettings { it.copy(activeSource = id) }
                            stage = 1
                        },
                    )
                    else -> AppNavHost(
                        modifier = Modifier.fillMaxSize(),
                        updateState = updateState,
                    )
                }
            }
        }
    }
}
