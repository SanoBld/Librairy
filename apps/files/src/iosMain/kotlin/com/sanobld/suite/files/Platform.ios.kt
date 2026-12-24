@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.sanobld.suite.files

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.sanobld.suite.files.data.Kind
import kotlinx.cinterop.useContents
import okio.FileSystem
import okio.Path.Companion.toPath
import org.jetbrains.skia.Image
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSFileSystemSize
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

actual val systemFs: FileSystem = FileSystem.SYSTEM

private fun documents(): String = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String

// An iPhone app only sees its own folder, which the Files app of the system also shows
actual fun volumes(): List<Volume> {
    val path = documents()
    val info = NSFileManager.defaultManager.attributesOfFileSystemForPath(path, null)
    val total = (info?.get(NSFileSystemSize) as? NSNumber)?.longLongValue ?: 0
    val free = (info?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue ?: 0
    return listOf(Volume(path, VolumeKind.Internal, "", total, free))
}

actual fun places(): List<Place> = emptyList()

actual fun hasFileAccess(): Boolean = true

@Composable
actual fun rememberAccessRequest(onDone: () -> Unit): () -> Unit = onDone

private fun top(): UIViewController? {
    var vc: UIViewController? = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (true) vc = vc?.presentedViewController ?: return vc
}

private fun sheet(paths: List<String>): Boolean {
    val from = top() ?: return false
    val sheet = UIActivityViewController(activityItems = paths.map { NSURL.fileURLWithPath(it) }, applicationActivities = null)
    // An iPad shows the sheet from a point: the middle of the screen
    sheet.popoverPresentationController?.let { popover ->
        popover.sourceView = from.view
        from.view.bounds.useContents { popover.sourceRect = platform.CoreGraphics.CGRectMake(size.width / 2, size.height / 2, 1.0, 1.0) }
    }
    from.presentViewController(sheet, animated = true, completion = null)
    return true
}

// The share sheet is also how a file is handed to another app
actual fun openWithSystem(path: String): Boolean = sheet(listOf(path))

actual val canShare: Boolean = true

actual fun shareFiles(paths: List<String>): Boolean = sheet(paths)

actual fun loadPicture(path: String, kind: Kind, px: Int): ImageBitmap? = runCatching {
    val at = path.toPath()
    if (kind != Kind.Image || (FileSystem.SYSTEM.metadata(at).size ?: 0) > 40_000_000) return null
    val image = Image.makeFromEncoded(FileSystem.SYSTEM.read(at) { readByteArray() })
    val scale = minOf(1f, px.toFloat() / maxOf(image.width, image.height))
    if (scale >= 1f) return image.toComposeImageBitmap()
    val w = (image.width * scale).toInt().coerceAtLeast(1)
    val h = (image.height * scale).toInt().coerceAtLeast(1)
    val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(w, h)
    surface.canvas.drawImageRect(image, org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat()))
    surface.makeImageSnapshot().toComposeImageBitmap()
}.getOrNull()

actual fun setModified(path: String, millis: Long) {
    NSFileManager.defaultManager.setAttributes(mapOf<Any?, Any?>(NSFileModificationDate to NSDate.dateWithTimeIntervalSince1970(millis / 1000.0)), path, null)
}

actual fun filesChanged(paths: List<String>) {}
