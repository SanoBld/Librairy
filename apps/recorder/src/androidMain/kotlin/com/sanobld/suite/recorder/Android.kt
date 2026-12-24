package com.sanobld.suite.recorder

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.recorder.audio.PcmFormat
import com.sanobld.suite.recorder.audio.PcmInput
import com.sanobld.suite.recorder.audio.PcmOutput
import com.sanobld.suite.recorder.data.Segment
import com.sanobld.suite.recorder.speech.SpeechEngine

internal class AndroidInput : PcmInput {
    private var record: AudioRecord? = null

    // The screen asks for the permission before it starts the engine
    @SuppressLint("MissingPermission")
    override fun open(wanted: PcmFormat): PcmFormat {
        val mask = if (wanted.channels == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val least = AudioRecord.getMinBufferSize(wanted.sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
        check(least > 0) { "Format refused" }
        val r = AudioRecord(MediaRecorder.AudioSource.MIC, wanted.sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT, maxOf(least * 2, wanted.sampleRate * wanted.frameBytes / 2))
        record = r
        check(r.state == AudioRecord.STATE_INITIALIZED) { "Microphone refused" }
        r.startRecording()
        check(r.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Microphone busy" }
        return wanted
    }

    override fun read(buffer: ShortArray): Int = record?.read(buffer, 0, buffer.size) ?: -1

    override fun close() {
        record?.runCatching { stop() }
        record?.release()
        record = null
    }
}

internal class AndroidOutput : PcmOutput {
    private lateinit var track: AudioTrack
    private var written = 0L
    private var channels = 1
    private var focus: AudioFocusRequest? = null
    private var unplugged: BroadcastReceiver? = null
    private val manager get() = AndroidPlatform.app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    override fun open(format: PcmFormat, onInterrupted: () -> Unit) {
        channels = format.channels
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val mask = if (channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val least = AudioTrack.getMinBufferSize(format.sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
        track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(format.sampleRate).setChannelMask(mask).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(maxOf(least, format.sampleRate / 5 * format.frameBytes))
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) onInterrupted() }
            .build()
        focus = request
        manager.requestAudioFocus(request)
        // Headphones pulled out: the recording must not go on through the speaker
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = onInterrupted()
        }
        unplugged = receiver
        ContextCompat.registerReceiver(AndroidPlatform.app, receiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
        track.play()
    }

    override fun write(samples: ShortArray) {
        val n = track.write(samples, 0, samples.size)
        check(n >= 0) { "Speakers lost" }
        written += n / channels
    }

    // The system counts on 32 bits, from the last flush
    override fun pendingFrames(): Long = (written - (track.playbackHeadPosition.toLong() and 0xFFFFFFFFL)).coerceAtLeast(0)

    override fun flush() {
        track.pause()
        track.flush()
        written = 0
        track.play()
    }

    override fun close() {
        unplugged?.let(AndroidPlatform.app::unregisterReceiver)
        unplugged = null
        focus?.let(manager::abandonAudioFocusRequest)
        focus = null
        if (::track.isInitialized) track.release()
    }
}

/** whisper.cpp, compiled with the app (apps/recorder/android/src/main/cpp). */
internal object WhisperLibrary {
    /** Looks in [folder] for the version made for this processor. */
    external fun load(folder: String)
    external fun open(model: String): Long
    external fun run(context: Long, samples: FloatArray, language: String, threads: Int): Int
    external fun count(context: Long): Int
    external fun text(context: Long, index: Int): ByteArray
    external fun start(context: Long, index: Int): Long
    external fun end(context: Long, index: Int): Long
    external fun close(context: Long)
}

internal class AndroidSpeech : SpeechEngine {
    override val needsModel = true
    private var context = 0L
    private var language = "en"

    override suspend fun open(model: String?, language: String) {
        this.language = language
        context = WhisperLibrary.open(checkNotNull(model))
        check(context != 0L)
    }

    override suspend fun transcribe(samples: FloatArray): List<Segment> {
        // Whisper refuses less than a second of sound
        val sound = if (samples.size < 20_000) samples.copyOf(20_000) else samples
        // The small cores of a phone slow the big ones down
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
        check(WhisperLibrary.run(context, sound, language, threads) == 0)
        return (0 until WhisperLibrary.count(context)).map { i ->
            Segment(WhisperLibrary.start(context, i) * 10, WhisperLibrary.end(context, i) * 10, WhisperLibrary.text(context, i).decodeToString())
        }
    }

    override fun close() {
        if (context != 0L) WhisperLibrary.close(context)
        context = 0
    }

    companion object {
        fun create(): AndroidSpeech? = try {
            System.loadLibrary("recorder")
            WhisperLibrary.load(AndroidPlatform.app.applicationInfo.nativeLibraryDir)
            AndroidSpeech()
        } catch (_: UnsatisfiedLinkError) {
            null
        }
    }
}
