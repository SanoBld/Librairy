@file:OptIn(ExperimentalForeignApi::class)

package com.sanobld.suite.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.ExperimentalForeignApi
import okio.BufferedSink
import okio.BufferedSource
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import okio.use
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject

private class BackupPickerDelegate(private val onDone: (NSURL?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        onDone(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onDone(null)
    }
}

// The picker only keeps a weak link to its delegate: hold it here while the picker is open.
private var backupDelegate: BackupPickerDelegate? = null

private fun present(picker: UIDocumentPickerViewController, onDone: (NSURL?) -> Unit) {
    val delegate = BackupPickerDelegate { url ->
        backupDelegate = null
        onDone(url)
    }
    backupDelegate = delegate
    picker.delegate = delegate
    var top: UIViewController? = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    top?.presentViewController(picker, animated = true, completion = null)
}

/** The file is written first, in the temporary folder, then handed to the system to be saved where the person says. */
@Composable
actual fun rememberBackupSaver(write: suspend (BufferedSink) -> Unit, done: (Throwable?) -> Unit): (suggestedName: String) -> Unit {
    val latestWrite by rememberUpdatedState(write)
    val latestDone by rememberUpdatedState(done)
    return { name ->
        val file = NSTemporaryDirectory().toPath() / name
        runBackup({ error ->
            if (error != null) {
                latestDone(error)
            } else {
                val picker = UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(file.toString())), asCopy = true)
                present(picker) { url ->
                    FileSystem.SYSTEM.delete(file, mustExist = false)
                    if (url != null) latestDone(null)
                }
            }
        }) { FileSystem.SYSTEM.sink(file).buffer().use { latestWrite(it) } }
    }
}

@Composable
actual fun rememberBackupOpener(read: suspend (BufferedSource) -> Unit, done: (Throwable?) -> Unit): () -> Unit {
    val latestRead by rememberUpdatedState(read)
    val latestDone by rememberUpdatedState(done)
    return {
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
        present(picker) { url ->
            val path = url?.path?.toPath() ?: return@present
            runBackup(latestDone) {
                FileSystem.SYSTEM.source(path).buffer().use { latestRead(it) }
                FileSystem.SYSTEM.delete(path, mustExist = false)
            }
        }
    }
}

actual fun closeApp() {
    platform.posix.exit(0)
}
