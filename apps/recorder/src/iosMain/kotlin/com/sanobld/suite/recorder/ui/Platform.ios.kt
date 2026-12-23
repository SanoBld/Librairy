@file:OptIn(ExperimentalForeignApi::class)

package com.sanobld.suite.recorder.ui

import androidx.compose.runtime.Composable
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.AVFAudio.AVAudioSession
import platform.AVFoundation.AVAssetExportPresetAppleM4A
import platform.AVFoundation.AVAssetExportSession
import platform.AVFoundation.AVAssetExportSessionStatusCompleted
import platform.AVFoundation.AVFileTypeAppleM4A
import platform.AVFoundation.AVURLAsset
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

@Composable
actual fun rememberMicPermission(): (onAnswer: (granted: Boolean) -> Unit) -> Unit = { onAnswer ->
    AVAudioSession.sharedInstance().requestRecordPermission { granted -> dispatch_async(dispatch_get_main_queue()) { onAnswer(granted) } }
}

private object IosSharer : Sharer {
    override val compressed = true

    override suspend fun audio(wav: Path, name: String, compress: Boolean) {
        val folder = NSTemporaryDirectory().toPath() / "shared"
        val target = folder / (name + if (compress) ".m4a" else ".wav")
        withContext(Dispatchers.Default) {
            FileSystem.SYSTEM.deleteRecursively(folder)
            FileSystem.SYSTEM.createDirectories(folder)
            if (compress) encodeM4a(wav, target) else FileSystem.SYSTEM.copy(wav, target)
        }
        send(NSURL.fileURLWithPath(target.toString()))
    }

    override suspend fun text(text: String, name: String) = send(text)

    private suspend fun encodeM4a(wav: Path, target: Path) {
        val export = checkNotNull(AVAssetExportSession.exportSessionWithAsset(AVURLAsset(NSURL.fileURLWithPath(wav.toString()), null), AVAssetExportPresetAppleM4A))
        export.outputURL = NSURL.fileURLWithPath(target.toString())
        export.outputFileType = AVFileTypeAppleM4A
        suspendCancellableCoroutine { c -> export.exportAsynchronouslyWithCompletionHandler { c.resume(Unit) } }
        check(export.status == AVAssetExportSessionStatusCompleted) { "The file could not be made" }
    }

    private suspend fun send(item: Any) = withContext(Dispatchers.Main) {
        var top: UIViewController = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return@withContext
        while (true) top = top.presentedViewController ?: break
        val sheet = UIActivityViewController(listOf(item), null)
        // An iPad shows it as a bubble, which needs a place to come from
        sheet.popoverPresentationController?.run {
            sourceView = top.view
            sourceRect = top.view.bounds
        }
        top.presentViewController(sheet, true, null)
    }
}

@Composable
actual fun rememberSharer(): Sharer = IosSharer
