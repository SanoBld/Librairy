package com.sanobld.suite.files

import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.HttpClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import com.sanobld.suite.files.data.Kind
import okio.FileSystem
import okio.Path.Companion.toPath
import org.jetbrains.skia.Image
import java.awt.Desktop
import java.io.File

actual val systemFs: FileSystem = FileSystem.SYSTEM

private val os = System.getProperty("os.name").lowercase()
private val home get() = System.getProperty("user.home")

actual fun volumes(): List<Volume> {
    fun volume(file: File, kind: VolumeKind, label: String) = Volume(file.absolutePath, kind, label, file.totalSpace, file.usableSpace)
    val found = mutableListOf(volume(File(home), VolumeKind.Home, ""))
    when {
        os.contains("win") -> File.listRoots().orEmpty().filter { it.totalSpace > 0 }.forEach { found += volume(it, VolumeKind.Drive, it.path.trimEnd('\\')) }
        else -> {
            found += volume(File("/"), VolumeKind.Root, "/")
            val user = System.getProperty("user.name")
            val mounts = if (os.contains("mac")) listOf("/Volumes") else listOf("/media/$user", "/run/media/$user")
            for (folder in mounts) File(folder).listFiles().orEmpty()
                .filter { it.isDirectory && it.canonicalPath != "/" }
                .forEach { found += volume(it, VolumeKind.Drive, it.name) }
        }
    }
    // The folders that the programs of the online services keep on this computer: nothing to sign in to
    val kept = File(home).listFiles().orEmpty().filter { f ->
        f.name.startsWith("OneDrive") || f.name in setOf("Google Drive", "My Drive", "Dropbox", "Nextcloud", "iCloudDrive")
    } + File(home, "Library/CloudStorage").listFiles().orEmpty() +
        listOfNotNull(File(home, "Library/Mobile Documents/com~apple~CloudDocs").takeIf { os.contains("mac") })
    for (folder in kept.filter { it.isDirectory }) {
        // Its size is that of the disk, which would say nothing about the account: none is shown
        val label = if (folder.name == "com~apple~CloudDocs") "iCloud Drive" else folder.name
        found += Volume(folder.absolutePath, VolumeKind.Cloud, label, 0, 0)
    }
    return found
}

actual fun places(): List<Place> = listOf(
    "downloads" to "Downloads",
    "documents" to "Documents",
    "pictures" to "Pictures",
    "music" to "Music",
    "movies" to if (os.contains("mac")) "Movies" else "Videos",
).mapNotNull { (id, name) -> File(home, name).takeIf { it.isDirectory }?.let { Place(it.absolutePath, id) } }

actual fun hasFileAccess(): Boolean = true

@Composable
actual fun rememberAccessRequest(onDone: () -> Unit): () -> Unit = onDone

actual fun openWithSystem(path: String): Boolean {
    val file = File(path)
    // A program is never started by opening it here: that would run whatever was downloaded
    if (file.extension.lowercase() in setOf("exe", "msi", "bat", "cmd", "com", "scr", "ps1", "vbs", "jar", "sh", "appimage", "command")) return false
    return runCatching {
        if (os.contains("linux")) ProcessBuilder("xdg-open", file.absolutePath).start() else Desktop.getDesktop().open(file)
    }.isSuccess
}

actual val canShare: Boolean = false

actual fun shareFiles(paths: List<String>): Boolean = false

actual fun loadPicture(path: String, kind: Kind, px: Int): ImageBitmap? = runCatching {
    if (kind == Kind.Image && path.endsWith(".svg", ignoreCase = true)) return drawSvg(FileSystem.SYSTEM.read(path.toPath()) { readByteArray() }, px)
    val file = File(path)
    if (kind != Kind.Image || file.length() > 40_000_000) return null
    val image = Image.makeFromEncoded(file.readBytes())
    val scale = minOf(1f, px.toFloat() / maxOf(image.width, image.height))
    if (scale >= 1f) return image.toComposeImageBitmap()
    val w = (image.width * scale).toInt().coerceAtLeast(1)
    val h = (image.height * scale).toInt().coerceAtLeast(1)
    val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(w, h)
    surface.canvas.drawImageRect(image, org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat()))
    surface.makeImageSnapshot().toComposeImageBitmap()
}.getOrNull()

actual fun setModified(path: String, millis: Long) {
    runCatching { File(path).setLastModified(millis) }
}

actual fun filesChanged(paths: List<String>) {}

// A computer already has "Open with" and default apps in its own file manager
actual fun openWith(path: String): Boolean = openWithSystem(path)
actual val canSetAs: Boolean = false
actual fun setAs(path: String): Boolean = false
actual val canPrint: Boolean = false
actual fun printPdf(path: String): Boolean = false

actual fun openPdf(path: String): PdfFile? = runCatching {
    val document = org.apache.pdfbox.Loader.loadPDF(File(path))
    val renderer = org.apache.pdfbox.rendering.PDFRenderer(document)
    object : PdfFile {
        private var closed = false
        override val count = document.numberOfPages
        override fun ratio(page: Int): Float = synchronized(this) {
            if (closed) return 1.4f
            val at = document.getPage(page)
            val box = at.cropBox
            if (at.rotation % 180 == 0) box.height / box.width else box.width / box.height
        }
        override fun render(page: Int, width: Int): ImageBitmap? = synchronized(this) {
            if (closed) return null
            runCatching {
                val box = document.getPage(page).cropBox
                val side = if (document.getPage(page).rotation % 180 == 0) box.width else box.height
                renderer.renderImage(page, width / side).toComposeImageBitmap()
            }.getOrNull()
        }
        override fun close() = synchronized(this) {
            closed = true
            document.close()
        }
    }
}.getOrNull()

actual val canPlay: Boolean = false

@Composable
actual fun MediaPlayer(path: String, audio: Boolean, chrome: Boolean, onTap: () -> Unit, modifier: Modifier, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?, onClose: () -> Unit) {}

actual val playerHasSkip: Boolean = false
actual fun isAnimated(path: String): Boolean = false

@Composable
actual fun AnimatedPicture(path: String, modifier: Modifier) {}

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
    if (kind != Kind.Image || File(path).length() > 40_000_000) return emptyList()
    val image = Image.makeFromEncoded(File(path).readBytes())
    listOf("size" to "${image.width} × ${image.height}")
}.getOrDefault(emptyList())

actual fun cloudHttpClient(): HttpClient = HttpClient(OkHttp)

actual val canPin: Boolean = false
actual fun pin(path: String, label: String, dir: Boolean): Boolean = false
actual fun publishShortcuts(folders: List<Pair<String, String>>) {}
