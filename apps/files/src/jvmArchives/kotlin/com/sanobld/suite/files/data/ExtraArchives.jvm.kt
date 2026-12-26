package com.sanobld.suite.files.data

import okio.Source
import okio.source
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.File
import java.io.InputStream

actual object ExtraArchives {
    private val ends = listOf(".7z", ".tar.bz2", ".tbz2", ".tar.xz", ".txz", ".bz2", ".xz")

    actual fun supports(name: String): Boolean = name.lowercase().let { n -> ends.any { n.endsWith(it) } }

    actual fun forEach(archive: String, visit: (name: String, dir: Boolean, size: Long, read: () -> Source) -> Unit) {
        val file = File(archive)
        val name = file.name.lowercase()
        if (name.endsWith(".7z")) {
            // A limit on memory: a crafted archive could ask for gigabytes to unpack
            SevenZFile.builder().setFile(file).setMaxMemoryLimitKiB(256 * 1024).get().use { seven ->
                while (true) {
                    val entry = seven.nextEntry ?: break
                    visit(entry.name, entry.isDirectory, entry.size) { seven.getInputStream(entry).source() }
                }
            }
            return
        }
        fun unpacked(): InputStream {
            val raw = file.inputStream().buffered()
            return if (name.endsWith("bz2")) BZip2CompressorInputStream(raw, true) else XZCompressorInputStream(raw, true, 256 * 1024)
        }
        if (name.endsWith(".tar.bz2") || name.endsWith(".tbz2") || name.endsWith(".tar.xz") || name.endsWith(".txz")) {
            TarArchiveInputStream(unpacked()).use { tar ->
                while (true) {
                    val entry = tar.nextEntry ?: break
                    // Links are left out: one could point out of the folder
                    if (entry.isSymbolicLink || entry.isLink) continue
                    visit(entry.name, entry.isDirectory, entry.size) { object : java.io.FilterInputStream(tar) { override fun close() {} }.source() }
                }
            }
        } else {
            unpacked().use { stream -> visit(file.name.substringBeforeLast('.'), false, -1) { stream.source() } }
        }
    }
}
