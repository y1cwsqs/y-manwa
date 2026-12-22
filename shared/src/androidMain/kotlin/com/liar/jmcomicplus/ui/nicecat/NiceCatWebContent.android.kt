package com.liar.jmcomicplus.ui.nicecat

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController as WebViewProxyController
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController
import com.liar.jmcomicplus.proxy.ProxyUiState
import java.util.concurrent.Executor

private sealed interface OfficialWebRoute {
    data object Direct : OfficialWebRoute
    data class Embedded(val port: Int) : OfficialWebRoute
}

private fun supportsOfficialWebFeature(feature: String): Boolean =
    runCatching { WebViewFeature.isFeatureSupported(feature) }.getOrDefault(false)

private fun ProxyUiState.canBrowseOfficialWeb(port: Int): Boolean =
    enabled && running && !busy && !measuring && this.port == port && selectedNode.isNotBlank()

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun OfficialWebContent(
    request: OfficialWebPage,
    requestVersion: Int,
    isTopmost: Boolean,
    modifier: Modifier,
) {
    val site = request.site
    if (!remember { supportsOfficialWebFeature(WebViewFeature.MULTI_PROFILE) }) {
        OfficialWebExternalView(request, modifier, "当前 Android WebView 不支持独立会话，请更新 WebView 后重试。")
        return
    }

    val supportsProxy = remember { supportsOfficialWebFeature(WebViewFeature.PROXY_OVERRIDE) }
    if (site.directOnly && !supportsProxy) {
        OfficialWebExternalView(request, modifier, "当前 Android WebView 无法单独设置直连，请使用系统浏览器打开包子漫画。")
        return
    }
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val proxy by ProxyController.state.collectAsStateWithLifecycle()
    val proxyRequested = !site.directOnly && (settings.proxyEnabled || proxy.enabled)
    // Disabling the proxy must not silently reconnect an open proxied browser directly.
    var hasRequiredProxy by remember(site) { mutableStateOf(proxyRequested) }
    SideEffect { if (proxyRequested) hasRequiredProxy = true }
    val requireProxy = site.requiresProxy(proxyRequested, hasRequiredProxy)
    val route = when {
        !requireProxy -> OfficialWebRoute.Direct
        supportsProxy && proxy.enabled && proxy.running && proxy.port in 1..65535 -> OfficialWebRoute.Embedded(proxy.port)
        else -> null
    }
    var attempt by remember(site) { mutableIntStateOf(0) }
    val session = remember(site, route, attempt) { route?.let { OfficialWebSession(site, it) } }

    // Only the selected source's home should own this process-wide WebView override.
    DisposableEffect(session) {
        val handler = Handler(Looper.getMainLooper())
        val executor = Executor { handler.post(it) }
        var installed: WebViewProxyController? = null
        if (session != null && (site.directOnly || session.route is OfficialWebRoute.Embedded)) {
            runCatching {
                val controller = WebViewProxyController.getInstance()
                val builder = ProxyConfig.Builder().removeImplicitRules()
                val config = when (val route = session.route) {
                    // Explicit DIRECT applies to the entire page, including images on other HTTPS hosts.
                    OfficialWebRoute.Direct -> builder.addDirect().build()
                    // No DIRECT fallback, including when the core stops or changes port.
                    is OfficialWebRoute.Embedded -> builder.addProxyRule("http://127.0.0.1:${route.port}").build()
                }
                controller.setProxyOverride(config, executor) { session.confirmRoute() }
                installed = controller
            }.onFailure { session.routeFailed = true }
        }
        onDispose {
            // This override is process-wide. Disable this WebView's network before releasing it.
            session?.stop()
            installed?.let { runCatching { it.clearProxyOverride(executor) {} } }
        }
    }

    val canBrowse = session?.routeReady == true && when (route) {
        is OfficialWebRoute.Embedded -> proxy.canBrowseOfficialWeb(route.port)
        OfficialWebRoute.Direct -> !site.proxyOnly
        null -> false
    }
    val selectedNode = proxy.selectedNode.takeIf { route is OfficialWebRoute.Embedded }
    var retryAfterRestart by remember(request, requestVersion) { mutableStateOf<String?>(null) }
    LaunchedEffect(session, session?.view, canBrowse, selectedNode, request, requestVersion) {
        if (session?.view == null) return@LaunchedEffect
        if (!canBrowse || !session.canLoad()) {
            session.interrupt()
        } else {
            if (session.openShortcut(request, requestVersion, selectedNode, retryAfterRestart)) retryAfterRestart = null
        }
    }
    BackHandler(enabled = isTopmost && canBrowse && session?.hasHistory == true) {
        session?.goBack()
    }

    if (session?.profileFailed == true) {
        OfficialWebExternalView(request, modifier, "无法建立 ${site.title} 独立会话。")
        return
    }

    val status = when {
        site.proxyOnly && !proxyRequested -> "请先在 App 设置中开启内置代理，再连接一条可用线路。"
        !proxyRequested && hasRequiredProxy -> "内置代理已关闭，当前官网页面不会自动直连。可重新开启代理，或退出后重新进入。"
        requireProxy && !supportsProxy -> "当前 Android WebView 不支持内置代理，不会自动直连。"
        session?.routeFailed == true -> if (site.directOnly) "无法为官网设置直连。" else "无法为官网设置内置代理，不会自动直连。"
        requireProxy && proxy.measuring -> "内置代理正在测速，官网加载已暂停。"
        requireProxy && (proxy.busy || session?.routeReady == false) -> "正在连接内置代理…"
        requireProxy && !canBrowse -> "内置代理未就绪，请检查线路设置，不会自动直连。"
        else -> session?.problem
    }
    val waitingForProxy = proxyRequested && supportsProxy && session?.routeFailed != true &&
        (proxy.busy || proxy.measuring || session?.routeReady == false)
    if (status != null && session?.view == null && !canBrowse && !waitingForProxy && session?.routeFailed != true) {
        OfficialWebExternalView(request, modifier, status)
        return
    }

    val uriHandler = LocalUriHandler.current
    var externalFailed by remember(request, requestVersion, status) { mutableStateOf(false) }
    Column(modifier.fillMaxSize()) {
        if (status != null) {
            Text(status, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
            if (waitingForProxy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Row(Modifier.padding(horizontal = 8.dp)) {
                    TextButton(
                        enabled = canBrowse || session?.routeFailed == true,
                        onClick = {
                            session?.let {
                                if (it.routeFailed || it.rendererFailed) {
                                    retryAfterRestart = it.retryUrl
                                    attempt++
                                } else it.open(it.retryUrl ?: request.url)
                            }
                        },
                    ) { Text("重试") }
                    if (site.allowsExternalBrowser) TextButton(onClick = {
                        val url = (session?.retryUrl ?: request.url).takeIf(site::allows)
                        externalFailed = url == null || runCatching { uriHandler.openUri(url) }.isFailure
                    }) { Text("用系统浏览器打开") }
                }
                if (requireProxy && site.allowsExternalBrowser) {
                    Text("系统浏览器不会使用 App 的内置代理。", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
                }
                if (externalFailed) {
                    Text("无法打开系统浏览器。", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
                }
            }
        } else if (session?.loading == true || session?.view == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        if (session?.routeReady == true && !session.rendererFailed) key(session) {
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = session::createView,
                onRelease = session::releaseView,
            )
        }
    }
}

private class OfficialWebSession(private val site: OfficialWebSite, val route: OfficialWebRoute) {
    @Volatile private var active = true
    @Volatile private var proxyInstalled = false
    var routeReady by mutableStateOf(route == OfficialWebRoute.Direct && !site.directOnly)
        private set
    var routeFailed by mutableStateOf(false)
    var profileFailed by mutableStateOf(false)
        private set
    var rendererFailed by mutableStateOf(false)
        private set
    var view by mutableStateOf<WebView?>(null)
        private set
    var hasHistory by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    var retryUrl: String? = null
        private set
    private var lastShortcut: Pair<OfficialWebPage, Int>? = null
    private var lastNode: String? = null

    fun confirmRoute() {
        if (!active) return
        proxyInstalled = true
        routeReady = true
    }

    // shouldInterceptRequest also checks live state off the UI thread; it does not rely on recomposition.
    fun canLoad(): Boolean {
        if (!active) return false
        val proxy = ProxyController.state.value
        return when (route) {
            OfficialWebRoute.Direct -> if (site.directOnly) proxyInstalled
                else !site.proxyOnly && !proxy.enabled && !AppContainer.repository.settings.value.proxyEnabled
            is OfficialWebRoute.Embedded -> proxyInstalled && proxy.canBrowseOfficialWeb(route.port)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION") // Disable form data and legacy file-origin access on supported older releases.
    fun createView(context: Context): WebView = WebView(context).apply {
        val isolated = runCatching {
            // Set the dedicated profile before any other WebView call; never load in the default profile.
            WebViewCompat.setProfile(this, site.profileName)
            val profile = WebViewCompat.getProfile(this)
            check(profile.name == site.profileName)
            profile.cookieManager.setAcceptThirdPartyCookies(this, false)
            if (Build.VERSION.SDK_INT >= 24) {
                // Do not let a service worker make background requests outside this WebView's gated route.
                profile.serviceWorkerController.serviceWorkerWebSettings.apply {
                    blockNetworkLoads = true
                    allowFileAccess = false
                    allowContentAccess = false
                }
            }
        }.isSuccess
        if (!isolated) {
            profileFailed = true
            return@apply
        }

        if (Build.VERSION.SDK_INT >= 26) {
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        settings.apply {
            javaScriptEnabled = true // Only the website's own JavaScript; no injected scripts or native bridge.
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            // A normal link's target=_blank stays in this view under the same navigation policy.
            setSupportMultipleWindows(false)
            saveFormData = false
        }
        setDownloadListener { _, _, _, _, _ ->
            fail("已阻止官网触发的下载；App 不会保存该文件。")
        }
        webViewClient = PageClient()
        view = this
    }

    fun releaseView(released: WebView) {
        if (view === released) view = null
        if (!rendererFailed) released.stopLoading()
        released.destroy()
    }

    fun stop() {
        active = false
        if (!rendererFailed) view?.apply {
            settings.blockNetworkLoads = true
            stopLoading()
        }
    }

    fun interrupt() {
        if (rendererFailed) return
        if (loading) fail("官网加载已暂停，请在线路就绪后重试。")
        view?.stopLoading()
    }

    fun openShortcut(request: OfficialWebPage, version: Int, node: String?, retryAfterRestart: String?): Boolean {
        if (request.site != site) return false
        if (lastNode != null && lastNode != node) interrupt()
        lastNode = node
        val shortcut = request to version
        if (lastShortcut == shortcut || !open(retryAfterRestart ?: request.url)) return false
        lastShortcut = shortcut
        return true
    }

    fun open(url: String): Boolean {
        val current = view ?: return false
        if (!canLoad() || rendererFailed || !site.allows(url)) return false
        retryUrl = url
        problem = null
        loading = true
        // Retry and shortcuts are fresh GETs, not a resubmission of the website's previous form.
        current.loadUrl(url)
        return true
    }

    fun goBack() {
        val current = view ?: return
        if (!rendererFailed && canLoad() && current.hasOfficialBackEntry()) current.goBack()
    }

    private fun WebView.hasOfficialBackEntry(): Boolean {
        if (!canGoBack()) return false
        val history = copyBackForwardList()
        return history.getItemAtIndex(history.currentIndex - 1)?.url?.let(site::allows) == true
    }

    private fun fail(message: String) {
        loading = false
        problem = message
    }

    private inner class PageClient : WebViewClient() {
        private fun isAllowed(url: Uri, mainFrame: Boolean): Boolean {
            if (mainFrame) return site.allows(url.toString())
            return when (url.scheme) {
                "https" -> !url.host.isNullOrEmpty() && url.userInfo == null // Allow HTTPS assets such as images hosted by a CDN.
                "data", "blob" -> true // Browser-local resources, not network requests.
                "about" -> url.toString() in setOf("about:blank", "about:srcdoc")
                else -> false
            }
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!canLoad()) return true
            if (isAllowed(request.url, request.isForMainFrame)) return false
            if (request.isForMainFrame) fail("已阻止打开非 ${site.title} 官网地址。")
            return true
        }

        @Suppress("OVERRIDE_DEPRECATION") // API 23 does not identify document navigation frame type here.
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
            if (!canLoad()) return true
            if (site.allows(url)) return false
            fail("已阻止打开非 ${site.title} 官网地址。")
            return true
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            if (canLoad() && isAllowed(request.url, request.isForMainFrame)) null
            else WebResourceResponse("text/plain", "UTF-8", null)

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            when {
                !canLoad() -> {
                    fail("官网加载已暂停，请在线路就绪后重试。")
                    view.stopLoading()
                }
                !site.allows(url) -> {
                    fail("已阻止打开非 ${site.title} 官网地址。")
                    view.stopLoading()
                }
                else -> {
                    retryUrl = url
                    problem = null
                    loading = true
                    hasHistory = view.hasOfficialBackEntry()
                }
            }
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            hasHistory = view.hasOfficialBackEntry()
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (view.url == url) {
                hasHistory = view.hasOfficialBackEntry()
                loading = false
                if (problem == null && canLoad() && site.allows(url)) {
                    picaRegisterHighlight(site)?.let { view.evaluateJavascript(it, null) }
                }
            }
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            if (error.url == retryUrl || error.url == view.url) {
                fail("官网证书验证失败，已中止连接。")
                view.stopLoading()
            }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame || problem != null) return
            fail(when (error.errorCode) {
                ERROR_FAILED_SSL_HANDSHAKE -> "官网证书验证失败，已中止连接。"
                ERROR_TIMEOUT -> if (site.directOnly) "直连官网超时，请检查网络后重试。" else "连接官网超时，请检查网络或代理线路后重试。"
                else -> if (site.directOnly) "无法直连官网，请检查网络后重试。" else "无法加载官网，请检查网络或代理线路后重试。"
            })
        }

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            if (!request.isForMainFrame || problem != null) return
            fail(when (response.statusCode) {
                404 -> "官网未找到此页面，可从官网首页重新查找。"
                else -> "官网暂时无法打开此页面（HTTP ${response.statusCode}）。"
            })
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            rendererFailed = true
            hasHistory = false
            fail("官网页面已停止运行，请重试。")
            return true
        }
    }
}
