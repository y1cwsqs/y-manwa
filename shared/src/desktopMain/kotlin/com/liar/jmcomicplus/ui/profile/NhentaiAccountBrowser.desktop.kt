package com.liar.jmcomicplus.ui.profile

import androidx.compose.runtime.Composable

@Composable
internal actual fun NhentaiAccountBrowser(action: NhentaiAccountAction, onDismiss: () -> Unit) {
    NhentaiAccountExternalDialog(action, onDismiss)
}
