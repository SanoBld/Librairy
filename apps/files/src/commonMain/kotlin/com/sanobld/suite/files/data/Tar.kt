package com.sanobld.suite.files.data

import okio.BufferedSource
import okio.IOException

/** One file of a tar archive, read in order. */
class TarItem(val name: String, val dir: Boolean, val size: Long)

/**
 * Reads a tar stream. [onItem] gets each file and folder; [read] then hands out its bytes through the source.
 * Links and devices are passed over: they could point outside the folder being filled.
 */
fun readTar(source: BufferedSource, onItem: (TarItem, BufferedSource, Long) -> Long) {
    var longName: String? = null
    while (!source.exhausted()) {
        val header = source.readByteArray(512)
        if (header.all { it == 0.toByte() }) break
        fun field(from: Int, length: Int): String {
            var end = from
            while (end < from + length && header[end] != 0.toByte()) end++
            return header.decodeToString(from, end)
        }
        val size = field(124, 12).trim().ifEmpty { "0" }.toLongOrNull(8) ?: throw IOException("not a tar archive")
        val type = header[156].toInt().toChar()
        val padding = (512 - size % 512) % 512
        if (type == 'L') { // GNU: the real name of the next item, when it is too long for the header
            longName = source.readByteString(size).utf8().trimEnd('\u0000')
            source.skip(padding)
            continue
        }
        val prefix = if (field(257, 5) == "ustar") field(345, 155) else ""
        val name = longName ?: (if (prefix.isEmpty()) field(0, 100) else "$prefix/${field(0, 100)}")
        longName = null
        var used = 0L
        when (type) {
            '0', '\u0000', '7' -> used = onItem(TarItem(name, false, size), source, size)
            '5' -> onItem(TarItem(name, true, 0), source, 0)
        }
        source.skip(size - used + padding)
    }
}
