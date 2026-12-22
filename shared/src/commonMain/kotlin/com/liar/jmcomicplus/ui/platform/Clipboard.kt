package com.liar.jmcomicplus.ui.platform

import androidx.compose.runtime.Composable

@Composable
internal expect fun rememberCopyPlainText(): (String) -> Boolean
