package com.sanobld.suite.files

import io.ktor.client.HttpClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.sanobld.suite.files.data.Kind
import okio.FileSystem

/** [Cloud] is the folder that the program of an online service keeps on a computer. */
enum class VolumeKind { Internal, Card, Usb, Home, Root, Drive, Cloud }

/** A storage, or a place that stands for one (the home folder of a computer). [total] is 0 when unknown. */
data class Volume(val path: String, val kind: VolumeKind, val label: String, val total: Long, val free: Long)

/** A usual folder of the system, shown as a shortcut. */
data class Place(val path: String, val id: String)

expect val systemFs: FileSystem

/** The storages, the main one first. */
expect fun volumes(): List<Volume>

/** Folders like Downloads or Pictures that exist. [Place.id]: downloads, documents, pictures, camera, music, movies. */
expect fun places(): List<Place>

/** False only on Android, until the person lets the app manage all files. */
expect fun hasFileAccess(): Boolean

/** Asks for that access; [onDone] runs when the person comes back. */
@Composable
expect fun rememberAccessRequest(onDone: () -> Unit): () -> Unit

/** Opens a file with the app of the system for it. False when there is none. */
expect fun openWithSystem(path: String): Boolean

/** True where files can be sent to another app (Android, iPhone). */
expect val canShare: Boolean

expect fun shareFiles(paths: List<String>): Boolean

/** A small picture of a file (image, video, music cover, app icon), at most about [px] wide, or null. */
expect fun loadPicture(path: String, kind: Kind, px: Int): ImageBitmap?

/** Gives a copied file the date of its source. */
expect fun setModified(path: String, millis: Long)

/** Tells the system that these files changed, so that the gallery follows. */
expect fun filesChanged(paths: List<String>)

/** Sends a file to another app, chosen in a list that leaves this one out. */
expect fun openWith(path: String): Boolean

/** True where a picture can be set as wallpaper or contact photo by the system (Android). */
expect val canSetAs: Boolean

expect fun setAs(path: String): Boolean

/** True where a PDF can be sent to a printer. */
expect val canPrint: Boolean

expect fun printPdf(path: String): Boolean

/** The pages of an open PDF. Calls may come from any thread. */
interface PdfFile {
    val count: Int

    /** Height over width of a page. */
    fun ratio(page: Int): Float
    fun render(page: Int, width: Int): ImageBitmap?
    fun close()
}

/** Null when the file is damaged or locked with a password. */
expect fun openPdf(path: String): PdfFile?

/** True where videos and music play inside the app (Android, iPhone). */
expect val canPlay: Boolean

/** Plays one video or music file, with its buttons. [chrome] shows or hides them, [onTap] asks to switch. */
@Composable
expect fun MediaPlayer(path: String, audio: Boolean, chrome: Boolean, onTap: () -> Unit, modifier: Modifier, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?, onClose: () -> Unit)

/** Hides the bars of the system while something is read or watched full screen. Restored on leaving. */
@Composable
expect fun Immersive(hidden: Boolean)

/** What another app asks of this one. */
sealed interface Request {
    /** Show this file. [copy] when it had to be copied aside: changes would not reach the original. */
    data class Show(val path: String, val copy: Boolean) : Request
    data class Browse(val path: String) : Request

    /** Give back one or several files to the app that asked. */
    data class Pick(val type: String, val multiple: Boolean) : Request
}

/** Hands over what other apps ask, once each. */
@Composable
expect fun ReceiveRequests(onRequest: (Request) -> Unit)

/** Closes the screen opened by another app, to go back to it. */
expect fun leave()

/** Answers a [Request.Pick] and leaves. An empty list cancels. */
expect fun answerPick(paths: List<String>)

/** True where the system lets an app be chosen to open files (Android). */
expect val canBeDefault: Boolean

/** The page of this app in the settings of the system. */
expect fun openAppSettings()

/** True when [MediaPlayer] draws its own previous and next buttons. */
expect val playerHasSkip: Boolean

/** True for a GIF or WebP that moves and can be shown moving here. */
expect fun isAnimated(path: String): Boolean

@Composable
expect fun AnimatedPicture(path: String, modifier: Modifier)

/** True where the system can lend files of other apps, cloud storages included (Android). */
expect val canImport: Boolean

/** Opens the chooser of the system, copies what is picked into [folder], then says how many. -1 on failure. */
@Composable
expect fun rememberImport(folder: String, onDone: (Int) -> Unit): () -> Unit

/**
 * What a picture, a video or a music file says about itself. Keys: size (in pixels), camera, settings, taken,
 * position, duration, artist, album.
 */
expect fun mediaFacts(path: String, kind: Kind): List<Pair<String, String>>

/** The connection to Google Drive and OneDrive. */
expect fun cloudHttpClient(): HttpClient

/** Android can put a file or a folder on the home screen. */
expect val canPin: Boolean
expect fun pin(path: String, label: String, dir: Boolean): Boolean

/** What a long press on the icon of the app offers: these folders. */
expect fun publishShortcuts(folders: List<Pair<String, String>>)
