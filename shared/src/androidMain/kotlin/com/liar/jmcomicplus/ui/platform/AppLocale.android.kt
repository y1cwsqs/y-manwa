package com.liar.jmcomicplus.ui.platform

import java.util.Locale

actual fun applyAppLocale(languageTag: String?) {
    captureSystemLocale(Locale.getDefault().toLanguageTag())
    val target = if (languageTag == null) {

        Locale.forLanguageTag(originalSystemLocale ?: return)
    } else {
        Locale.forLanguageTag(languageTag)
    }
    Locale.setDefault(target)
}
