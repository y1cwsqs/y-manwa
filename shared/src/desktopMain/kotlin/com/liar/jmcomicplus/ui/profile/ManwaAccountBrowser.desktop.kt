package com.liar.jmcomicplus.ui.profile

import androidx.compose.runtime.Composable

@Composable
internal actual fun ManwaAccountBrowser(onDismiss: () -> Unit, onStatus: (ManwaAccountStatus) -> Unit) {
    ManwaAccountExternalDialog(onDismiss, onStatus)
}
