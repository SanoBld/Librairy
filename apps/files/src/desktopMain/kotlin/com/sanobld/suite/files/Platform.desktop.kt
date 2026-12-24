package com.sanobld.suite.files

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.sanobld.suite.files.data.Kind
import okio.FileSystem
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
