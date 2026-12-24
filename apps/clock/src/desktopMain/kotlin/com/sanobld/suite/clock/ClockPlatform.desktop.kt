package com.sanobld.suite.clock

import androidx.compose.runtime.Composable
import com.sanobld.suite.clock.model.ClockData
import com.sanobld.suite.clock.model.Ringing
import com.sanobld.suite.clock.sound.SoundChoice
import com.sanobld.suite.clock.sound.SoundSource
import com.sanobld.suite.desktop.DesktopPresence
import com.sanobld.suite.ui.components.M3Overlay
import java.io.ByteArrayInputStream
import java.io.File
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.TimeZone
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.FloatControl
import kotlin.math.log10

actual fun createClockPlatform(): ClockPlatform = DesktopClock

/** Windows, Linux, macOS: the app waits by itself, with or without its window. */
private object DesktopClock : ClockPlatform {
    override val needsRunningApp = true
    override val waitsItself = true
    override fun plan(data: ClockData) {}
    override fun ringing(list: List<Ringing>) {
        if (list.isNotEmpty()) DesktopPresence.show()
    }
    override fun vibrate(on: Boolean) {}
    override fun notify(id: String, title: String, text: String): Boolean {
        if (!DesktopPresence.notify(title, text)) M3Overlay.toast("$title · $text")
        return true
    }
    override fun sleeping(on: Boolean) {}
    override fun systemSounds(): List<SoundChoice> = emptyList()
    override fun uses24Hours(): Boolean {
        val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(null, FormatStyle.SHORT, IsoChronology.INSTANCE, Locale.getDefault(Locale.Category.FORMAT))
        return pattern.none { it == 'a' || it == 'h' || it == 'B' }
    }
    override fun firstDayOfWeek(): Int = WeekFields.of(Locale.getDefault(Locale.Category.FORMAT)).firstDayOfWeek.value
    // Java reads the zone of the system once: null makes it read it again
    override fun refreshZone() = TimeZone.setDefault(null)
    override val autostart: Autostart? = DesktopAutostart.create()
}

actual class LoopPlayer {
    private var clip: Clip? = null

    actual fun start(source: SoundSource, volume: Float, alarm: Boolean): Boolean {
        stop()
        return try {
            val stream = when (source) {
                is SoundSource.Wav -> AudioSystem.getAudioInputStream(ByteArrayInputStream(source.bytes()))
                is SoundSource.File -> AudioSystem.getAudioInputStream(File(source.path))
                is SoundSource.System -> return false
            }
            val c = AudioSystem.getClip()
            stream.use { c.open(it.playable()) }
            clip = c
            volume(volume)
            c.loop(Clip.LOOP_CONTINUOUSLY)
            true
        } catch (_: Exception) {
            stop()
            false
        }
    }

    /** 24 bit and compressed WAV files become the 16 bit sound every card takes. */
    private fun AudioInputStream.playable(): AudioInputStream {
        val f = format
        if (f.encoding == AudioFormat.Encoding.PCM_SIGNED && f.sampleSizeInBits == 16) return this
        return AudioSystem.getAudioInputStream(AudioFormat(f.sampleRate, 16, f.channels, true, false), this)
    }

    actual fun volume(value: Float) {
        val c = clip ?: return
        if (!c.isControlSupported(FloatControl.Type.MASTER_GAIN)) return
        val gain = c.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
        gain.value = (20 * log10(value.coerceAtLeast(0.0001f))).coerceIn(gain.minimum, gain.maximum)
    }

    actual fun stop() {
        clip?.let { runCatching { it.stop(); it.close() } }
        clip = null
    }
}

@Composable
actual fun rememberAlarmAccess(): AlarmAccess = AlarmAccess(null)

@Composable
actual fun FullScreenEffect() {
}

actual val importedSoundTypes: String = "WAV, AIFF, AU"
