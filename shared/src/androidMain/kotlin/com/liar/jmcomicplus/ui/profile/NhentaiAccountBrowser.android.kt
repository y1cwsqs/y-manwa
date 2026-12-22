package com.liar.jmcomicplus.ui.profile

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.ProfileStore
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController as WebViewProxyController
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.proxy.ProxyController
import java.util.concurrent.Executor

private const val ACCOUNT_PROFILE = "nhentai-official-account"
private const val ACCOUNT_ASSETS_HOST = "static.nhentai.net"
private const val VERIFICATION_ASSETS_HOST = "challenges.cloudflare.com"

private fun Uri.isTrustedHost(expectedHost: String): Boolean =
    scheme == "https" && host == expectedHost && userInfo == null &&
        (encodedAuthority == expectedHost || encodedAuthority == "$expectedHost:443")

private fun WebResourceRequest.isTrusted(): Boolean =
    url.isTrustedHost(NHENTAI_ACCOUNT_HOST) || (!isForMainFrame &&
        (url.isTrustedHost(ACCOUNT_ASSETS_HOST) || url.isTrustedHost(VERIFICATION_ASSETS_HOST)))

private fun usesAppProxy(): Boolean =
    AppContainer.repository.settings.value.proxyEnabled || ProxyController.state.value.enabled

// Dispose the page (and stop serving new requests) before releasing its app-wide proxy override.
private class NhentaiWebSession(private val requireProxy: Boolean, private val proxyPort: Int?) {
    @Volatile private var active = true
    var view: WebView? = null

    fun canLoad(): Boolean {
        if (!active || requireProxy != usesAppProxy()) return false
        if (!requireProxy) return true
        val proxy = ProxyController.state.value
        return proxy.enabled && proxy.running && !proxy.busy && proxyPort != null && proxy.port == proxyPort
    }

    fun stop() {
        active = false
        view?.stopLoading()
    }
}

@Composable
internal actual fun NhentaiAccountBrowser(action: NhentaiAccountAction, onDismiss: () -> Unit) {
    val supportsProfile = remember {
        runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)
    }
    if (!supportsProfile) {
        NhentaiAccountExternalDialog(action, onDismiss, reason = "当前 Android WebView 不支持独立会话，请改用系统浏览器。")
        return
    }

    var clearLocal by remember { mutableStateOf(false) }
    if (clearLocal) {
        NhentaiClearLocalDialog(onCancel = { clearLocal = false }, onDone = onDismiss)
    } else {
        NhentaiEmbeddedAccountDialog(action, onDismiss, onClearLocal = { clearLocal = true })
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION") // SaveFormData still applies on older supported Android versions.
@Composable
private fun NhentaiEmbeddedAccountDialog(
    action: NhentaiAccountAction,
    onDismiss: () -> Unit,
    onClearLocal: () -> Unit,
) {
    val supportsProxy = remember {
        runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) }.getOrDefault(false)
    }
    val settings by AppContainer.repository.settings.collectAsStateWithLifecycle()
    val proxy by ProxyController.state.collectAsStateWithLifecycle()
    val requireProxy = settings.proxyEnabled || proxy.enabled
    val port = proxy.port.takeIf { requireProxy && proxy.enabled && proxy.running && !proxy.busy && it in 1..65535 }
    val session = remember(requireProxy, port) { NhentaiWebSession(requireProxy, port) }
    var routeReady by remember(session) { mutableStateOf(!requireProxy) }
    var routeFailed by remember(session) { mutableStateOf(false) }
    var profileFailed by remember(session) { mutableStateOf(false) }
    var useExternal by remember { mutableStateOf(false) }
    var page by remember(session) { mutableStateOf(NhentaiPage.Opening) }

    DisposableEffect(session, supportsProxy) {
        val handler = Handler(Looper.getMainLooper())
        val executor = Executor { handler.post(it) }
        var disposed = false
        val router = if (requireProxy && supportsProxy && port != null) {
            runCatching {
                WebViewProxyController.getInstance().also { controller ->
                    val config = ProxyConfig.Builder()
                        .addProxyRule("http://127.0.0.1:$port")
                        .removeImplicitRules()
                        .build() // No direct or bypass rule if the configured proxy is unreachable.
                    controller.setProxyOverride(config, executor) { if (!disposed) routeReady = true }
                }
            }.getOrNull().also { routeFailed = it == null }
        } else null
        onDispose {
            disposed = true
            session.stop()
            if (router != null) runCatching { router.clearProxyOverride(executor) {} }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(action.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("https://$NHENTAI_ACCOUNT_HOST · 登录状态以官网显示为准", style = MaterialTheme.typography.bodySmall)
                    Text(action.guide, style = MaterialTheme.typography.bodySmall)
                    Text(
                        when {
                            profileFailed -> "无法建立 nHentai 专用会话，未打开内置网页。"
                            requireProxy && !supportsProxy -> "当前 WebView 不支持内置代理，不会自动直连。"
                            requireProxy && port == null -> "内置代理尚未就绪，请检查代理线路。不会自动直连。"
                            routeFailed -> "无法为官网设置内置代理，不会自动直连。"
                            !routeReady -> "正在为官网页面连接内置代理…"
                            else -> page.message
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(Modifier.padding(horizontal = 8.dp)) {
                    TextButton(enabled = routeReady && !profileFailed, onClick = {
                        // Navigate with a fresh GET; never reload a previous form POST.
                        if (session.canLoad()) session.view?.loadUrl(action.url)
                    }) { Text("重试") }
                    if (action.url != NHENTAI_ACCOUNT_HOME) {
                        TextButton(enabled = routeReady && !profileFailed, onClick = {
                            if (session.canLoad()) session.view?.loadUrl(NHENTAI_ACCOUNT_HOME)
                        }) { Text("官网首页") }
                    }
                    TextButton(onClick = { useExternal = true }) { Text("改用系统浏览器") }
                }
                if (action == NhentaiAccountAction.Logout) {
                    TextButton(onClick = onClearLocal, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text("仅清除本机内置页面数据")
                    }
                }

                if (routeReady && !profileFailed) key(session) {
                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        factory = { context ->
                            WebView(context).apply {
                                val isolated = runCatching {
                                    // Assign the profile before calling any other WebView method.
                                    WebViewCompat.setProfile(this, ACCOUNT_PROFILE)
                                    val profile = WebViewCompat.getProfile(this)
                                    check(profile.name == ACCOUNT_PROFILE)
                                    profile.cookieManager.setAcceptThirdPartyCookies(this, false)
                                    if (Build.VERSION.SDK_INT >= 24) {
                                        // Prevent background service workers using this profile outside this dialog.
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
                                this.settings.apply {
                                    javaScriptEnabled = true // Needed for the normal, user-operated website.
                                    domStorageEnabled = true
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    javaScriptCanOpenWindowsAutomatically = false
                                    setSupportMultipleWindows(false)
                                    saveFormData = false
                                }
                                webViewClient = NhentaiAccountWebViewClient(session::canLoad) { page = it }
                                session.view = this
                                if (session.canLoad()) loadUrl(action.url)
                            }
                        },
                        onRelease = { view ->
                            if (session.view === view) session.view = null
                            view.stopLoading()
                            view.destroy()
                        },
                    )
                }
            }
        }
    }

    if (useExternal) {
        NhentaiAccountExternalDialog(action, onDismiss = { useExternal = false }, onOpened = onDismiss)
    }
}

private enum class NhentaiPage(val message: String) {
    Opening("正在打开官网；若长时间未加载，请检查网络或手动改用系统浏览器。"),
    Visible("如官网要求验证，请直接在网页手动完成。"),
    Verification("官网可能要求验证，请在网页手动完成；无法完成时可改用系统浏览器。"),
    PageNotFound("官网入口可能已更改，请从官网首页菜单进入。"),
    TimedOut("连接官网超时。请检查网络或代理线路，再手动重试。"),
    Unavailable("未能打开官网。请检查网络或代理线路，再手动重试。"),
    CertificateError("官网证书验证失败，已中止连接。"),
    OutsideSite("已阻止打开非 nHentai 官网地址。"),
}

private class NhentaiAccountWebViewClient(
    private val canLoad: () -> Boolean,
    private val onPage: (NhentaiPage) -> Unit,
) : WebViewClient() {
    private var mainFrameFailed = false

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        if (!canLoad()) return true
        val blocked = !request.isTrusted()
        if (blocked && request.isForMainFrame) fail(NhentaiPage.OutsideSite)
        return blocked
    }

    @Suppress("OVERRIDE_DEPRECATION") // Android 6 only dispatches this overload.
    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
        if (!canLoad()) return true
        val blocked = !Uri.parse(url).isTrustedHost(NHENTAI_ACCOUNT_HOST)
        if (blocked) fail(NhentaiPage.OutsideSite)
        return blocked
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
        if (!canLoad() || !request.isTrusted()) WebResourceResponse("text/plain", "UTF-8", null) else null

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        mainFrameFailed = false
        when {
            !canLoad() -> {
                fail(NhentaiPage.Unavailable)
                view.stopLoading()
            }
            !Uri.parse(url).isTrustedHost(NHENTAI_ACCOUNT_HOST) -> {
                fail(NhentaiPage.OutsideSite)
                view.stopLoading()
            }
            else -> onPage(NhentaiPage.Opening)
        }
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        view.stopLoading()
        fail(NhentaiPage.CertificateError)
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (!request.isForMainFrame || mainFrameFailed) return
        fail(when (error.errorCode) {
            ERROR_TIMEOUT -> NhentaiPage.TimedOut
            ERROR_FAILED_SSL_HANDSHAKE -> NhentaiPage.CertificateError
            else -> NhentaiPage.Unavailable
        })
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
        if (!request.isForMainFrame || mainFrameFailed) return
        fail(when (errorResponse.statusCode) {
            401, 403, 429, 503 -> NhentaiPage.Verification // Keep the official response visible for manual verification.
            404 -> NhentaiPage.PageNotFound
            else -> NhentaiPage.Unavailable
        })
    }

    override fun onPageFinished(view: WebView, url: String) {
        val uri = Uri.parse(url)
        if (!mainFrameFailed && canLoad() && view.url == url && uri.isTrustedHost(NHENTAI_ACCOUNT_HOST)) {
            // A successful page load is not evidence of a successful login/registration/logout.
            onPage(NhentaiPage.Visible)
            if (uri.path in setOf("/login/", "/login", "/register/", "/register")) {
                view.evaluateJavascript(NHENTAI_CHINESE_FORM_LABELS, null)
            }
        }
    }

    private fun fail(page: NhentaiPage) {
        mainFrameFailed = true
        onPage(page)
    }
}

@Composable
private fun NhentaiClearLocalDialog(onCancel: () -> Unit, onDone: () -> Unit) {
    var pending by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!pending) (if (submitted) onDone else onCancel)() },
        title = { Text("清除 nHentai 内置页面数据？") },
        text = {
            Text(when {
                submitted -> "已清除本机 nHentai 内置页面 Cookie，并请求清理网页存储。不代表已在官网退出。"
                failed -> "无法清理专用会话。请在官网手动退出；未操作其他站点或系统浏览器。"
                else -> "只清除 nHentai 内置页面的 Cookie 和网页存储，不清理其他漫画源或系统浏览器，也不会向官网提交退出请求。"
            })
        },
        confirmButton = {
            TextButton(enabled = !pending, onClick = {
                if (submitted) {
                    onDone()
                } else {
                    failed = false
                    pending = true
                    runCatching {
                        val profile = ProfileStore.getInstance().getProfile(ACCOUNT_PROFILE)
                        if (profile == null) {
                            submitted = true
                            pending = false
                        } else {
                            check(profile.name == ACCOUNT_PROFILE)
                            profile.webStorage.deleteAllData()
                            // The page was released when the confirmation was opened. No global cookie manager.
                            profile.cookieManager.removeAllCookies {
                                submitted = runCatching { profile.cookieManager.flush() }.isSuccess
                                failed = !submitted
                                pending = false
                            }
                        }
                    }.onFailure {
                        failed = true
                        pending = false
                    }
                }
            }) { Text(if (submitted) "完成" else "清除本机数据") }
        },
        dismissButton = { if (!submitted) TextButton(enabled = !pending, onClick = onCancel) { Text("取消") } },
    )
}
