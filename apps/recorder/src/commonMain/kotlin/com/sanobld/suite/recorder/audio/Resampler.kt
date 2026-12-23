package com.sanobld.suite.recorder.audio

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** Changes the rate of a mono sound given piece by piece, with a filter that keeps the high notes from folding back. */
class Resampler(private val from: Int, private val to: Int) {
    private val cutoff = minOf(1.0, to.toDouble() / from) * 0.94
    private val half = ceil(12 / cutoff).toInt()
    private val table: Array<FloatArray> = Array(PHASES + 1) { p ->
        val shift = p.toDouble() / PHASES
        val row = FloatArray(2 * half) { i ->
            val x = i - half + 1 - shift
            val window = 0.5 + 0.5 * cos(PI * (x / half).coerceIn(-1.0, 1.0))
            val s = PI * x * cutoff
            (cutoff * window * if (s == 0.0) 1.0 else sin(s) / s).toFloat()
        }
        val sum = row.sum()
        FloatArray(row.size) { row[it] / sum }
    }

    // Silence before the first sample, so that the first output has its full window
    private var held = FloatArray(half)
    private var heldStart = -half.toLong()
    private var produced = 0L

    fun process(input: FloatArray, count: Int = input.size): FloatArray {
        if (from == to) return input.copyOf(count)
        val data = held.copyOf(held.size + count)
        input.copyInto(data, held.size, 0, count)
        val end = heldStart + data.size
        val out = ArrayList<Float>((count.toLong() * to / from).toInt() + 2)
        while (true) {
            val whole = produced * from / to
            if (whole + half >= end) break
            val phase = ((produced * from % to) * PHASES / to).toInt()
            val row = table[phase]
            val at = (whole - half + 1 - heldStart).toInt()
            var sum = 0f
            for (i in row.indices) sum += row[i] * data[at + i]
            out += sum
            produced++
        }
        val keepFrom = (produced * from / to - half + 1).coerceIn(heldStart, end)
        held = data.copyOfRange((keepFrom - heldStart).toInt(), data.size)
        heldStart = keepFrom
        return out.toFloatArray()
    }

    /** What is left once the sound is over. */
    fun finish(): FloatArray = if (from == to) FloatArray(0) else process(FloatArray(half + 1))

    private companion object {
        const val PHASES = 256
    }
}

/** Changes rate and channels of a 16 bit sound. */
class PcmConverter(private val from: PcmFormat, private val to: PcmFormat) {
    private val lanes = List(if (from.channels == 1 || to.channels == 1) 1 else to.channels) { Resampler(from.sampleRate, to.sampleRate) }

    fun convert(samples: ShortArray, count: Int): ShortArray {
        if (from == to) return samples.copyOf(count)
        val frames = count / from.channels
        val done = lanes.mapIndexed { lane, r ->
            r.process(FloatArray(frames) { i ->
                if (from.channels == 1) samples[i].toFloat()
                else if (lanes.size == 1) (samples[2 * i] + samples[2 * i + 1]) / 2f
                else samples[2 * i + lane].toFloat()
            })
        }
        return ShortArray(done[0].size * to.channels) { i -> done[(i % to.channels).coerceAtMost(lanes.size - 1)][i / to.channels].toPcm() }
    }
}

internal fun Float.toPcm(): Short = toInt().coerceIn(-32768, 32767).toShort()
