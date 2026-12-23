package com.sanobld.suite.clock

import com.sanobld.suite.clock.sound.RATE
import com.sanobld.suite.clock.sound.SleepSound
import com.sanobld.suite.clock.sound.Tone
import com.sanobld.suite.clock.sound.wav
import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SoundsTest {
    private fun loudness(s: FloatArray) = sqrt(s.sumOf { (it * it).toDouble() } / s.size)

    /** Every tone can be heard, never clips, and starts again without a click. */
    @Test
    fun tones() {
        for (t in Tone.entries) check(t.id, t.samples(), 0.03)
        for (t in SleepSound.entries) check(t.id, t.samples(), 0.02)
    }

    private fun check(name: String, s: FloatArray, least: Double) {
        assertTrue(s.all { abs(it) <= 0.91f }, "$name clips")
        assertTrue(loudness(s) > least, "$name is too quiet: ${loudness(s)}")
        val steps = (1 until s.size).map { abs(s[it] - s[it - 1]) }
        assertTrue(abs(s[0] - s.last()) <= steps.max() + 0.01f, "$name clicks when it starts again")
        System.getProperty("suite.shots")?.let { java.io.File(it, "$name.wav").apply { parentFile.mkdirs() }.writeBytes(wav(s)) }
    }

    @Test
    fun waveFile() {
        val samples = Tone.Pulse.samples()
        val stream = AudioSystem.getAudioInputStream(ByteArrayInputStream(wav(samples, 3)))
        assertEquals(RATE.toFloat(), stream.format.sampleRate)
        assertEquals(1, stream.format.channels)
        assertEquals(samples.size * 3L, stream.frameLength)
    }

    @Test
    fun fadeInFollowsTheTime() {
        assertEquals(0.05f, ClockEngine.volumeAt(0, 15_000, 1f), 0.001f)
        assertTrue(ClockEngine.volumeAt(7_500, 15_000, 1f) in 0.2f..0.4f)
        assertEquals(0.8f, ClockEngine.volumeAt(60_000, 15_000, 0.8f), 0.001f)
    }
}
