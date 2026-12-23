package com.sanobld.suite.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject

private class PickerDelegate(private val onDone: (NSURL?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        onDone(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onDone(null)
    }
}

// The picker only keeps a weak link to its delegate: hold it here while the picker is open.
private var activeDelegate: PickerDelegate? = null

private fun topViewController(): UIViewController? {
    var vc: UIViewController? = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (true) {
        val next = vc?.presentedViewController ?: break
        vc = next
    }
    return vc
}

@Composable
actual fun rememberFilePicker(onPicked: (name: String, bytes: ByteArray) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onPicked)
    return {
        val delegate = PickerDelegate { url ->
            activeDelegate = null
            val path = url?.path?.toPath()
            if (path != null) {
                runCatching { FileSystem.SYSTEM.read(path) { readByteArray() } }.getOrNull()?.let { latest(path.name, it) }
            }
        }
        activeDelegate = delegate
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
        picker.delegate = delegate
        topViewController()?.presentViewController(picker, animated = true, completion = null)
    }
}
