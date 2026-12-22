package com.liar.jmcomicplus.ui.manwa

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.liar.jmcomicplus.data.network.wnacg.WNACG_SHELF_PATH
import java.util.concurrent.Executor

/** The site renders its normal sign-in and verification; no credential capture or script injection. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal actual fun WnacgLoginPage(origin: String, proxyPort: Int, modifier: Modifier, entry: WnacgWebEntry) {
    val canRoute = remember { WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) }
    if (!canRoute || proxyPort !in 1..65535) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(if (canRoute) "内置代理未就绪" else "请更新 Android System WebView 后再打开官网")
        }
        return
    }
    val executor = remember {
        val handler = Handler(Looper.getMainLooper())
        Executor { task -> handler.post(task) }
    }
    var ready by remember(proxyPort) { mutableStateOf(false) }
    var error by remember(proxyPort) { mutableStateOf(false) }
    val viewHandle = remember(proxyPort) { WnacgWebViewHandle() }
    DisposableEffect(proxyPort) {
        var disposed = false
        val controller = ProxyController.getInstance()
        val installed = runCatching {
            val config = ProxyConfig.Builder().addProxyRule("http://127.0.0.1:$proxyPort").removeImplicitRules().build()
            controller.setProxyOverride(config, executor) { if (!disposed) ready = true }
        }.isSuccess
        if (!installed) error = true
        onDispose {
            disposed = true
            viewHandle.view?.let { view -> runCatching { view.settings.blockNetworkLoads = true; view.stopLoading() } }
            if (installed) runCatching { controller.clearProxyOverride(executor) {} }
        }
    }
    if (!ready) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(if (error) "无法为官网页面设置内置代理" else "正在打开官网页面…")
        }
        return
    }

    key(origin, proxyPort, entry) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                val loginHost = Uri.parse(origin).host
                WebView(context).apply {
                    viewHandle.view = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (!request.isForMainFrame) return false
                            val uri = request.url
                            return uri.scheme != "https" || uri.host != loginHost ||
                                uri.userInfo != null || uri.port !in listOf(-1, 443)
                        }
                    }
                    val path = if (entry == WnacgWebEntry.Shelf) WNACG_SHELF_PATH else "/users-login.html"
                    loadUrl("$origin$path")
                }
            },
            onRelease = { view ->
                if (viewHandle.view === view) viewHandle.view = null
                view.stopLoading()
                view.destroy()
            },
        )
    }
}

private class WnacgWebViewHandle(var view: WebView? = null)
