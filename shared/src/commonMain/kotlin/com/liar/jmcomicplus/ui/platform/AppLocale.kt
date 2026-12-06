package com.liar.jmcomicplus.ui.platform

var originalSystemLocale: String? = null
    private set

expect fun applyAppLocale(languageTag: String?)

fun captureSystemLocale(tag: String) {
    if (originalSystemLocale == null) originalSystemLocale = tag
}
