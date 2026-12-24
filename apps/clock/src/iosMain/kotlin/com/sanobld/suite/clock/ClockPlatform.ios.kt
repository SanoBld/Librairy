@file:OptIn(ExperimentalForeignApi::class)

package com.sanobld.suite.clock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.model.ClockData
import com.sanobld.suite.clock.model.ClockEvent
import com.sanobld.suite.clock.model.EventKind
import com.sanobld.suite.clock.model.Ringing
import com.sanobld.suite.clock.model.upcoming
import com.sanobld.suite.clock.sound.SoundChoice
import com.sanobld.suite.clock.sound.SoundSource
import com.sanobld.suite.clock.sound.Sounds
import com.sanobld.suite.clock.sound.Tone
import com.sanobld.suite.clock.sound.deviceFiles
import com.sanobld.suite.clock.sound.wav
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.core.tx
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.AudioToolbox.kSystemSoundID_Vibrate
import platform.Foundation.NSCalendar
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLibraryDirectory
import platform.Foundation.NSLocale
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSTimeZone
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.currentLocale
import platform.Foundation.resetSystemTimeZone
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual fun createClockPlatform(): ClockPlatform = IosClock

/** iOS keeps at most 64 pending notifications. */
private const val PENDING = 60
/** Times an alarm is announced, one minute apart, when the app is closed. */
private const val REPEATS = 4

private fun center() = UNUserNotificationCenter.currentNotificationCenter()

/**
 * iOS does not let an app ring by itself once closed: notifications are planned in advance, each with a sound
 * of 30 seconds at most. While the app is open it rings like everywhere else.
 */
private object IosClock : ClockPlatform {
    override val needsRunningApp = false
    override val waitsItself = true

    private val scope = MainScope()
    private var buzzing: Job? = null

    override fun plan(data: ClockData) {
        val now = ClockTime.now()
        val events = data.upcoming(now, ClockTime.zone(), 14, PENDING)
        center().removeAllPendingNotificationRequests()
        val settings = SuiteContainer.instance.settings
        val planned = events.flatMap { e ->
            val repeats = if (e.kind == EventKind.Bedtime) 1 else REPEATS
            (0 until repeats).map { i -> Triple(e, i, e.at + i * 60_000L) }
        }.sortedBy { it.third }.take(PENDING)
        for ((event, i, at) in planned) {
            val content = UNMutableNotificationContent()
            content.setTitle(title(event))
            content.setBody(event.label)
            val wanted = when (event.kind) {
                EventKind.Timer -> settings.get(ClockPrefs.timerSound)
                EventKind.Alarm -> data.alarms.firstOrNull { it.id == event.id }?.sound?.ifEmpty { null } ?: settings.get(ClockPrefs.alarmSound)
                EventKind.Bedtime -> Sounds.SILENT
            }
            val file = notificationSound(wanted)
            if (file != null) content.setSound(UNNotificationSound.soundNamed(file))
            else if (event.kind == EventKind.Bedtime) content.setSound(UNNotificationSound.defaultSound())
            val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(((at - now) / 1000.0).coerceAtLeast(1.0), false)
            val request = UNNotificationRequest.requestWithIdentifier("${event.kind.name}-${event.id}-${event.at}-$i", content, trigger)
            center().addNotificationRequest(request, null)
        }
    }

    private fun title(e: ClockEvent) = tx(
        when (e.kind) {
            EventKind.Alarm -> "clock_alarm"
            EventKind.Timer -> "clock_timer_over"
            EventKind.Bedtime -> "clock_bed_notify_title"
        },
    )

    /** The name of a file in Library/Sounds, the only place iOS reads the sound of a notification from. */
    private fun notificationSound(id: String): String? {
        if (id == Sounds.SILENT) return null
        val library = NSSearchPathForDirectoriesInDomains(NSLibraryDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: return null
        val folder = library.toPath() / "Sounds"
        val tone = Tone.entries.firstOrNull { "tone:${it.id}" == id } ?: Tone.Dawn
        val imported = (Sounds.source(id) as? SoundSource.File)?.path?.takeIf { it.endsWith(".wav") || it.endsWith(".aiff") || it.endsWith(".caf") }
        val name = if (imported != null) imported.substringAfterLast('/') else "clock-${tone.id}.wav"
        return runCatching {
            val target = folder / name
            if (!deviceFiles().exists(target)) {
                deviceFiles().createDirectories(folder)
                if (imported != null) deviceFiles().copy(imported.toPath(), target)
                else {
                    val samples = tone.samples()
                    // Just under the 30 seconds iOS accepts
                    val turns = (29 * com.sanobld.suite.clock.sound.RATE / samples.size).coerceAtLeast(1)
                    deviceFiles().write(target) { write(wav(samples, turns)) }
                }
            }
            name
        }.getOrNull()
    }

    override fun ringing(list: List<Ringing>) {}

    override fun vibrate(on: Boolean) {
        buzzing?.cancel()
        if (on) buzzing = scope.launch {
            while (true) {
                AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
                delay(1200)
            }
        }
    }

    override fun notify(id: String, title: String, text: String): Boolean {
        val content = UNMutableNotificationContent()
        content.setTitle(title)
        content.setBody(text)
        content.setSound(UNNotificationSound.defaultSound())
        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(1.0, false)
        center().addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, trigger), null)
        return true
    }

    override fun sleeping(on: Boolean) {}

    override fun systemSounds(): List<SoundChoice> = emptyList()

    override fun uses24Hours(): Boolean =
        NSDateFormatter.dateFormatFromTemplate("j", 0u, NSLocale.currentLocale)?.contains("a") != true

    // Sunday = 1 in NSCalendar
    override fun firstDayOfWeek(): Int = ((NSCalendar.currentCalendar.firstWeekday.toInt() + 5) % 7) + 1

    override fun refreshZone() = NSTimeZone.resetSystemTimeZone()
}

actual class LoopPlayer {
    private var player: AVAudioPlayer? = null

    actual fun start(source: SoundSource, volume: Float, alarm: Boolean): Boolean {
        stop()
        return runCatching {
            val path = when (source) {
                is SoundSource.File -> source.path
                is SoundSource.Wav -> (NSTemporaryDirectory().toPath() / "sound-${source.name}.wav").also { file ->
                    if (!deviceFiles().exists(file)) deviceFiles().write(file) { write(source.bytes()) }
                }.toString()
                is SoundSource.System -> return false
            }
            // Heard even when the silent switch is on
            AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, null)
            AVAudioSession.sharedInstance().setActive(true, null)
            val p = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(path), error = null)
            p.numberOfLoops = -1
            p.volume = volume
            player = p
            p.play()
        }.getOrDefault(false)
    }

    actual fun volume(value: Float) {
        player?.volume = value
    }

    actual fun stop() {
        player?.stop()
        player = null
    }
}

@Composable
actual fun rememberAlarmAccess(): AlarmAccess {
    var status by remember { mutableStateOf<Long?>(null) }
    var asked by remember { mutableIntStateOf(0) }
    val visible by AppVisibility.visible.collectAsState()
    LaunchedEffect(asked, visible) {
        center().getNotificationSettingsWithCompletionHandler { settings ->
            val value = settings?.authorizationStatus
            dispatch_async(dispatch_get_main_queue()) { status = value }
        }
    }
    val ask: (() -> Unit)? = when (status) {
        null, UNAuthorizationStatusAuthorized -> null
        UNAuthorizationStatusDenied -> ({
            NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
        })
        else -> ({
            center().requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ ->
                dispatch_async(dispatch_get_main_queue()) {
                    asked++
                    ClockEngine.platform.plan(ClockEngine.data.value)
                }
            }
        })
    }
    return AlarmAccess(ask)
}

@Composable
actual fun FullScreenEffect() {
    DisposableEffect(Unit) {
        UIApplication.sharedApplication.idleTimerDisabled = true
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}

actual val importedSoundTypes: String = "WAV, AIFF, CAF, MP3, M4A"
