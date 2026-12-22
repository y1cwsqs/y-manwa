package com.liar.jmcomicplus.data.network.wnacg

import android.webkit.CookieManager
import android.webkit.WebSettings
import com.liar.jmcomicplus.data.network.AndroidAppContext

internal actual fun wnacgSessionCookie(url: String): String? =
    runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()?.takeIf(String::isNotBlank)

private val sessionUserAgent by lazy {
    runCatching { WebSettings.getDefaultUserAgent(AndroidAppContext.context) }.getOrNull()
}

internal actual fun wnacgSessionUserAgent(): String? = sessionUserAgent
