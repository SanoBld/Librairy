package com.sanobld.suite.recorder.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * Plays a sound faster or slower without changing the voice (WSOLA): short pieces are laid over one another, each taken
 * where it follows the last one best. A jump is only a piece taken elsewhere, so it makes no click.
 */
class Stretcher(private val format: PcmFormat, private val read: (frame: Long, out: ShortArray, frames: Int) -> Unit) {
    /** Frames given by each [next]. */
    val hop = format.sampleRate / 50
    private val search = format.sampleRate / 100
    private val ch = format.channels
    private val fade = FloatArray(hop) { 0.5f - 0.5f * cos(PI * (it + 0.5) / hop).toFloat() }
    private val area = ShortArray((2 * search + 2 * hop) * ch)
    private val follow = ShortArray(hop * ch)
    private var last = Long.MIN_VALUE

    /** The next piece, for the place [position] of the sound. */
    fun next(position: Long, speed: Float): ShortArray {
        val out = ShortArray(hop * ch)
        if (last == Long.MIN_VALUE) {
            read(position, out, hop)
            last = position
            return out
        }
        // How the sound would go on from the last piece
        val natural = last + hop
        read(natural, follow, hop)
        val best = if (abs(position - natural) <= 1 && speed == 1f) natural else {
            read(position - search, area, 2 * search + 2 * hop)
            position - search + bestOffset()
        }
        if (best == natural) {
            last = best
            return follow.copyOf()
        }
        val piece = ShortArray(hop * ch)
        read(best, piece, hop)
        for (i in out.indices) {
            val k = fade[i / ch]
            out[i] = (follow[i] * (1 - k) + piece[i] * k).toPcm()
        }
        last = best
        return out
    }

    fun reset() {
        last = Long.MIN_VALUE
    }

    private fun bestOffset(): Int {
        var best = search
        var score = -Float.MAX_VALUE
        fun tryAt(offset: Int, step: Int) {
            var dot = 0f
            var power = 1f
            var i = 0
            while (i < hop) {
                val a = follow[i * ch].toFloat()
                val b = area[(offset + i) * ch].toFloat()
                dot += a * b
                power += b * b
                i += step
            }
            val s = dot * abs(dot) / power
            if (s > score) {
                score = s
                best = offset
            }
        }
        var o = 0
        while (o <= 2 * search) {
            tryAt(o, 4)
            o += 4
        }
        val coarse = best
        score = -Float.MAX_VALUE
        for (f in maxOf(0, coarse - 4)..minOf(2 * search, coarse + 4)) tryAt(f, 2)
        return best
    }
}
