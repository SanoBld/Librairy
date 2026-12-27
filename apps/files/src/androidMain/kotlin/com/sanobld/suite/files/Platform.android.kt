package com.sanobld.suite.files

import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.HttpClient
import kotlinx.coroutines.launch
import com.sanobld.suite.files.data.freeName
import androidx.compose.runtime.rememberCoroutineScope
import android.provider.OpenableColumns
import kotlinx.coroutines.withContext
import com.sanobld.suite.core.IoDispatcher
import com.caverock.androidsvg.SVG
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.Modifier
import androidx.compose.runtime.produceState
import android.widget.ImageView
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.ImageDecoder
import android.Manifest
import android.content.ComponentName
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.sanobld.suite.SuiteActivity
import java.io.FileOutputStream
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.data.extensionOf
import okio.FileSystem
import java.io.File

actual val systemFs: FileSystem = FileSystem.SYSTEM

actual fun volumes(): List<Volume> {
    val app = AndroidPlatform.app
    val manager = app.getSystemService(StorageManager::class.java)
    val found = mutableListOf<Volume>()
    // One folder of the app on each storage: its top is the storage itself
    for (own in app.getExternalFilesDirs(null)) {
        if (own == null) continue
        val top = own.absolutePath.substringBefore("/Android/data/")
        val info = runCatching { manager.getStorageVolume(own) }.getOrNull()
        val stat = runCatching { StatFs(top) }.getOrNull()
        val kind = when {
            info == null || info.isPrimary -> VolumeKind.Internal
            info.getDescription(app).contains("USB", ignoreCase = true) -> VolumeKind.Usb
            else -> VolumeKind.Card
        }
        found += Volume(top, kind, info?.getDescription(app).orEmpty(), stat?.totalBytes ?: 0, stat?.availableBytes ?: 0)
    }
    if (found.isEmpty()) {
        @Suppress("DEPRECATION")
        val top = Environment.getExternalStorageDirectory().absolutePath
        found += Volume(top, VolumeKind.Internal, "", 0, 0)
    }
    return found.sortedBy { it.kind != VolumeKind.Internal }
}

actual fun places(): List<Place> = listOf(
    "downloads" to Environment.DIRECTORY_DOWNLOADS,
    "camera" to Environment.DIRECTORY_DCIM,
    "pictures" to Environment.DIRECTORY_PICTURES,
    "movies" to Environment.DIRECTORY_MOVIES,
    "music" to Environment.DIRECTORY_MUSIC,
    "documents" to Environment.DIRECTORY_DOCUMENTS,
).mapNotNull { (id, name) ->
    @Suppress("DEPRECATION")
    Environment.getExternalStoragePublicDirectory(name).takeIf { it.isDirectory }?.let { Place(it.absolutePath, id) }
}

private val oldPermissions = arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)

actual fun hasFileAccess(): Boolean =
    if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
    else oldPermissions.all { ContextCompat.checkSelfPermission(AndroidPlatform.app, it) == PackageManager.PERMISSION_GRANTED }

@Composable
actual fun rememberAccessRequest(onDone: () -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onDone)
    val screen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { latest() }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { latest() }
    return {
        if (Build.VERSION.SDK_INT >= 30) {
            val own = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + AndroidPlatform.app.packageName))
            // Some phones only have the list of all apps
            runCatching { screen.launch(own) }.onFailure { runCatching { screen.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
        } else {
            permissions.launch(oldPermissions)
        }
    }
}

private fun mimeOf(path: String): String {
    val ext = extensionOf(File(path).name)
    if (ext == "apk") return "application/vnd.android.package-archive"
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
}

private fun lend(path: String): Uri = FileProvider.getUriForFile(AndroidPlatform.app, AndroidPlatform.app.packageName + ".files", File(path))

private fun start(intent: Intent): Boolean = runCatching {
    val from = AndroidPlatform.activity
    if (from != null) from.startActivity(intent) else AndroidPlatform.app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess

actual fun openWithSystem(path: String): Boolean = runCatching {
    val view = viewIntent(path)
    // When this app is the default for this type, asking the system would come back here
    val self = AndroidPlatform.app.packageManager.resolveActivity(view, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == AndroidPlatform.app.packageName
    if (self) openWith(path) else start(view)
}.getOrDefault(false)

private fun viewIntent(path: String): Intent =
    Intent(Intent.ACTION_VIEW).setDataAndType(lend(path), mimeOf(path)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

private fun chooser(intent: Intent): Intent = Intent.createChooser(intent, null)
    .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(AndroidPlatform.app, SuiteActivity::class.java)))

actual fun openWith(path: String): Boolean = runCatching { start(chooser(viewIntent(path))) }.getOrDefault(false)

actual val canSetAs: Boolean = true

actual fun setAs(path: String): Boolean = runCatching {
    val attach = Intent(Intent.ACTION_ATTACH_DATA).addCategory(Intent.CATEGORY_DEFAULT)
        .setDataAndType(lend(path), mimeOf(path)).putExtra("mimeType", mimeOf(path)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    start(chooser(attach))
}.getOrDefault(false)

actual val canPrint: Boolean = true

actual fun printPdf(path: String): Boolean = runCatching {
    val activity = AndroidPlatform.activity ?: return false
    val file = File(path)
    val adapter = object : PrintDocumentAdapter() {
        override fun onLayout(old: PrintAttributes?, new: PrintAttributes, signal: CancellationSignal, callback: LayoutResultCallback, extras: Bundle?) {
            if (signal.isCanceled) return callback.onLayoutCancelled()
            callback.onLayoutFinished(PrintDocumentInfo.Builder(file.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), old != new)
        }

        override fun onWrite(pages: Array<out PageRange>, to: ParcelFileDescriptor, signal: CancellationSignal, callback: WriteResultCallback) {
            try {
                FileOutputStream(to.fileDescriptor).use { out -> file.inputStream().use { it.copyTo(out) } }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            }
        }
    }
    activity.getSystemService(PrintManager::class.java).print(file.name, adapter, null)
}.isSuccess

actual fun openPdf(path: String): PdfFile? = runCatching {
    val renderer = PdfRenderer(ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY))
    object : PdfFile {
        private var closed = false
        override val count = renderer.pageCount
        private val ratios = HashMap<Int, Float>()

        override fun ratio(page: Int): Float = synchronized(this) {
            if (closed) return 1.4f
            ratios.getOrPut(page) { renderer.openPage(page).use { it.height.toFloat() / it.width } }
        }

        // The renderer of Android reads one page at a time
        override fun render(page: Int, width: Int): ImageBitmap? = synchronized(this) {
            if (closed) return null
            runCatching {
                renderer.openPage(page).use {
                    val bitmap = createBitmap(width, (width.toLong() * it.height / it.width).toInt().coerceIn(1, width * 4))
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    it.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap.asImageBitmap()
                }
            }.getOrNull()
        }

        override fun close() = synchronized(this) {
            if (!closed) renderer.close()
            closed = true
        }
    }
}.getOrNull()

actual val canBeDefault: Boolean = true

actual fun openAppSettings() {
    start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + AndroidPlatform.app.packageName)))
}

actual val canShare: Boolean = true

actual fun shareFiles(paths: List<String>): Boolean = runCatching {
    val uris = ArrayList(paths.map(::lend))
    val types = paths.map(::mimeOf).distinct()
    val type = types.singleOrNull() ?: types.map { it.substringBefore('/') }.distinct().singleOrNull()?.let { "$it/*" } ?: "*/*"
    val send = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).setType(type)
    if (uris.size == 1) send.putExtra(Intent.EXTRA_STREAM, uris[0]) else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    start(Intent.createChooser(send, null))
}.getOrDefault(false)

private fun decodeImage(path: String, px: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
    val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    // Phones store a photo as the sensor saw it, with the turn to apply beside it
    val turn = runCatching {
        when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)
    if (turn == 0f) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(turn) }, true)
}

/** AndroidSVG fetches nothing from outside the file. */
private fun drawSvg(path: String, px: Int): Bitmap? {
    if (File(path).length() > 5_000_000) return null
    val svg = File(path).inputStream().use { SVG.getFromInputStream(it) }
    val box = svg.documentViewBox
    val w = box?.width() ?: svg.documentWidth.takeIf { it > 0 } ?: 1f
    val h = box?.height() ?: svg.documentHeight.takeIf { it > 0 } ?: 1f
    if (box == null) svg.setDocumentViewBox(0f, 0f, w, h)
    val scale = px / maxOf(w, h)
    val bitmap = createBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
    svg.setDocumentWidth("100%")
    svg.setDocumentHeight("100%")
    svg.renderToCanvas(android.graphics.Canvas(bitmap))
    return bitmap
}

private fun draw(drawable: Drawable, px: Int): Bitmap =
    (drawable as? BitmapDrawable)?.bitmap ?: createBitmap(px, px).also {
        drawable.setBounds(0, 0, px, px)
        drawable.draw(android.graphics.Canvas(it))
    }

actual fun loadPicture(path: String, kind: Kind, px: Int): ImageBitmap? = runCatching {
    when (kind) {
        Kind.Image -> if (path.endsWith(".svg", ignoreCase = true)) drawSvg(path, px) else decodeImage(path, px)
        Kind.Video, Kind.Audio -> {
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(path)
                if (kind == Kind.Video) {
                    val frame = reader.frameAtTime ?: return null
                    val scale = minOf(1f, px.toFloat() / maxOf(frame.width, frame.height))
                    Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true)
                } else {
                    reader.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { Bitmap.createScaledBitmap(it, px, px, true) }
                }
            } finally {
                reader.release()
            }
        }
        Kind.Apk -> {
            val packages = AndroidPlatform.app.packageManager
            packages.getPackageArchiveInfo(path, 0)?.applicationInfo?.let { info ->
                info.sourceDir = path
                info.publicSourceDir = path
                draw(info.loadIcon(packages), px)
            }
        }
        else -> null
    }?.asImageBitmap()
}.getOrNull()

actual fun setModified(path: String, millis: Long) {
    runCatching { File(path).setLastModified(millis) }
}

actual fun filesChanged(paths: List<String>) {
    if (paths.isNotEmpty()) MediaScannerConnection.scanFile(AndroidPlatform.app, paths.take(500).toTypedArray(), null, null)
}

actual fun isAnimated(path: String): Boolean {
    if (Build.VERSION.SDK_INT < 28) return false
    val extension = extensionOf(File(path).name)
    if (extension != "gif" && extension != "webp") return false
    return runCatching {
        var moving = false
        ImageDecoder.decodeDrawable(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
            moving = info.isAnimated
            // Only the answer is wanted: decoded as small as can be
            decoder.setTargetSize(1, 1)
        }
        moving
    }.getOrDefault(false)
}

@Composable
actual fun AnimatedPicture(path: String, modifier: Modifier) {
    val drawable by produceState<Drawable?>(null, path) {
        value = withContext(IoDispatcher) {
            if (Build.VERSION.SDK_INT < 28) null else runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(File(path))) }.getOrNull()
        }
    }
    AndroidView(
        factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER; isClickable = false } },
        modifier = modifier,
        update = { view ->
            view.setImageDrawable(drawable)
            if (Build.VERSION.SDK_INT >= 28) (drawable as? AnimatedImageDrawable)?.start()
        },
    )
}

actual val canImport: Boolean = true

// The chooser of Android lists Drive, OneDrive and every cloud app installed: no account is asked here
@Composable
actual fun rememberImport(folder: String, onDone: (Int) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onDone)
    val into by rememberUpdatedState(folder)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val target = into
            val count = withContext(IoDispatcher) { runCatching { copyIn(uris, target) }.getOrDefault(-1) }
            latest(count)
        }
    }
    return { runCatching { picker.launch(arrayOf("*/*")) } }
}

private fun copyIn(uris: List<Uri>, folder: String): Int {
    val app = AndroidPlatform.app
    val written = mutableListOf<String>()
    for (uri in uris) {
        val given = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        // The name comes from the other app: only its last part is kept
        val safe = (given ?: "file").substringAfterLast('/').substringAfterLast('\\').trim('.').ifBlank { "file" }.takeLast(120)
        val file = File(folder, freeName(safe, false) { File(folder, it).exists() })
        val part = File(folder, file.name + ".part")
        try {
            app.contentResolver.openInputStream(uri)!!.use { input -> part.outputStream().use { input.copyTo(it) } }
            check(part.renameTo(file))
        } finally {
            part.delete()
        }
        written += file.absolutePath
    }
    filesChanged(written)
    return written.size
}

actual fun mediaFacts(path: String, kind: Kind): List<Pair<String, String>> = runCatching {
    val facts = mutableListOf<Pair<String, String>>()
    if (kind == Kind.Image) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth > 0) facts += "size" to "${bounds.outWidth} × ${bounds.outHeight}"
        val exif = ExifInterface(path)
        exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { facts += "taken" to it }
        listOfNotNull(exif.getAttribute(ExifInterface.TAG_MAKE), exif.getAttribute(ExifInterface.TAG_MODEL))
            .joinToString(" ").takeIf { it.isNotBlank() }?.let { facts += "camera" to it }
        val shot = listOfNotNull(
            exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0).takeIf { it > 0 }?.let { "f/$it" },
            exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0).takeIf { it > 0 }?.let { if (it < 1) "1/${(1 / it).toInt()} s" else "$it s" },
            exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)?.let { "ISO $it" },
        )
        if (shot.isNotEmpty()) facts += "settings" to shot.joinToString("  ·  ")
        val at = FloatArray(2)
        @Suppress("DEPRECATION")
        if (exif.getLatLong(at)) facts += "position" to "%.5f, %.5f".format(java.util.Locale.ROOT, at[0], at[1])
    } else if (kind == Kind.Video || kind == Kind.Audio) {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(path)
            fun read(key: Int) = reader.extractMetadata(key)?.takeIf { it.isNotBlank() }
            read(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { ms ->
                facts += "duration" to "%d:%02d".format(java.util.Locale.ROOT, ms / 60_000, ms / 1000 % 60)
            }
            val w = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val h = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            if (w != null && h != null) facts += "size" to "$w × $h"
            read(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { facts += "artist" to it }
            read(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { facts += "album" to it }
        } finally {
            reader.release()
        }
    }
    facts
}.getOrDefault(emptyList())

actual fun cloudHttpClient(): HttpClient = HttpClient(OkHttp)
