package com.liar.jmcomicplus.data.download

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
actual fun platformDefaultDownloadDir(): String {
    val urls = NSFileManager.defaultManager.URLsForDirectory(NSDocumentDirectory, inDomains = NSUserDomainMask)
    return (urls.firstOrNull() as? NSURL)?.path ?: NSFileManager.defaultManager.currentDirectoryPath
}

@OptIn(ExperimentalForeignApi::class)
actual suspend fun pickDownloadDirectory(currentPath: String): String? =
    kotlinx.coroutines.suspendCancellableCoroutine { continuation ->

        val picker = UIDocumentPickerViewController(
            documentTypes = listOf("public.folder"),
            inMode = UIDocumentPickerMode.UIDocumentPickerModeOpen,
        )
        val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(
                controller: UIDocumentPickerViewController,
                didPickDocumentsAtURLs: List<*>,
            ) {
                val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                val path = url?.path
                url?.startAccessingSecurityScopedResource()
                if (continuation.isActive) {

                    continuation.resume(path, null)
                }
            }

            override fun documentPickerWasCancelled(
                controller: UIDocumentPickerViewController,
            ) {
                if (continuation.isActive) {
                    continuation.resume(null, null)
                }
            }
        }
        picker.delegate = delegate
        picker.allowsMultipleSelection = false
        val root = UIApplication.sharedApplication.keyWindow?.rootViewController?.presentedViewController
            ?: UIApplication.sharedApplication.keyWindow?.rootViewController
        root?.presentViewController(picker, animated = true, completion = null)
    }
