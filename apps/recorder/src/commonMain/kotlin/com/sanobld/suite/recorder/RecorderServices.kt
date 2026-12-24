package com.sanobld.suite.recorder

import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.appDataDirectory
import com.sanobld.suite.core.tx
import com.sanobld.suite.recorder.audio.PcmInput
import com.sanobld.suite.recorder.audio.PcmOutput
import com.sanobld.suite.recorder.audio.Player
import com.sanobld.suite.recorder.audio.RecStatus
import com.sanobld.suite.recorder.audio.RecorderEngine
import com.sanobld.suite.recorder.audio.createPcmInput
import com.sanobld.suite.recorder.audio.createPcmOutput
import com.sanobld.suite.recorder.data.Library
import com.sanobld.suite.recorder.data.deviceFiles
import com.sanobld.suite.recorder.speech.SpeechEngine
import com.sanobld.suite.recorder.speech.Transcriber
import com.sanobld.suite.recorder.speech.createSpeechEngine
import com.sanobld.suite.ui.components.M3Overlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import okio.Path
import okio.Path.Companion.toPath

/** What the app does with the sound now. */
enum class SoundUse { None, Recording, RecordingPaused, Playing }

/** Tells the system about [use]: on Android a notification keeps the app alive with the screen off. */
expect fun onSoundUse(use: SoundUse)

/** The long-lived parts of the recorder, made once. */
class RecorderServices(
    scope: CoroutineScope,
    dir: Path,
    newInput: () -> PcmInput = ::createPcmInput,
    newOutput: () -> PcmOutput = ::createPcmOutput,
    newSpeech: () -> SpeechEngine? = ::createSpeechEngine,
) {
    private val toast: (String) -> Unit = { key -> M3Overlay.toast(tx(key)) }
    val library = Library(deviceFiles, dir / "recordings")
    val engine = RecorderEngine(scope, library, newInput, { library.nextTitle(tx("recorder_new_title")) }, toast)
    val player = Player(scope, library, newOutput, toast)
    val speech = Transcriber(scope, library, dir / "models", newSpeech, toast)

    init {
        scope.launch(IoDispatcher) {
            library.load { library.nextTitle(tx("recorder_recovered_title")) }
            speech.load()
        }
        scope.launch {
            combine(engine.status, player.playing) { status, playing ->
                when {
                    status == RecStatus.Recording -> SoundUse.Recording
                    status == RecStatus.Paused -> SoundUse.RecordingPaused
                    playing -> SoundUse.Playing
                    else -> SoundUse.None
                }
            }.distinctUntilChanged().collect(::onSoundUse)
        }
    }

    companion object {
        private var made: RecorderServices? = null

        val instance: RecorderServices
            get() = made ?: RecorderServices(SuiteContainer.instance.appScope, appDataDirectory().toPath()).also { made = it }

        /** For the tests: parts made by the caller. */
        internal fun use(services: RecorderServices?) {
            made = services
        }
    }
}
