package com.liar.jmcomicplus.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.NightMode
import com.liar.jmcomicplus.ui.platform.platformDynamicColorScheme
import com.materialkolor.rememberDynamicColorScheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun JMComicPlusTheme(
    settings: AppSettings,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val dynamicScheme = if (settings.dynamicColors) platformDynamicColorScheme(darkTheme) else null

    val seedColor = remember(dynamicScheme, settings.themeColor) {

        dynamicScheme?.primary ?: Color(settings.themeColor)
    }

    val targetScheme = rememberDynamicColorScheme(
        seedColor = seedColor,
        isDark = darkTheme,
        isAmoled = settings.amoledMode,
    )

    val animatedScheme = rememberAnimatedColorScheme(targetScheme)

    MaterialExpressiveTheme(
        colorScheme = animatedScheme,
        typography = Typography,
        content = content,
    )
}

fun AppSettings.resolveDarkTheme(systemDark: Boolean): Boolean = when (nightMode) {
    NightMode.System -> systemDark
    NightMode.Light -> false
    NightMode.Dark -> true
}
