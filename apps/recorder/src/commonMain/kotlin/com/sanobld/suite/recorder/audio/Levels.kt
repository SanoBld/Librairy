package com.sanobld.suite.recorder.audio

import kotlin.math.abs
import kotlin.math.log10

/** One level every 50 ms: enough to draw a waveform and to find the silences. */
const val LEVEL_MS = 50L

/** Quietest sound with a level above 0, in dB below the loudest one. */
private const val FLOOR_DB = 54f

/** Below this level nobody speaks (about -41 dB). */
const val SILENCE_LEVEL = 0.24f

/** Level (0 to 1) of a peak, on the scale of the ear. */
fun levelOf(peak: Int): Float = if (peak <= 0) 0f else (1f + 20f * log10(peak / 32768f) / FLOOR_DB).coerceIn(0f, 1f)

/** Turns sound into levels, whatever the size of the pieces it gets. */
class LevelMeter(private val format: PcmFormat, private val emit: (Byte) -> Unit) {
    private var peak = 0
    private var seen = 0L
    private var done = 0L

    fun feed(samples: ShortArray, count: Int = samples.size) {
        for (i in 0 until count) {
            val v = abs(samples[i].toInt())
            if (v > peak) peak = v
            if (i % format.channels == format.channels - 1 && ++seen >= (done + 1) * format.sampleRate * LEVEL_MS / 1000) {
                emit((levelOf(peak) * 255).toInt().toByte())
                peak = 0
                done++
            }
        }
    }
}

/** A growing list of levels that a screen can read while another thread adds to it. */
class Levels(initial: ByteArray = ByteArray(0)) {
    private var data = initial
    var size = initial.size
        private set

    fun add(level: Byte) {
        val n = size
        if (n == data.size) data = data.copyOf(maxOf(1024, n * 2))
        data[n] = level
        size = n + 1
    }

    operator fun get(i: Int): Float = if (i in 0 until size) (data[i].toInt() and 0xFF) / 255f else 0f

    fun toByteArray(): ByteArray = data.copyOf(size)

    /** [count] bars for the levels [from] until [to], each the loudest of its share. */
    fun bars(count: Int, from: Int = 0, to: Int = size): FloatArray = FloatArray(count) { b ->
        val a = from + ((to - from).toLong() * b / count).toInt()
        val z = maxOf(a + 1, from + ((to - from).toLong() * (b + 1) / count).toInt())
        var m = 0f
        for (i in a until minOf(z, to)) m = maxOf(m, this[i])
        m
    }

    /** Silences of at least [minMs], in ms, without the [marginMs] kept around the words. */
    fun silences(minMs: Long = 700, marginMs: Long = 150): List<LongRange> {
        val out = ArrayList<LongRange>()
        var start = -1
        for (i in 0..size) {
            if (i < size && this[i] < SILENCE_LEVEL) {
                if (start < 0) start = i
            } else if (start >= 0) {
                val a = start * LEVEL_MS
                val z = i * LEVEL_MS
                if (z - a >= minMs) out += (if (start == 0) 0 else a + marginMs)..(if (i == size) z else z - marginMs)
                start = -1
            }
        }
        return out
    }
}
