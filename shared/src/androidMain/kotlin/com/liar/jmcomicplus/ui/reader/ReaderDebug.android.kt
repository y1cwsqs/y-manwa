package com.liar.jmcomicplus.ui.reader

actual fun readerDebugLog(message: String) {
    android.util.Log.i("ReaderDebug", message)
}
