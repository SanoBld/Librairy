@file:OptIn(ExperimentalForeignApi::class)

package com.sanobld.suite.recorder.speech

import com.sanobld.suite.recorder.data.Segment
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.Foundation.NSLocale
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.Speech.SFTranscriptionSegment
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual fun createSpeechEngine(): SpeechEngine? = IosSpeech()

// Only the engines that need a model download anything
actual fun download(url: String, from: Long, onData: (ByteArray, Int) -> Unit): Unit = error("No download on iOS")

/** The speech recognition of iOS, forced to stay on the device. */
private class IosSpeech : SpeechEngine {
    override val needsModel = false
    private var recognizer: SFSpeechRecognizer? = null

    override suspend fun open(model: String?, language: String) {
        val allowed = suspendCancellableCoroutine { c ->
            SFSpeechRecognizer.requestAuthorization { c.resume(it == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized) }
        }
        check(allowed) { "Speech recognition refused" }
        val r = SFSpeechRecognizer(locale = NSLocale(regions[language] ?: language))
        check(r.supportsOnDeviceRecognition) { "Language not on this device" }
        recognizer = r
    }

    override suspend fun transcribe(samples: FloatArray): List<Segment> {
        val r = checkNotNull(recognizer)
        val request = SFSpeechAudioBufferRecognitionRequest()
        request.requiresOnDeviceRecognition = true
        request.shouldReportPartialResults = false
        val format = AVAudioFormat(standardFormatWithSampleRate = SPEECH_RATE.toDouble(), channels = 1u)
        val buffer = AVAudioPCMBuffer(pCMFormat = format, frameCapacity = samples.size.toUInt())
        buffer.frameLength = samples.size.toUInt()
        val lane = checkNotNull(buffer.floatChannelData?.get(0))
        for (i in samples.indices) lane[i] = samples[i]
        request.appendAudioPCMBuffer(buffer)
        request.endAudio()
        val words = suspendCancellableCoroutine { c ->
            val task = r.recognitionTaskWithRequest(request) { result, error ->
                if (!c.isActive) return@recognitionTaskWithRequest
                if (result != null && result.isFinal()) c.resume(result.bestTranscription.segments.filterIsInstance<SFTranscriptionSegment>())
                // Code 1110: no speech in this piece
                else if (error != null) if (error.code == 1110L) c.resume(emptyList()) else c.resumeWithException(IllegalStateException(error.localizedDescription))
            }
            c.invokeOnCancellation { task.cancel() }
        }
        return sentences(words.map { Segment((it.timestamp * 1000).toLong(), ((it.timestamp + it.duration) * 1000).toLong(), it.substring) })
    }

    override fun close() {
        recognizer = null
    }

    private companion object {
        val regions = mapOf(
            "fr" to "fr-FR", "en" to "en-US", "es" to "es-ES", "de" to "de-DE", "it" to "it-IT",
            "pt" to "pt-PT", "ja" to "ja-JP", "zh" to "zh-CN", "ru" to "ru-RU", "ar" to "ar-SA",
        )
    }
}
