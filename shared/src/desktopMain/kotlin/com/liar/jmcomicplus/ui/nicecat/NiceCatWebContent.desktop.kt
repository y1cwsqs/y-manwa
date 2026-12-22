package com.liar.jmcomicplus.ui.nicecat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal actual fun OfficialWebContent(request: OfficialWebPage, requestVersion: Int, isTopmost: Boolean, modifier: Modifier) {
    val message = if (request.site.proxyOnly) "当前平台无法通过 App 内置代理打开此网页源。"
    else "请在系统浏览器使用 ${request.site.title} 官网"
    OfficialWebExternalView(request, modifier, message)
}
