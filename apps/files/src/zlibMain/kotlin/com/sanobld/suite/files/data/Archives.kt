package com.sanobld.suite.files.data

import kotlinx.coroutines.CancellationException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import okio.BufferedSink
import okio.BufferedSource
import okio.Deflater
import okio.DeflaterSink
import okio.FileSystem
import okio.GzipSource
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.Sink
import okio.Timeout
import okio.buffer
import okio.openZip
import okio.use

actual object Archives {

    actual fun zip(fs: FileSystem, sources: List<String>, target: String, isCancelled: () -> Boolean, progress: (done: Long, total: Long, name: String) -> Unit) {
        val engine = FileEngine(fs)
        val total = engine.totals(sources, isCancelled).bytes
        val out = target.toPath()
        val part = out.parent!! / ".${out.name.take(80)}.part"
        var done = 0L
        try {
            fs.sink(part).buffer().use { sink ->
                val writer = ZipWriter(sink)
                fun add(p: Path, name: String) {
                    stop(isCancelled)
                    val m = fs.metadataOrNull(p) ?: return
                    // Links are left out: what they point to may be anywhere
                    if (m.symlinkTarget != null || p == part || p == out) return
                    val time = m.lastModifiedAtMillis ?: 0
                    if (m.isDirectory) {
                        writer.folder("$name/", time)
                        fs.list(p).forEach { add(it, "$name/${it.name}") }
                    } else {
                        fs.source(p).buffer().use { src ->
                            writer.file(name, time, m.size ?: 0, src, isCancelled) { n ->
                                done += n
                                progress(done, total, p.name)
                            }
                        }
                    }
                }
                sources.forEach { add(it.toPath(), it.toPath().name) }
                writer.finish()
            }
            fs.atomicMove(part, out)
        } catch (e: Throwable) {
            runCatching { fs.delete(part, mustExist = false) }
            throw e
        }
    }

    actual fun extract(fs: FileSystem, archive: String, target: String, isCancelled: () -> Boolean, progress: (name: String) -> Unit): Int {
        val path = archive.toPath()
        val out = target.toPath()
        fs.createDirectories(out)
        var count = 0

        fun write(parts: List<String>, fill: (BufferedSink) -> Unit) {
            var folder = out
            for (p in parts.dropLast(1)) {
                folder /= p
                if (!fs.exists(folder)) fs.createDirectory(folder)
            }
            val name = freeName(parts.last(), false) { fs.exists(folder / it) }
            progress(name)
            val file = folder / name
            try {
                fs.sink(file).buffer().use(fill)
            } catch (e: Throwable) {
                runCatching { fs.delete(file, mustExist = false) }
                throw e
            }
            count++
        }

        fun copy(from: BufferedSource, to: BufferedSink, length: Long) {
            var left = length
            val buffer = ByteArray(64 * 1024)
            while (left != 0L) {
                stop(isCancelled)
                val n = from.read(buffer, 0, if (left < 0) buffer.size else minOf(left, buffer.size.toLong()).toInt())
                if (n < 0) {
                    if (left > 0) throw IOException("cut archive")
                    break
                }
                to.write(buffer, 0, n)
                if (left > 0) left -= n
            }
        }

        val lower = path.name.lowercase()
        when {
            lower.endsWith(".zip") || lower.endsWith(".jar") -> {
                val zip = fs.openZip(path)
                for (item in zip.listRecursively("/".toPath())) {
                    stop(isCancelled)
                    val parts = safeParts(item.toString()) ?: continue
                    if (zip.metadata(item).isDirectory) {
                        fs.createDirectories(parts.fold(out) { p, s -> p / s })
                    } else {
                        write(parts) { sink -> zip.source(item).buffer().use { copy(it, sink, -1) } }
                    }
                }
            }
            lower.endsWith(".tar") || lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> {
                val raw = fs.source(path)
                (if (lower.endsWith(".tar")) raw else GzipSource(raw)).buffer().use { source ->
                    readTar(source) { item, src, size ->
                        stop(isCancelled)
                        val parts = safeParts(item.name)
                        when {
                            parts == null -> 0L
                            item.dir -> {
                                fs.createDirectories(parts.fold(out) { p, s -> p / s })
                                0L
                            }
                            else -> {
                                write(parts) { copy(src, it, size) }
                                size
                            }
                        }
                    }
                }
            }
            ExtraArchives.supports(lower) -> ExtraArchives.forEach(archive) { name, dir, size, read ->
                stop(isCancelled)
                val parts = safeParts(name) ?: return@forEach
                if (dir) fs.createDirectories(parts.fold(out) { p, s -> p / s })
                else write(parts) { sink -> copy(read().buffer(), sink, size) }
            }
            lower.endsWith(".gz") -> GzipSource(fs.source(path)).buffer().use { source ->
                write(listOf(path.name.dropLast(3).ifEmpty { "file" })) { copy(source, it, -1) }
            }
            else -> throw IOException("unknown archive")
        }
        return count
    }

    actual fun names(fs: FileSystem, archive: String, limit: Int): List<String> =
        fs.openZip(archive.toPath()).listRecursively("/".toPath()).take(limit).map { it.toString().trimStart('/') }.toList()

    actual fun read(fs: FileSystem, archive: String, entry: String, max: Int): ByteArray? {
        val zip = fs.openZip(archive.toPath())
        val at = "/".toPath() / entry
        val size = zip.metadataOrNull(at)?.size ?: return null
        return if (size > max) null else zip.read(at) { readByteArray() }
    }

    actual fun contents(fs: FileSystem, archive: String, limit: Int): List<ArchiveItem> {
        val path = archive.toPath()
        val lower = path.name.lowercase()
        val out = mutableListOf<ArchiveItem>()
        if (ExtraArchives.supports(lower)) {
            try {
                ExtraArchives.forEach(archive) { name, dir, size, _ ->
                    out += ArchiveItem(name.trimEnd('/'), dir, size.coerceAtLeast(0))
                    if (out.size >= limit) throw CancellationException("enough")
                }
            } catch (_: CancellationException) {
            }
            return out
        }
        if (lower.endsWith(".zip") || lower.endsWith(".jar")) {
            val zip = fs.openZip(path)
            for (item in zip.listRecursively("/".toPath())) {
                val m = zip.metadata(item)
                out += ArchiveItem(item.toString().trimStart('/'), m.isDirectory, m.size ?: 0)
                if (out.size >= limit) break
            }
        } else if (lower.endsWith(".tar") || lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) {
            val raw = fs.source(path)
            try {
                (if (lower.endsWith(".tar")) raw else GzipSource(raw)).buffer().use { source ->
                    readTar(source) { item, _, _ ->
                        out += ArchiveItem(item.name.trimEnd('/'), item.dir, item.size)
                        if (out.size >= limit) throw CancellationException("enough")
                        0L
                    }
                }
            } catch (_: CancellationException) {
            }
        } else if (lower.endsWith(".gz")) {
            out += ArchiveItem(path.name.dropLast(3), false, 0)
        }
        return out.sortedBy { it.name.lowercase() }
    }

    private fun stop(isCancelled: () -> Boolean) {
        if (isCancelled()) throw CancellationException("stopped")
    }
}

/**
 * A plain zip writer: names in UTF-8, sizes written after each file, zip64 when a size, an offset or the number
 * of files passes the old limits. Already compressed files cost little to deflate again, so no special case.
 */
private class ZipWriter(private val out: BufferedSink) {
    private class Record(val name: ByteArray, val time: Int, val crc: Int, val packed: Long, val size: Long, val offset: Long, val method: Int)

    private val records = mutableListOf<Record>()
    private var written = 0L

    private fun emit(bytes: ByteArray) {
        out.write(bytes)
        written += bytes.size
    }

    private class Bytes {
        val buffer = okio.Buffer()
        fun u16(v: Int) = apply { buffer.writeShortLe(v) }
        fun u32(v: Long) = apply { buffer.writeIntLe(v.toInt()) }
        fun u64(v: Long) = apply { buffer.writeLongLe(v) }
        fun raw(v: ByteArray) = apply { buffer.write(v) }
        fun done() = buffer.readByteArray()
    }

    fun folder(name: String, millis: Long) {
        val n = name.encodeToByteArray()
        val time = dosTime(millis)
        records += Record(n, time, 0, 0, 0, written, 0)
        emit(Bytes().u32(0x04034b50).u16(20).u16(0x0800).u16(0).u32(time.toLong()).u32(0).u32(0).u32(0).u16(n.size).u16(0).raw(n).done())
    }

    fun file(name: String, millis: Long, expected: Long, source: BufferedSource, isCancelled: () -> Boolean, onBytes: (Int) -> Unit) {
        val n = name.encodeToByteArray()
        val time = dosTime(millis)
        val offset = written
        // Sizes are not known yet: they follow the data (flag 8), in 64 bits for a very big file only
        val huge = expected >= 0xF0000000L
        val header = Bytes().u32(0x04034b50).u16(if (huge) 45 else 20).u16(0x0808).u16(8).u32(time.toLong()).u32(0)
            .u32(if (huge) MAX else 0).u32(if (huge) MAX else 0).u16(n.size).u16(if (huge) 20 else 0).raw(n)
        if (huge) header.u16(1).u16(16).u64(0).u64(0)
        emit(header.done())
        var crc = -1
        var size = 0L
        var packed = 0L
        // Counts what comes out of the deflater, and keeps the zip open when the deflater closes
        val counting = object : Sink {
            override fun write(source: okio.Buffer, byteCount: Long) {
                out.write(source, byteCount)
                packed += byteCount
            }
            override fun flush() = out.flush()
            override fun timeout(): Timeout = out.timeout()
            override fun close() = out.flush()
        }
        val deflater = DeflaterSink(counting, Deflater(6, true))
        val chunk = okio.Buffer()
        val bytes = ByteArray(64 * 1024)
        deflater.use { sink ->
            while (true) {
                if (isCancelled()) throw CancellationException("stopped")
                val read = source.read(bytes)
                if (read < 0) break
                for (i in 0 until read) crc = (crc ushr 8) xor crcTable[(crc xor bytes[i].toInt()) and 0xFF]
                chunk.write(bytes, 0, read)
                sink.write(chunk, read.toLong())
                size += read
                onBytes(read)
            }
        }
        written += packed
        crc = crc.inv()
        val tail = Bytes().u32(0x08074b50).u32(crc.toLong())
        if (huge) tail.u64(packed).u64(size) else tail.u32(packed).u32(size)
        emit(tail.done())
        records += Record(n, time, crc, packed, size, offset, 8)
    }

    fun finish() {
        val start = written
        for (r in records) {
            val big = r.size >= MAX || r.packed >= MAX || r.offset >= MAX
            val extra = if (big) Bytes().u16(1).u16(24).u64(r.size).u64(r.packed).u64(r.offset).done() else ByteArray(0)
            emit(
                Bytes().u32(0x02014b50).u16(45).u16(if (big) 45 else 20).u16(if (r.method == 8) 0x0808 else 0x0800).u16(r.method)
                    .u32(r.time.toLong()).u32(r.crc.toLong()).u32(if (big) MAX else r.packed).u32(if (big) MAX else r.size)
                    .u16(r.name.size).u16(extra.size).u16(0).u16(0).u16(0).u32(0).u32(if (big) MAX else r.offset).raw(r.name).raw(extra).done(),
            )
        }
        val length = written - start
        val many = records.size >= 0xFFFF || start >= MAX || length >= MAX
        if (many) {
            val end = written
            emit(Bytes().u32(0x06064b50).u64(44).u16(45).u16(45).u32(0).u32(0).u64(records.size.toLong()).u64(records.size.toLong()).u64(length).u64(start).done())
            emit(Bytes().u32(0x07064b50).u32(0).u64(end).u32(1).done())
        }
        val count = if (many) 0xFFFF else records.size
        emit(Bytes().u32(0x06054b50).u16(0).u16(0).u16(count).u16(count).u32(if (many) MAX else length).u32(if (many) MAX else start).u16(0).done())
    }

    private companion object {
        const val MAX = 0xFFFFFFFFL
        val crcTable = IntArray(256) { i ->
            var c = i
            repeat(8) { c = if (c and 1 != 0) 0xEDB88320.toInt() xor (c ushr 1) else c ushr 1 }
            c
        }

        /** Date and time in the format of MS-DOS, which zip uses (two second steps, from 1980). */
        fun dosTime(millis: Long): Int {
            val t = kotlin.time.Instant.fromEpochMilliseconds(millis)
            val d = t.toLocalDateTime(TimeZone.currentSystemDefault())
            return (((d.year - 1980).coerceIn(0, 127) shl 25) or (d.monthNumber shl 21) or (d.dayOfMonth shl 16) or (d.hour shl 11) or (d.minute shl 5) or (d.second / 2))
        }
    }
}
