package com.sanobld.suite.recorder.audio

import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.recorder.data.Library
import com.sanobld.suite.recorder.data.Recording
import com.sanobld.suite.recorder.data.deviceFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

enum class RecStatus { Idle, Recording, Paused }

/** The one recording being made. It lives with the app, not with a screen. */
class RecorderEngine(
    private val scope: CoroutineScope,
    private val library: Library,
    private val newInput: () -> PcmInput,
    private val newTitle: () -> String,
    /** Gets the key of a text when the microphone fails. */
    private val onError: (String) -> Unit,
) {
    private val wanted = MutableStateFlow(RecStatus.Idle)
    private val _status = MutableStateFlow(RecStatus.Idle)
    private val _elapsedMs = MutableStateFlow(0L)
    private val _markers = MutableStateFlow<List<Long>>(emptyList())
    private var job: Job? = null
    private var keep = true
    private var result: Recording? = null

    val status: StateFlow<RecStatus> = _status
    val elapsedMs: StateFlow<Long> = _elapsedMs
    val markers: StateFlow<List<Long>> = _markers

    /** Levels of the recording being made. It grows with [elapsedMs]. */
    var levels = Levels()
        private set

    fun start(format: PcmFormat) {
        if (_status.value != RecStatus.Idle || job?.isActive == true) return
        levels = Levels()
        _elapsedMs.value = 0
        _markers.value = emptyList()
        keep = true
        result = null
        wanted.value = RecStatus.Recording
        _status.value = RecStatus.Recording
        job = scope.launch(IoDispatcher) { run(format) }
    }

    fun pause() {
        wanted.compareAndSet(RecStatus.Recording, RecStatus.Paused)
    }

    fun resume() {
        wanted.compareAndSet(RecStatus.Paused, RecStatus.Recording)
    }

    fun mark() {
        val at = _elapsedMs.value
        if (_status.value != RecStatus.Idle) _markers.update { if (it.lastOrNull()?.let { last -> at - last < 300 } == true) it else it + at }
    }

    /** Ends and saves the recording. Null when there was nothing to save. */
    suspend fun stop(): Recording? {
        wanted.value = RecStatus.Idle
        job?.join()
        return result
    }

    /** Ends the recording and throws it away. */
    suspend fun discard() {
        keep = false
        stop()
    }

    private suspend fun run(format: PcmFormat) {
        val id = library.newId()
        val started = Clock.System.now().toEpochMilliseconds()
        var error: String? = null
        var writer: WavWriter? = null
        try {
            val file = WavWriter(deviceFiles, library.wav(id), format).also { writer = it }
            val meter = LevelMeter(format, levels::add)
            while (wanted.value != RecStatus.Idle) {
                if (wanted.value == RecStatus.Paused) {
                    file.sync()
                    _status.value = RecStatus.Paused
                    wanted.first { it != RecStatus.Paused }
                    continue
                }
                _status.value = RecStatus.Recording
                capture(file, format, meter)
            }
        } catch (_: Throwable) {
            // No microphone, microphone lost or disk full: what was recorded stays
            error = if (_elapsedMs.value == 0L) "recorder_err_mic" else "recorder_err_stopped"
        }
        runCatching { writer?.close() }
        val duration = writer?.let { format.msOf(it.frames) } ?: 0
        if (keep && duration > 0) {
            val r = Recording(id, newTitle(), started, duration, markers = _markers.value.filter { it < duration })
            runCatching { library.add(r, levels) }.onSuccess { result = r }.onFailure { error = "recorder_err_stopped" }
        } else {
            runCatching { library.deleteFiles(id) }
        }
        wanted.value = RecStatus.Idle
        _status.value = RecStatus.Idle
        error?.let(onError)
    }

    private fun capture(file: WavWriter, format: PcmFormat, meter: LevelMeter) {
        val input = newInput()
        try {
            val real = input.open(format)
            val convert = PcmConverter(real, format)
            val buffer = ShortArray(real.sampleRate / 20 * real.channels)
            var saved = file.frames
            while (wanted.value == RecStatus.Recording) {
                val n = input.read(buffer)
                check(n >= 0) { "Microphone lost" }
                val sound = convert.convert(buffer, n)
                file.write(sound)
                meter.feed(sound)
                _elapsedMs.value = format.msOf(file.frames)
                if (file.frames - saved >= format.sampleRate) {
                    file.sync()
                    saved = file.frames
                }
                if (file.size > MAX_WAV_BYTES) wanted.value = RecStatus.Idle
            }
        } finally {
            input.close()
        }
    }
}
