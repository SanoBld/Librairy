package com.sanobld.suite.files

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import com.sanobld.suite.files.data.Kind
import okio.FileSystem

enum class VolumeKind { Internal, Card, Usb, Home, Root, Drive }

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
