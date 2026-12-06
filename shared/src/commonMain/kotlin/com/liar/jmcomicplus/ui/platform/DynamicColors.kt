package com.liar.jmcomicplus.ui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

@Composable
expect fun platformDynamicColorScheme(isDark: Boolean): ColorScheme?
