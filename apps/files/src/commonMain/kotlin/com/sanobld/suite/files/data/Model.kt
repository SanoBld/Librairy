package com.sanobld.suite.files.data

import kotlin.math.abs
import kotlin.math.roundToLong

/** One file or folder. [link] is a symbolic link: it is shown, never followed. */
data class Entry(
    val path: String,
    val name: String,
    val dir: Boolean,
    val size: Long = 0,
    val modified: Long = 0,
    val link: Boolean = false,
) {
    val hidden: Boolean get() = name.startsWith(".")
    val extension: String get() = extensionOf(name)
    val kind: Kind get() = if (dir) Kind.Folder else kindOf(name)
}

fun extensionOf(name: String): String = name.substringAfterLast('.', "").let { if (it.length == name.length - 1) "" else it.lowercase() }

enum class Kind { Folder, Image, Video, Audio, Document, Text, Archive, Apk, Other }

private val kinds: Map<String, Kind> = buildMap {
    fun put(kind: Kind, list: String) = list.split(' ').forEach { put(it, kind) }
    put(Kind.Image, "jpg jpeg png gif webp bmp heic heif avif svg tif tiff ico")
    put(Kind.Video, "mp4 mkv webm avi mov 3gp m4v ts flv wmv mpg mpeg")
    put(Kind.Audio, "mp3 m4a aac ogg opus flac wav mid midi amr wma")
    put(Kind.Document, "pdf doc docx odt fb2 xls xlsx ods ppt pptx odp epub rtf pages numbers key")
    put(Kind.Text, "txt md log csv tsv json xml yaml yml toml ini cfg conf properties html htm css js kt kts java py c h cpp hpp cs go rs rb php sh bat ps1 sql swift dart gradle srt vtt")
    put(Kind.Archive, "zip jar 7z rar tar gz tgz bz2 xz tbz2 txz")
    put(Kind.Apk, "apk apks apkm xapk")
}

fun kindOf(name: String): Kind = kinds[extensionOf(name)] ?: Kind.Other

/** Archives this app can read and unpack. The others are handed to another app. */
fun canExtract(name: String): Boolean {
    val n = name.lowercase()
    return ExtraArchives.supports(n) || n.endsWith(".zip") || n.endsWith(".jar") || n.endsWith(".tar") || n.endsWith(".tar.gz") || n.endsWith(".tgz") || n.endsWith(".gz")
}

/** Name without the extension a folder made from this archive would carry. */
fun archiveBaseName(name: String): String {
    val n = name.lowercase()
    for (end in listOf(".tar.gz", ".tar.bz2", ".tar.xz", ".tbz2", ".txz", ".tgz", ".tar", ".zip", ".jar", ".7z", ".bz2", ".xz", ".gz")) {
        if (n.endsWith(end) && name.length > end.length) return name.dropLast(end.length)
    }
    return name
}

enum class SortKey(val id: String) { Name("name"), Date("date"), Size("size"), Type("type") }

/** "img2" comes before "img10": digit runs are compared as numbers. */
fun naturalCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val x = a[i]
        val y = b[j]
        if (x.isDigit() && y.isDigit()) {
            var ei = i
            while (ei < a.length && a[ei].isDigit()) ei++
            var ej = j
            while (ej < b.length && b[ej].isDigit()) ej++
            val na = a.substring(i, ei).trimStart('0')
            val nb = b.substring(j, ej).trimStart('0')
            if (na.length != nb.length) return na.length - nb.length
            val c = na.compareTo(nb)
            if (c != 0) return c
            i = ei
            j = ej
        } else {
            val c = x.lowercaseChar().compareTo(y.lowercaseChar())
            if (c != 0) return c
            i++
            j++
        }
    }
    val rest = (a.length - i) - (b.length - j)
    return if (rest != 0) rest else a.compareTo(b)
}

fun sortEntries(list: List<Entry>, key: SortKey, ascending: Boolean, foldersFirst: Boolean = true): List<Entry> {
    val byName = Comparator<Entry> { a, b -> naturalCompare(a.name, b.name) }
    var order: Comparator<Entry> = when (key) {
        SortKey.Name -> byName
        SortKey.Date -> compareBy<Entry> { it.modified }.then(byName)
        SortKey.Size -> compareBy<Entry> { if (it.dir) 0L else it.size }.then(byName)
        SortKey.Type -> compareBy<Entry> { it.extension }.then(byName)
    }
    if (!ascending) order = order.reversed()
    return if (foldersFirst) list.sortedWith(compareByDescending<Entry> { it.dir }.then(order)) else list.sortedWith(order)
}

/** 1 536 -> "1,5 KB": units of 1024, one decimal under 10. [comma] for the languages that write it so. */
fun formatSize(bytes: Long, comma: Boolean = false, units: List<String> = listOf("B", "KB", "MB", "GB", "TB")): String {
    var v = abs(bytes).toDouble()
    var u = 0
    while (v >= 1023.5 && u < units.lastIndex) {
        v /= 1024
        u++
    }
    val number = if (u == 0 || v >= 9.95) v.roundToLong().toString() else {
        val tenths = (v * 10).roundToLong()
        "${tenths / 10}${if (comma) ',' else '.'}${tenths % 10}"
    }
    return "${if (bytes < 0) "-" else ""}$number ${units[u]}"
}

/** Why a name cannot be given to a file, or null when it can. */
enum class NameProblem { Empty, BadCharacter, Taken }

fun nameProblem(name: String, taken: (String) -> Boolean = { false }): NameProblem? = when {
    name.isBlank() || name == "." || name == ".." -> NameProblem.Empty
    // The set refused by the shared storage of Android, which also covers Windows
    name.any { it in "\\/:*?\"<>|" || it < ' ' } -> NameProblem.BadCharacter
    taken(name) -> NameProblem.Taken
    else -> null
}

/** "photo.jpg" -> "photo (2).jpg", the first one [exists] does not know. */
fun freeName(name: String, dir: Boolean, exists: (String) -> Boolean): String {
    if (!exists(name)) return name
    val dot = if (dir) -1 else name.lastIndexOf('.')
    val base = if (dot > 0) name.substring(0, dot) else name
    val end = if (dot > 0) name.substring(dot) else ""
    var n = 2
    while (exists("$base ($n)$end")) n++
    return "$base ($n)$end"
}
