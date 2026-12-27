package com.sanobld.suite.files.data

import okio.FileSystem

/** A name inside an archive, without unpacking it. */
class ArchiveItem(val name: String, val dir: Boolean, val size: Long)

/**
 * Zip, tar, tar.gz and gz. Names that would leave the target folder ("../x") are refused.
 * Nothing already there is ever replaced: a taken name gets a number.
 */
expect object Archives {
    /** Writes [sources] into the zip [target]. */
    fun zip(fs: FileSystem, sources: List<String>, target: String, isCancelled: () -> Boolean, progress: (done: Long, total: Long, name: String) -> Unit)

    /** Unpacks [archive] into the folder [target], which is created. Returns the number of files written. */
    fun extract(fs: FileSystem, archive: String, target: String, isCancelled: () -> Boolean, progress: (name: String) -> Unit): Int

    /** What the archive holds. */
    fun contents(fs: FileSystem, archive: String, limit: Int): List<ArchiveItem>

    /** The files of a zip, whatever its own name ends with (office files are zips). */
    fun names(fs: FileSystem, archive: String, limit: Int): List<String>

    /** One entry of a zip, whole, or null when it is missing or longer than [max]. */
    fun read(fs: FileSystem, archive: String, entry: String, max: Int): ByteArray?
}

/** The parts of a name read in an archive, or null when it tries to get out of the target folder. */
fun safeParts(name: String): List<String>? {
    val parts = name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
    return if (parts.isEmpty() || parts.any { it == ".." || it.contains(':') || it.contains('\u0000') }) null else parts
}
