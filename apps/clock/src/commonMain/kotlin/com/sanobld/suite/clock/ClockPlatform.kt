package com.sanobld.suite.clock

import androidx.compose.runtime.Composable
import com.sanobld.suite.clock.model.ClockData
import com.sanobld.suite.clock.model.Ringing
import com.sanobld.suite.clock.sound.SoundChoice
import com.sanobld.suite.clock.sound.SoundSource

/** What the clock asks of the system. One version per system, and a silent one in the tests. */
interface ClockPlatform {
    /** Alarms only ring while the app is open, even without its window (computers). */
    val needsRunningApp: Boolean

    /**
     * True when the app itself must wait for the next event. False when the system wakes it (Android):
     * it then calls ClockEngine.check().
     */
    val waitsItself: Boolean

    /** [data] changed: tells the system what comes next, and shows the timers and the stopwatch that run. */
    fun plan(data: ClockData)

    /** What rings changed. Called before the sound starts. Empty = nothing rings any more. */
    fun ringing(list: List<Ringing>)

    fun vibrate(on: Boolean)

    /** A message of the system. False when it could not be sent. */
    fun notify(id: String, title: String, text: String): Boolean

    /** A sound to sleep plays: the app must stay alive without its screen. */
    fun sleeping(on: Boolean)

    /** Alarm sounds of the device. Empty where the app cannot read them. */
    fun systemSounds(): List<SoundChoice>

    fun uses24Hours(): Boolean

    /** Monday 1 to Sunday 7. */
    fun firstDayOfWeek(): Int

    /** Forgets the time zone the process started with, so that a trip is seen. */
    fun refreshZone() {}

    /** Opens the app with the computer. Null where it makes no sense. */
    val autostart: Autostart? get() = null
}

interface Autostart {
    var enabled: Boolean
}

expect fun createClockPlatform(): ClockPlatform

/** Plays one sound again and again. */
expect class LoopPlayer() {
    /** False when the sound cannot be read. [alarm] = through the alarm volume of the phone, even on silent. */
    fun start(source: SoundSource, volume: Float, alarm: Boolean): Boolean
    fun volume(value: Float)
    fun stop()
}

/** What the person still has to allow for the alarms to ring. [ask] is null when all is well. */
class AlarmAccess(val ask: (() -> Unit)?)

@Composable
expect fun rememberAlarmAccess(): AlarmAccess

/** Keeps the screen on and hides the system bars while it is composed (night clock). */
@Composable
expect fun FullScreenEffect()

/** File types the device can play, for the note under the sound list. */
expect val importedSoundTypes: String
