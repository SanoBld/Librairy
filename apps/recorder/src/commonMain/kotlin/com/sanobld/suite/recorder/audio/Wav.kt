package com.sanobld.suite.recorder.audio

import okio.FileHandle
import okio.FileSystem
import okio.Path

private const val HEADER = 44

/** Largest file the WAV format can describe, with some margin. */
const val MAX_WAV_BYTES = 0xFFFFFFFFL - 1_000_000

/**
 * Writes a 16 bit WAV file as the sound comes. After each [sync] the file on disk is complete: when the app or the
 * phone stops in the middle of a recording, everything up to the last one can be played.
 */
class WavWriter(fs: FileSystem, path: Path, val format: PcmFormat) {
    private val file: FileHandle = fs.openReadWrite(path)
    private var bytes = ByteArray(0)
    var frames = 0L
        private set

    val size: Long get() = HEADER + frames * format.frameBytes

    init {
        file.resize(0)
        writeHeader()
    }

    fun write(samples: ShortArray, count: Int = samples.size) {
        if (bytes.size < count * 2) bytes = ByteArray(count * 2)
        for (i in 0 until count) {
            val v = samples[i].toInt()
            bytes[2 * i] = v.toByte()
            bytes[2 * i + 1] = (v shr 8).toByte()
        }
        file.write(size, bytes, 0, count * 2)
        frames += count / format.channels
    }

    fun sync() {
        writeHeader()
        file.flush()
    }

    fun close() {
        try {
            sync()
        } finally {
            file.close()
        }
    }

    private fun writeHeader() {
        val data = frames * format.frameBytes
        val h = ByteArray(HEADER)
        fun text(at: Int, s: String) = s.forEachIndexed { i, c -> h[at + i] = c.code.toByte() }
        fun int(at: Int, v: Long, n: Int = 4) { for (i in 0 until n) h[at + i] = (v shr (8 * i)).toByte() }
        text(0, "RIFF"); int(4, data + HEADER - 8); text(8, "WAVEfmt "); int(16, 16)
        int(20, 1, 2); int(22, format.channels.toLong(), 2); int(24, format.sampleRate.toLong())
        int(28, format.sampleRate.toLong() * format.frameBytes); int(32, format.frameBytes.toLong(), 2); int(34, 16, 2)
        text(36, "data"); int(40, data)
        file.write(0, h, 0, HEADER)
    }
}

/** Reads a 16 bit WAV file from any place in it. */
class WavReader(fs: FileSystem, path: Path) {
    private val file: FileHandle = fs.openReadOnly(path)
    private var bytes = ByteArray(0)
    private var dataStart = 0L
    val format: PcmFormat
    val frames: Long

    init {
        var found: PcmFormat? = null
        var length = -1L
        try {
            val size = file.size()
            val h = ByteArray(24)
            require(readFully(0, h, 12) == 12 && h.text(0) == "RIFF" && h.text(8) == "WAVE") { "Not a WAV file" }
            var at = 12L
            while (at + 8 <= size) {
                readFully(at, h, 8)
                val id = h.text(0)
                val chunk = h.int(4, 4)
                if (id == "fmt ") {
                    readFully(at + 8, h, 16)
                    require(h.int(14, 2) == 16L) { "Only 16 bit WAV files are read" }
                    found = PcmFormat(h.int(4, 4).toInt(), h.int(2, 2).toInt())
                } else if (id == "data") {
                    dataStart = at + 8
                    // Only our own files are read, and their sound is last: the header can be late on it when a
                    // recording was cut short, so the size of the file says how much there is
                    length = size - dataStart
                    break
                }
                at += 8 + chunk + (chunk and 1)
            }
            require(found != null && found.channels in 1..2 && found.sampleRate > 0 && length >= 0) { "Not a WAV file" }
        } catch (e: Exception) {
            file.close()
            throw e
        }
        format = found
        frames = length / format.frameBytes
    }

    /** Puts up to [count] frames in [out] from [frame]. Outside the file, silence. Returns the number of real frames. */
    fun read(frame: Long, out: ShortArray, count: Int = out.size / format.channels): Int {
        val ch = format.channels
        out.fill(0, 0, count * ch)
        val skip = (-frame).coerceIn(0L, count.toLong()).toInt()
        val from = frame.coerceAtLeast(0)
        val n = minOf((count - skip).toLong(), frames - from).coerceAtLeast(0).toInt()
        if (n == 0) return 0
        val len = n * format.frameBytes
        if (bytes.size < len) bytes = ByteArray(len)
        val got = readFully(dataStart + from * format.frameBytes, bytes, len) / format.frameBytes
        for (i in 0 until got * ch) {
            out[skip * ch + i] = ((bytes[2 * i].toInt() and 0xFF) or (bytes[2 * i + 1].toInt() shl 8)).toShort()
        }
        return got
    }

    fun close() = file.close()

    private fun readFully(at: Long, into: ByteArray, count: Int): Int {
        var done = 0
        while (done < count) {
            val n = file.read(at + done, into, done, count - done)
            if (n <= 0) break
            done += n
        }
        return done
    }

    private fun ByteArray.text(at: Int) = decodeToString(at, at + 4)
    private fun ByteArray.int(at: Int, n: Int): Long = (0 until n).fold(0L) { v, i -> v or ((this[at + i].toLong() and 0xFF) shl (8 * i)) }
}
