package com.sanobld.suite.recorder.audio

import okio.FileSystem
import okio.Path

/** Parts of a recording that stay after a cut, in ms, in order and apart from each other. */
class Keeps(ranges: List<LongRange>) {
    val ranges: List<LongRange> = ranges.filter { it.last > it.first }
    val durationMs: Long get() = ranges.sumOf { it.last - it.first }

    /** Where the moment [ms] is after the cut, or null when it was removed. */
    fun map(ms: Long): Long? {
        var before = 0L
        for (r in ranges) {
            if (ms < r.first) return null
            if (ms <= r.last) return before + ms - r.first
            before += r.last - r.first
        }
        return null
    }

    companion object {
        fun only(selection: LongRange) = Keeps(listOf(selection))
        fun without(selection: LongRange, durationMs: Long) = Keeps(listOf(0L..selection.first, selection.last..durationMs))
    }
}

/** Writes the parts [keeps] of [from] into [to], with a short fade at each joint, and returns the new levels. */
fun cutWav(fs: FileSystem, from: Path, to: Path, keeps: Keeps, onProgress: (Float) -> Unit = {}): Levels {
    val reader = WavReader(fs, from)
    try {
        val format = reader.format
        val ch = format.channels
        val writer = WavWriter(fs, to, format)
        val levels = Levels()
        val meter = LevelMeter(format, levels::add)
        val fade = format.sampleRate / 100
        val buffer = ShortArray(format.sampleRate / 2 * ch)
        val total = format.framesOf(keeps.durationMs).coerceAtLeast(1)
        try {
            for (r in keeps.ranges) {
                val start = format.framesOf(r.first)
                val end = minOf(format.framesOf(r.last), reader.frames)
                var at = start
                while (at < end) {
                    val n = minOf(end - at, (buffer.size / ch).toLong()).toInt()
                    val got = reader.read(at, buffer, n)
                    if (got == 0) break
                    for (i in 0 until got) {
                        val pos = at + i
                        val k = minOf(if (start > 0) pos - start else fade.toLong(), if (end < reader.frames) end - 1 - pos else fade.toLong())
                        if (k < fade) for (c in 0 until ch) buffer[i * ch + c] = (buffer[i * ch + c] * k / fade).toShort()
                    }
                    writer.write(buffer, got * ch)
                    meter.feed(buffer, got * ch)
                    at += got
                    onProgress((writer.frames.toFloat() / total).coerceAtMost(1f))
                }
            }
        } finally {
            writer.close()
        }
        return levels
    } finally {
        reader.close()
    }
}
