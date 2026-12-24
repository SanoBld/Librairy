package com.sanobld.suite.clock

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.clock.model.ClockData
import com.sanobld.suite.clock.model.Ringing
import com.sanobld.suite.clock.sound.SoundChoice
import com.sanobld.suite.clock.sound.SoundSource
import com.sanobld.suite.core.AppVisibility
import java.io.File
import java.util.Calendar

internal val context: Context get() = AndroidPlatform.app

actual fun createClockPlatform(): ClockPlatform = AndroidClock

/** Android wakes the app at the right moment (AlarmManager), even when it is closed. */
private object AndroidClock : ClockPlatform {
    override val needsRunningApp = false
    override val waitsItself = false

    override fun plan(data: ClockData) {
        Scheduler.plan(data)
        Notices.running(data)
        ClockWidgets.update(context)
    }

    override fun ringing(list: List<Ringing>) {
        if (list.isNotEmpty()) ClockService.refresh(context)
    }

    override fun vibrate(on: Boolean) {
        @Suppress("DEPRECATION")
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        vibrator.cancel()
        if (!on) return
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 500, 500), 0)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    override fun notify(id: String, title: String, text: String): Boolean = Notices.message(id, title, text)

    override fun sleeping(on: Boolean) {
        if (on) ClockService.refresh(context)
    }

    override fun systemSounds(): List<SoundChoice> = runCatching {
        val manager = RingtoneManager(context).apply { setType(RingtoneManager.TYPE_ALARM) }
        val cursor = manager.cursor
        buildList {
            while (cursor.moveToNext()) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)
                add(SoundChoice("system:" + manager.getRingtoneUri(cursor.position), title))
            }
        }
    }.getOrDefault(emptyList())

    override fun uses24Hours() = DateFormat.is24HourFormat(context)

    // Calendar counts from Sunday = 1
    override fun firstDayOfWeek(): Int = (Calendar.getInstance().firstDayOfWeek + 5) % 7 + 1
}

actual class LoopPlayer {
    private var player: MediaPlayer? = null

    @Synchronized
    actual fun start(source: SoundSource, volume: Float, alarm: Boolean): Boolean {
        stop()
        val p = MediaPlayer()
        return try {
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            )
            when (source) {
                is SoundSource.Wav -> {
                    // The computed sounds are written once: the player needs a file
                    val file = File(context.cacheDir, "sound-${source.name}.wav")
                    if (!file.isFile) file.writeBytes(source.bytes())
                    p.setDataSource(file.path)
                }
                is SoundSource.File -> p.setDataSource(source.path)
                is SoundSource.System -> p.setDataSource(context, Uri.parse(source.address))
            }
            p.isLooping = true
            p.setVolume(volume, volume)
            p.prepare()
            p.start()
            player = p
            true
        } catch (_: Exception) {
            p.release()
            false
        }
    }

    @Synchronized
    actual fun volume(value: Float) {
        player?.setVolume(value, value)
    }

    @Synchronized
    actual fun stop() {
        player?.let { runCatching { it.release() } }
        player = null
    }
}

private fun settingsPage(action: String) =
    Intent(action, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

@Composable
actual fun rememberAlarmAccess(): AlarmAccess {
    var asked by remember { mutableIntStateOf(0) }
    val visible by AppVisibility.visible.collectAsState()
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        asked++
        // Refused twice: Android shows no dialog any more, only its settings can allow it
        if (!granted) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
    // Read again after each answer and each return from the settings
    @Suppress("UNUSED_EXPRESSION")
    run { asked; visible }
    val manager = context.getSystemService(NotificationManager::class.java)
    val alarms = context.getSystemService(AlarmManager::class.java)
    val ask: (() -> Unit)? = when {
        Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
            ({ notifications.launch(Manifest.permission.POST_NOTIFICATIONS) })
        !manager.areNotificationsEnabled() -> ({
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        })
        Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms() -> ({ context.startActivity(settingsPage(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) })
        Build.VERSION.SDK_INT >= 34 && !manager.canUseFullScreenIntent() -> ({ context.startActivity(settingsPage(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)) })
        else -> null
    }
    return AlarmAccess(ask)
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

@Composable
actual fun FullScreenEffect() {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(view) {
        val window = context.activity()?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        view.keepScreenOn = true
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = false
            bars?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

actual val importedSoundTypes: String = "MP3, OGG, WAV, FLAC, M4A"
