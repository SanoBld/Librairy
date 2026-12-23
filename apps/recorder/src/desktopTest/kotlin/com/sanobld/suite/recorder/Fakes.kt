package com.sanobld.suite.recorder

import com.sanobld.suite.recorder.audio.PcmFormat
import com.sanobld.suite.recorder.audio.PcmInput
import com.sanobld.suite.recorder.audio.PcmOutput
import com.sanobld.suite.recorder.data.Segment
import com.sanobld.suite.recorder.speech.SpeechEngine
import okio.Path
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.sin

fun tempDir(): Path = Files.createTempDirectory("recorder").toFile().toOkioPath()

/** A tone of [hz] whose loudness comes and goes, like syllables. */
fun tone(frames: Int, rate: Int, hz: Double = 220.0, from: Long = 0, loud: Double = 0.5): ShortArray =
    ShortArray(frames) { (sin(2 * PI * hz * (from + it) / rate) * 32767 * loud).toInt().toShort() }

/** A microphone that hears a tone, [speed] times faster than real time. */
class FakeInput(private val real: PcmFormat? = null, private val speed: Int = 1) : PcmInput {
    private lateinit var format: PcmFormat
    private var at = 0L
    var closed = false

    override fun open(wanted: PcmFormat): PcmFormat = (real ?: wanted).also { format = it }

    override fun read(buffer: ShortArray): Int {
        val frames = buffer.size / format.channels
        Thread.sleep(maxOf(1, format.msOf(frames.toLong()) / speed))
        val loud = 0.08 + 0.6 * sin(at * 2.1 / format.sampleRate).let { it * it }
        val sound = tone(frames, format.sampleRate, from = at, loud = loud)
        for (i in buffer.indices) buffer[i] = sound[i / format.channels]
        at += frames
        return buffer.size
    }

    override fun close() {
        closed = true
    }
}

/** Speakers that count what they get, [speed] times faster than real time. */
class FakeOutput(private val speed: Int = 4) : PcmOutput {
    val frames = AtomicLong()
    private lateinit var format: PcmFormat

    override fun open(format: PcmFormat, onInterrupted: () -> Unit) {
        this.format = format
    }

    override fun write(samples: ShortArray) {
        val n = samples.size / format.channels
        frames.addAndGet(n.toLong())
        Thread.sleep(maxOf(1, format.msOf(n.toLong()) / speed))
    }

    override fun pendingFrames(): Long = 0
    override fun flush() = Unit
    override fun close() = Unit
}

class FakeSpeech(override val needsModel: Boolean = false, private val text: String = "Bonjour à tous. La réunion commence maintenant.") : SpeechEngine {
    override suspend fun open(model: String?, language: String) = Unit
    override suspend fun transcribe(samples: FloatArray): List<Segment> =
        listOf(Segment(0, samples.size / 16L, text), Segment(100, 200, "[Musique]"))
    override fun close() = Unit
}
