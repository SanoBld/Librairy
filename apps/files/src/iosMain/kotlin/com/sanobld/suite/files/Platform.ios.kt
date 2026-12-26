@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.sanobld.suite.files

import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.HttpClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitViewController
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVKit.AVPlayerViewController
import platform.CoreGraphics.CGSizeMake
import platform.PDFKit.PDFDocument
import platform.PDFKit.kPDFDisplayBoxMediaBox
import platform.UIKit.UIImagePNGRepresentation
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
    if (kind == Kind.Image && path.endsWith(".svg", ignoreCase = true)) return drawSvg(FileSystem.SYSTEM.read(path.toPath()) { readByteArray() }, px)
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

actual fun openWith(path: String): Boolean = sheet(listOf(path))
actual val canSetAs: Boolean = false
actual fun setAs(path: String): Boolean = false
// The share sheet of the system already prints
actual val canPrint: Boolean = false
actual fun printPdf(path: String): Boolean = false

actual fun openPdf(path: String): PdfFile? {
    val document = PDFDocument(uRL = NSURL.fileURLWithPath(path))
    if (document.pageCount.toInt() == 0 || document.isLocked()) return null
    return object : PdfFile {
        override val count = document.pageCount.toInt()

        private fun size(page: Int): Pair<Double, Double> {
            val at = document.pageAtIndex(page.toULong()) ?: return 1.0 to 1.4
            val (w, h) = at.boundsForBox(kPDFDisplayBoxMediaBox).useContents { size.width to size.height }
            return if (at.rotation.toInt() % 180 == 0) w to h else h to w
        }

        override fun ratio(page: Int): Float = size(page).let { (it.second / it.first).toFloat() }

        override fun render(page: Int, width: Int): ImageBitmap? = runCatching {
            val at = document.pageAtIndex(page.toULong()) ?: return null
            val image = at.thumbnailOfSize(CGSizeMake(width.toDouble(), width * ratio(page).toDouble()), kPDFDisplayBoxMediaBox)
            val png = UIImagePNGRepresentation(image) ?: return null
            val bytes = png.bytes?.reinterpret<ByteVar>()?.readBytes(png.length.toInt()) ?: return null
            Image.makeFromEncoded(bytes).toComposeImageBitmap()
        }.getOrNull()

        override fun close() {}
    }
}

actual val canPlay: Boolean = true

// The player of the system: it has its own buttons, full screen and picture in picture
actual val playerHasSkip: Boolean = false
actual fun isAnimated(path: String): Boolean = false

@Composable
actual fun AnimatedPicture(path: String, modifier: Modifier) {}

@Composable
actual fun MediaPlayer(path: String, audio: Boolean, chrome: Boolean, onTap: () -> Unit, modifier: Modifier, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?, onClose: () -> Unit) {
    val player = remember(path) { AVPlayer(uRL = NSURL.fileURLWithPath(path)) }
    DisposableEffect(player) {
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, null)
        player.play()
        onDispose { player.pause() }
    }
    UIKitViewController(factory = { AVPlayerViewController().also { it.player = player } }, modifier = modifier, update = { it.player = player })
}

@Composable
actual fun Immersive(hidden: Boolean) {}

@Composable
actual fun ReceiveRequests(onRequest: (Request) -> Unit) {}

actual fun leave() {}
actual fun answerPick(paths: List<String>) {}
actual val canBeDefault: Boolean = false
actual fun openAppSettings() {}

private fun drawSvg(bytes: ByteArray, px: Int): ImageBitmap? {
    if (bytes.size > 5_000_000) return null
    val svg = org.jetbrains.skia.svg.SVGDOM(org.jetbrains.skia.Data.makeFromBytes(bytes))
    val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(px, px)
    svg.setContainerSize(px.toFloat(), px.toFloat())
    svg.render(surface.canvas)
    return surface.makeImageSnapshot().toComposeImageBitmap()
}

actual val canImport: Boolean = false

@Composable
actual fun rememberImport(folder: String, onDone: (Int) -> Unit): () -> Unit = {}

actual fun mediaFacts(path: String, kind: Kind): List<Pair<String, String>> = runCatching {
    val at = path.toPath()
    if (kind != Kind.Image || (FileSystem.SYSTEM.metadata(at).size ?: 0) > 40_000_000) return emptyList()
    val image = Image.makeFromEncoded(FileSystem.SYSTEM.read(at) { readByteArray() })
    listOf("size" to "${image.width} × ${image.height}")
}.getOrDefault(emptyList())

actual fun cloudHttpClient(): HttpClient = HttpClient(Darwin)

actual val canPin: Boolean = false
actual fun pin(path: String, label: String, dir: Boolean): Boolean = false
actual fun publishShortcuts(folders: List<Pair<String, String>>) {}
