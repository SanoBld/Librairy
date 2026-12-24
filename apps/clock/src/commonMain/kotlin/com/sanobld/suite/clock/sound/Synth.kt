package com.sanobld.suite.clock.sound

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

// The sounds of the app are computed, not recorded: no file to ship and no licence to follow.

private const val TAU = 2 * PI

/** Notes of a tone. Times in seconds, [note] in semitones from A4 (440 Hz). */
private class Note(val at: Double, val note: Int, val length: Double, val gain: Double = 1.0)

enum class Tone(val id: String, private val seconds: Double, private val timbre: Timbre, private val notes: List<Note>) {
    /** Soft wooden keys that go up. */
    Dawn("dawn", 4.8, Timbre.Wood, listOf(-9, -5, -2, 3, 7, 3, 10, 7).mapIndexed { i, n -> Note(i * 0.3, n, 1.4, 0.7 + i * 0.04) } + listOf(Note(2.7, 15, 1.9), Note(2.7, 3, 1.9, 0.6))),
    /** Glass bells. */
    Crystal("crystal", 5.2, Timbre.Bell, listOf(Note(0.0, 10, 2.6), Note(0.45, 14, 2.6, 0.8), Note(0.9, 17, 2.8, 0.8), Note(1.8, 22, 3.0, 0.7), Note(2.7, 17, 2.4, 0.7), Note(3.15, 14, 2.0, 0.6))),
    /** The alarm clock everybody knows: four short beeps. */
    Pulse("pulse", 1.6, Timbre.Beep, (0..3).map { Note(it * 0.18, 14, 0.1) }),
    /** Dry blips, for the Nothing design. */
    Dots("dots", 2.4, Timbre.Blip, listOf(0 to 19, 1 to 19, 3 to 26, 4 to 19, 6 to 31, 8 to 19, 9 to 19, 11 to 26, 12 to 24, 14 to 14).map { (step, n) -> Note(step * 0.12, n, 0.07) }),
    /** Slow waves of chords. */
    Tide("tide", 8.0, Timbre.Pad, listOf(-14, -7, -2, 2).map { Note(0.0, it, 3.9, 0.7) } + listOf(-16, -9, -4, 0).map { Note(4.0, it, 3.9, 0.7) }),
    /** A pressing one, for heavy sleepers. */
    Siren("siren", 2.0, Timbre.Beep, (0..7).map { Note(it * 0.25, if (it % 2 == 0) 12 else 17, 0.2) }),
    ;

    fun source() = SoundSource.Wav(id) { wav(samples()) }

    /** One turn of the loop. What still rings at the end goes on over the start, so the loop has no seam. */
    fun samples(): FloatArray {
        val out = FloatArray((seconds * RATE).toInt())
        for (n in notes) {
            val f = 440.0 * 2.0.pow(n.note / 12.0)
            val start = (n.at * RATE).toInt()
            for (i in 0 until (n.length * RATE).toInt()) {
                out[(start + i) % out.size] += (timbre.at(f, i / RATE.toDouble(), n.length) * n.gain).toFloat()
            }
        }
        return out.normalized(0.9f)
    }
}

private enum class Timbre {
    Wood {
        override fun at(f: Double, t: Double, length: Double) =
            (sin(TAU * f * t) * exp(-3.2 * t) + 0.35 * sin(TAU * f * 3.93 * t) * exp(-11 * t) + 0.12 * sin(TAU * f * 9.2 * t) * exp(-28 * t)) * edge(t, length)
    },
    Bell {
        override fun at(f: Double, t: Double, length: Double) =
            (sin(TAU * f * t) * exp(-1.6 * t) + 0.5 * sin(TAU * f * 2.0 * t) * exp(-2.4 * t) + 0.3 * sin(TAU * f * 2.76 * t) * exp(-3.8 * t) + 0.12 * sin(TAU * f * 5.4 * t) * exp(-7 * t)) * edge(t, length)
    },
    Beep {
        override fun at(f: Double, t: Double, length: Double) =
            (sin(TAU * f * t) + 0.33 * sin(TAU * f * 3 * t) + 0.15 * sin(TAU * f * 5 * t)) * edge(t, length)
    },
    Blip {
        override fun at(f: Double, t: Double, length: Double) =
            (sin(TAU * f * t) + 0.5 * sin(TAU * f * 2 * t)) * exp(-22 * t) * edge(t, length)
    },
    Pad {
        override fun at(f: Double, t: Double, length: Double): Double {
            val swell = sin(PI * (t / length).coerceIn(0.0, 1.0)).pow(1.3)
            return (sin(TAU * f * t) + 0.6 * sin(TAU * f * 1.003 * t) + 0.25 * sin(TAU * f * 2.001 * t)) * swell
        }
    }, ;

    /** One sample, [t] seconds after the start of the note. */
    abstract fun at(f: Double, t: Double, length: Double): Double

    /** Short fades at both ends, against clicks. */
    protected fun edge(t: Double, length: Double): Double = minOf(1.0, t / 0.004, (length - t) / 0.02).coerceAtLeast(0.0)
}

/** Steady sounds to fall asleep. */
enum class SleepSound(val id: String) {
    Rain("rain"), Ocean("ocean"), Brown("brown"), Fan("fan");

    fun source() = SoundSource.Wav("sleep-$id") { wav(samples()) }

    fun samples(): FloatArray {
        val length = 16 * RATE
        // A bit more than the loop: the extra end melts into the start
        val blend = 2 * RATE
        val raw = FloatArray(length + blend)
        val random = Random(id.hashCode())
        var brown = 0.0
        var low = 0.0
        var smooth = 0.0
        for (i in raw.indices) {
            val t = i / RATE.toDouble()
            val white = random.nextDouble(-1.0, 1.0)
            brown = (brown + 0.02 * white) / 1.02
            low += 0.25 * (white - low)
            smooth += 0.06 * (white - smooth)
            raw[i] = when (this) {
                Rain -> (white - low) * 0.35 + low * 0.25 + (if (random.nextInt(900) == 0) random.nextDouble(-1.0, 1.0) else 0.0)
                Ocean -> {
                    // Two waves in one turn of the loop
                    val wave = 0.5 - 0.5 * sin(TAU * t / 8 + PI / 2)
                    brown * 5 * (0.3 + 0.7 * wave) + smooth * 0.8 * wave.pow(3)
                }
                Brown -> brown * 6
                Fan -> smooth * 0.7 + brown * 3 + 0.05 * sin(TAU * 96 * t) + 0.03 * sin(TAU * 192 * t)
            }.toFloat()
        }
        val out = FloatArray(length)
        for (i in 0 until length) {
            out[i] = if (i < blend) {
                val k = i / blend.toFloat()
                // Equal power: the loudness does not dip in the middle
                raw[i] * kotlin.math.sqrt(k) + raw[length + i] * kotlin.math.sqrt(1 - k)
            } else raw[i]
        }
        return out.normalized(0.8f)
    }
}

const val RATE = 22_050

private fun FloatArray.normalized(peak: Float): FloatArray {
    val max = maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-6f)
    for (i in indices) this[i] = this[i] / max * peak
    return this
}

/** 16 bit mono WAV file, [turns] times the samples. */
fun wav(samples: FloatArray, turns: Int = 1): ByteArray {
    val data = samples.size * 2 * turns
    val out = ByteArray(44 + data)
    var p = 0
    fun text(s: String) = s.forEach { out[p++] = it.code.toByte() }
    fun int(v: Int, bytes: Int) = repeat(bytes) { out[p++] = (v shr (8 * it)).toByte() }
    text("RIFF"); int(36 + data, 4); text("WAVEfmt "); int(16, 4); int(1, 2); int(1, 2)
    int(RATE, 4); int(RATE * 2, 4); int(2, 2); int(16, 2); text("data"); int(data, 4)
    repeat(turns) { for (s in samples) int((s.coerceIn(-1f, 1f) * 32767).toInt(), 2) }
    return out
}
