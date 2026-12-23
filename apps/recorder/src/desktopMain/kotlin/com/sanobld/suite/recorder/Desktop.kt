package com.sanobld.suite.recorder

import com.sanobld.suite.core.platformKey
import com.sanobld.suite.recorder.audio.PcmFormat
import com.sanobld.suite.recorder.audio.PcmInput
import com.sanobld.suite.recorder.audio.PcmOutput
import com.sanobld.suite.recorder.data.Segment
import com.sanobld.suite.recorder.speech.SpeechEngine
import io.github.givimad.whisperjni.WhisperContext
import io.github.givimad.whisperjni.WhisperFullParams
import io.github.givimad.whisperjni.WhisperJNI
import io.github.givimad.whisperjni.WhisperSamplingStrategy
import java.nio.file.Path
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.TargetDataLine

// The window keeps the app alive: nothing to tell the system
actual fun onSoundUse(use: SoundUse) = Unit

internal fun PcmFormat.toJava() = AudioFormat(sampleRate.toFloat(), 16, channels, true, false)

internal class DesktopInput : PcmInput {
    private var line: TargetDataLine? = null
    private var bytes = ByteArray(0)

    override fun open(wanted: PcmFormat): PcmFormat {
        // Many microphones only know some formats: the first that opens is converted afterwards
        val formats = listOf(wanted) + listOf(48_000, 44_100, 16_000).flatMap { listOf(PcmFormat(it, 1), PcmFormat(it, 2)) }
        var failure: Exception? = null
        for (f in formats) {
            try {
                val l = AudioSystem.getLine(DataLine.Info(TargetDataLine::class.java, f.toJava())) as TargetDataLine
                l.open(f.toJava(), f.sampleRate / 5 * f.frameBytes)
                l.start()
                line = l
                return f
            } catch (e: Exception) {
                failure = e
            }
        }
        throw checkNotNull(failure)
    }

    override fun read(buffer: ShortArray): Int {
        val l = line ?: return -1
        if (bytes.size != buffer.size * 2) bytes = ByteArray(buffer.size * 2)
        val n = l.read(bytes, 0, bytes.size)
        // An unplugged microphone closes its line
        if (n <= 0) return if (l.isOpen && l.isActive) 0 else -1
        for (i in 0 until n / 2) buffer[i] = ((bytes[2 * i].toInt() and 0xFF) or (bytes[2 * i + 1].toInt() shl 8)).toShort()
        return n / 2
    }

    override fun close() {
        line?.run { stop(); close() }
        line = null
    }
}

internal class DesktopOutput : PcmOutput {
    private lateinit var line: SourceDataLine
    private var written = 0L
    private var bytes = ByteArray(0)
    private var channels = 1

    override fun open(format: PcmFormat, onInterrupted: () -> Unit) {
        channels = format.channels
        line = AudioSystem.getLine(DataLine.Info(SourceDataLine::class.java, format.toJava())) as SourceDataLine
        line.open(format.toJava(), format.sampleRate / 5 * format.frameBytes)
        line.start()
        written = line.longFramePosition
    }

    override fun write(samples: ShortArray) {
        if (bytes.size != samples.size * 2) bytes = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            bytes[2 * i] = samples[i].toByte()
            bytes[2 * i + 1] = (samples[i].toInt() shr 8).toByte()
        }
        line.write(bytes, 0, bytes.size)
        written += samples.size / channels
    }

    override fun pendingFrames(): Long = (written - line.longFramePosition).coerceAtLeast(0)

    override fun flush() {
        line.stop()
        line.flush()
        written = line.longFramePosition
        line.start()
    }

    override fun close() = line.close()
}

/** whisper.cpp, from the library whisper-jni. */
internal class DesktopSpeech : SpeechEngine {
    override val needsModel = true
    private val whisper = WhisperJNI()
    private var context: WhisperContext? = null
    private var language = "en"

    override suspend fun open(model: String?, language: String) {
        this.language = language
        context = checkNotNull(whisper.init(Path.of(checkNotNull(model))))
    }

    override suspend fun transcribe(samples: FloatArray): List<Segment> {
        val c = checkNotNull(context)
        val params = WhisperFullParams(WhisperSamplingStrategy.GREEDY).also {
            it.language = language
            it.nThreads = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 8)
            it.printProgress = false
            it.printTimestamps = false
            it.printRealtime = false
            it.suppressNonSpeechTokens = true
        }
        // Whisper refuses less than a second of sound
        val sound = if (samples.size < 20_000) samples.copyOf(20_000) else samples
        check(whisper.full(c, params, sound, sound.size) == 0)
        return (0 until whisper.fullNSegments(c)).map { i ->
            Segment(whisper.fullGetSegmentTimestamp0(c, i) * 10, whisper.fullGetSegmentTimestamp1(c, i) * 10, whisper.fullGetSegmentText(c, i))
        }
    }

    override fun close() {
        context?.close()
        context = null
    }

    companion object {
        /** Null where whisper-jni has no library (Windows on ARM). */
        fun create(): DesktopSpeech? {
            if (platformKey() == "windows_arm64") return null
            return try {
                WhisperJNI.loadLibrary()
                WhisperJNI.setLibraryLogger(null)
                DesktopSpeech()
            } catch (_: Throwable) {
                null
            }
        }
    }
}
