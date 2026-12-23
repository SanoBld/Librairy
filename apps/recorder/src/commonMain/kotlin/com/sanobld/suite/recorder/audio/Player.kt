package com.sanobld.suite.recorder.audio

import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.recorder.data.Library
import com.sanobld.suite.recorder.data.deviceFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f)

/** Plays one recording at a time. It lives with the app, so the sound goes on when the screen changes. */
class Player(
    private val scope: CoroutineScope,
    private val library: Library,
    private val newOutput: () -> PcmOutput,
    private val onError: (String) -> Unit,
) {
    private val _current = MutableStateFlow<String?>(null)
    private val _playing = MutableStateFlow(false)
    private val _positionMs = MutableStateFlow(0L)
    private val jump = MutableStateFlow<Long?>(null)
    private var silences: List<LongRange> = emptyList()
    private var durationMs = 0L
    private var stopAtMs = Long.MAX_VALUE
    private var job: Job? = null

    val current: StateFlow<String?> = _current
    val playing: StateFlow<Boolean> = _playing
    val positionMs: StateFlow<Long> = _positionMs
    val speed = MutableStateFlow(1f)
    val skipSilence = MutableStateFlow(false)

    /** Gets [id] ready at its start. Does nothing when it is already there. */
    fun open(id: String) {
        if (_current.value == id) return
        close()
        val r = library.get(id) ?: return
        durationMs = r.durationMs
        silences = emptyList()
        _positionMs.value = 0
        _current.value = id
    }

    fun toggle() = if (_playing.value) pause() else play()

    /** Plays from the current place, or only [range]. */
    fun play(range: LongRange? = null) {
        val id = _current.value ?: return
        if (range != null) seek(range.first) else if (_positionMs.value >= durationMs - 50) seek(0)
        stopAtMs = range?.last ?: Long.MAX_VALUE
        if (_playing.value) return
        _playing.value = true
        val before = job
        job = scope.launch(IoDispatcher) {
            before?.join()
            try {
                run(id)
            } catch (_: Throwable) {
                onError("recorder_err_play")
            }
            _playing.value = false
        }
    }

    fun pause() {
        _playing.value = false
    }

    fun seek(ms: Long) {
        val at = ms.coerceIn(0, durationMs)
        stopAtMs = Long.MAX_VALUE
        jump.value = at
        _positionMs.value = at
    }

    fun skip(ms: Long) = seek(_positionMs.value + ms)

    fun close() {
        pause()
        _current.value = null
    }

    /** Stops and waits until the file is free, before it is changed. */
    suspend fun release() {
        close()
        job?.join()
    }

    private suspend fun run(id: String) {
        val reader = WavReader(deviceFiles, library.wav(id))
        val format = reader.format
        var output: PcmOutput? = null
        try {
            val out = newOutput().also { it.open(format, ::pause); output = it }
            val stretch = Stretcher(format) { frame, into, n -> reader.read(frame, into, n) }
            if (silences.isEmpty()) silences = library.levels(id).silences()
            jump.value = null
            var place = format.framesOf(_positionMs.value).toDouble()
            while (_playing.value) {
                jump.value?.let {
                    if (!jump.compareAndSet(it, null)) return@let
                    out.flush()
                    stretch.reset()
                    place = format.framesOf(it).toDouble()
                }
                val ms = format.msOf(place.toLong())
                if (place >= reader.frames || ms >= stopAtMs) {
                    // The last words are still on their way to the speakers
                    var left = out.pendingFrames()
                    while (_playing.value && jump.value == null && left > 0) {
                        delay(20)
                        val now = out.pendingFrames()
                        if (now == left) break
                        left = now
                    }
                    if (jump.value != null) continue
                    if (_playing.value) _positionMs.value = minOf(ms, durationMs)
                    break
                }
                if (skipSilence.value) silences.firstOrNull { ms in it && it.last - ms > 40 }?.let { place = format.framesOf(it.last).toDouble() }
                val rate = speed.value
                out.write(stretch.next(place.toLong(), rate))
                place += stretch.hop * rate
                val heard = format.msOf((place - out.pendingFrames() * rate).toLong()).coerceIn(0, durationMs)
                if (jump.value == null && heard > _positionMs.value) _positionMs.value = heard
            }
            if (!_playing.value) out.flush()
        } finally {
            output?.close()
            reader.close()
        }
    }
}
