package com.sanobld.suite.maps.nav

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * The sound before an alert: two soft bell notes going up, quiet enough not to startle. Made here rather than
 * shipped as a file. 16 bit mono.
 */
object Chime {
    const val RATE = 22_050

    val samples: ShortArray by lazy {
        val length = (RATE * 0.55).toInt()
        val out = DoubleArray(length)
        // E5 then A5, the second a little after the first
        for ((note, start) in listOf(659.25 to 0.0, 880.0 to 0.14)) {
            val from = (start * RATE).toInt()
            for (i in from until length) {
                val t = (i - from).toDouble() / RATE
                // A slow attack and a long fade: no click, no sharp edge
                out[i] += sin(2 * PI * note * t) * min(1.0, t / 0.02) * exp(-t * 9)
            }
        }
        val fade = RATE / 20
        ShortArray(length) { (out[it] * 0.2 * min(1.0, (length - it).toDouble() / fade) * Short.MAX_VALUE).toInt().toShort() }
    }

    /** The same as a WAV file, for the players that want one. */
    fun wav(): ByteArray {
        val data = samples.size * 2
        val out = ByteArray(44 + data)
        fun text(at: Int, s: String) = s.forEachIndexed { i, c -> out[at + i] = c.code.toByte() }
        fun number(at: Int, value: Int, bytes: Int) = repeat(bytes) { out[at + it] = (value shr (8 * it)).toByte() }
        text(0, "RIFF"); number(4, 36 + data, 4); text(8, "WAVEfmt "); number(16, 16, 4); number(20, 1, 2); number(22, 1, 2)
        number(24, RATE, 4); number(28, RATE * 2, 4); number(32, 2, 2); number(34, 16, 2); text(36, "data"); number(40, data, 4)
        samples.forEachIndexed { i, v -> number(44 + i * 2, v.toInt(), 2) }
        return out
    }
}
