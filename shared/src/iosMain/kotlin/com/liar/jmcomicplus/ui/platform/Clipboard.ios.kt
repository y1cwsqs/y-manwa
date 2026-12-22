package com.liar.jmcomicplus.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UIPasteboard

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun rememberCopyPlainText(): (String) -> Boolean = remember {
    { text -> runCatching { UIPasteboard.generalPasteboard.string = text }.isSuccess }
}
