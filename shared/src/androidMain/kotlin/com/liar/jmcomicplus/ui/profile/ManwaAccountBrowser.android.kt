package com.liar.jmcomicplus.ui.profile

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController as WebViewProxyController
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.liar.jmcomicplus.data.network.manwa.ManwaApi
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController
import java.util.concurrent.Executor

private const val ACCOUNT_WEBVIEW_PROFILE = "manwa-official-account"
private val officialHost = Uri.parse(ManwaApi.OFFICIAL_ORIGIN).host

private fun Uri.isOfficialManwaOrigin(): Boolean =
    scheme == "https" && host == officialHost && userInfo == null && (port == -1 || port == 443)

// Read only a status marker maintained by the official page. Never return credentials, cookies or user IDs.
private val pageStatusScript = """
    (function () {
        if (location.origin !== '${ManwaApi.OFFICIAL_ORIGIN}') return 'unknown';
        const path = location.pathname;
        const user = String(window.pub_user_id);
        if (path === '/ucenter' && /^[1-9][0-9]*$/.test(user)) return 'signed-in';
        if ((path === '/login' || path === '/login.html') && user === '0' &&
            document.querySelector('input#txt_username[name="username"]') &&
            document.querySelector('input#txt_password[type="password"]') &&
            document.querySelector('input[name="captcha"]')) return 'guest';
        return 'unknown';
    })()
""".trimIndent()

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal actual fun ManwaAccountBrowser(onDismiss: () -> Unit, onStatus: (ManwaAccountStatus) -> Unit) {
    val supportsProfile = remember {
        runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)
    }
    val supportsProxy = remember {
        runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) }.getOrDefault(false)
    }
    val appSettings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val proxy by ProxyController.state.collectAsStateWithLifecycle()
    val requireProxy = appSettings.manwaUseProxy
    val port = proxy.port.takeIf { requireProxy && proxy.enabled && proxy.running && it in 1..65535 }
    var useExternalBrowser by remember { mutableStateOf(!supportsProfile) }
    val reportStatus by rememberUpdatedState(onStatus)
    if (useExternalBrowser) {
        ManwaAccountExternalDialog(onDismiss, onStatus)
        return
    }

    var routeReady by remember(requireProxy, port) { mutableStateOf(!requireProxy) }
    var routeFailed by remember(requireProxy, port) { mutableStateOf(false) }
    DisposableEffect(requireProxy, port, supportsProxy) {
        if (!requireProxy || !supportsProxy || port == null) {
            onDispose { }
        } else {
            val handler = Handler(Looper.getMainLooper())
            val executor = Executor { handler.post(it) }
            var disposed = false
            val controller = WebViewProxyController.getInstance()
            val installed = runCatching {
                val config = ProxyConfig.Builder().addProxyRule("http://127.0.0.1:$port").build()
                controller.setProxyOverride(config, executor) { if (!disposed) routeReady = true }
            }.isSuccess
            routeFailed = !installed
            onDispose {
                disposed = true
                if (installed) runCatching { controller.clearProxyOverride(executor) {} }
            }
        }
    }

    var webView by remember(requireProxy, port) { mutableStateOf<WebView?>(null) }
    var status by remember(requireProxy, port) { mutableStateOf(ManwaAccountStatus.Unchecked) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("漫蛙官网", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(enabled = routeReady, onClick = { webView?.loadUrl(MANWA_ACCOUNT_URL) }) { Text("会员中心") }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
                Text(
                    when {
                        requireProxy && !supportsProxy -> "此 WebView 不支持内置代理，请更新后再登录。"
                        requireProxy && port == null -> "内置代理未连接，请先选一个可用节点。"
                        routeFailed -> "无法为官网登录页设置内置代理。"
                        !routeReady -> "正在给官网登录页连接内置代理…"
                        status == ManwaAccountStatus.Guest -> "官网未登录，请在网页手动登录及验证。"
                        status == ManwaAccountStatus.SignedIn -> "官网已登录；此会话不用于 App 同步。"
                        status == ManwaAccountStatus.Unchecked -> "正在打开官网…"
                        else -> "暂未确认登录状态；如官网要求验证，请直接在网页操作。"
                    },
                    Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { useExternalBrowser = true }) { Text("改用系统浏览器") }

                if (routeReady) key(requireProxy, port) { AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { context ->
                        WebView(context).apply {
                            // Set the dedicated profile before loading anything. Never fall back to the shared profile.
                            val installed = runCatching {
                                WebViewCompat.setProfile(this, ACCOUNT_WEBVIEW_PROFILE)
                                WebViewCompat.getProfile(this).cookieManager.setAcceptThirdPartyCookies(this, false)
                            }.isSuccess
                            if (!installed) {
                                useExternalBrowser = true
                                return@apply
                            }
                            settings.javaScriptEnabled = true // Required by the site's normal login form.
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.setSupportMultipleWindows(false)
                            webViewClient = ManwaAccountWebViewClient { next ->
                                status = next
                                if (next != ManwaAccountStatus.Unchecked) reportStatus(next)
                            }
                            webView = this
                            loadUrl(MANWA_ACCOUNT_URL)
                        }
                    },
                    onRelease = { view ->
                        view.stopLoading()
                        view.destroy()
                    },
                ) }
            }
        }
    }
}

private class ManwaAccountWebViewClient(
    private val onStatus: (ManwaAccountStatus) -> Unit,
) : WebViewClient() {
    private var navigation = 0L
    private var failed = false

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        request.isForMainFrame && !request.url.isOfficialManwaOrigin()

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        navigation++
        failed = !Uri.parse(url).isOfficialManwaOrigin()
        onStatus(if (failed) ManwaAccountStatus.Unconfirmed else ManwaAccountStatus.Unchecked)
        if (failed) view.stopLoading()
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) markUnconfirmed()
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
        // Even if verification returns HTTP 403, leave the official page visible for manual completion.
        if (request.isForMainFrame) markUnconfirmed()
    }

    private fun markUnconfirmed() {
        failed = true
        onStatus(ManwaAccountStatus.Unconfirmed)
    }

    override fun onPageFinished(view: WebView, url: String) {
        if (failed || url != view.url || !Uri.parse(url).isOfficialManwaOrigin()) return
        val currentNavigation = navigation
        view.evaluateJavascript(pageStatusScript) { result ->
            if (!failed && currentNavigation == navigation && url == view.url) {
                onStatus(when (result) {
                    "\"signed-in\"" -> ManwaAccountStatus.SignedIn
                    "\"guest\"" -> ManwaAccountStatus.Guest
                    else -> ManwaAccountStatus.Unconfirmed
                })
            }
        }
    }
}
