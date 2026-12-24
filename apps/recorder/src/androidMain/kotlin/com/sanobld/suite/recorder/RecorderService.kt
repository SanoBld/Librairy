package com.sanobld.suite.recorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.SuiteActivity
import com.sanobld.suite.apps.recorder.R
import com.sanobld.suite.core.tx
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val CHANNEL = "recorder"
private const val NOTIFICATION = 1
private const val ACTION_TOGGLE = "toggle"
private const val ACTION_STOP = "stop"

actual fun onSoundUse(use: SoundUse) {
    RecorderService.use = use
    val running = RecorderService.running
    if (running != null) running.show()
    else if (use != SoundUse.None) runCatching {
        ContextCompat.startForegroundService(AndroidPlatform.app, Intent(AndroidPlatform.app, RecorderService::class.java))
    }
}

/** Keeps the app alive while it records or plays with the screen off, and shows it in a notification. */
class RecorderService : Service() {
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = this
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, tx("recorder_app"), NotificationManager.IMPORTANCE_LOW))
        lock = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "librairy:recorder")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val services = RecorderServices.instance
        when (intent?.action) {
            ACTION_TOGGLE -> when (use) {
                SoundUse.Recording -> services.engine.pause()
                SoundUse.RecordingPaused -> services.engine.resume()
                else -> services.player.pause()
            }
            ACTION_STOP -> CoroutineScope(Dispatchers.Default).launch { services.engine.stop() }
        }
        show()
        return START_NOT_STICKY
    }

    @Suppress("WakelockTimeout")
    fun show() {
        val now = use
        // Even when there is nothing left to do: the system wants a notification from every service it started
        runCatching {
            val type = when {
                Build.VERSION.SDK_INT < 30 -> 0
                now == SoundUse.Playing || now == SoundUse.None -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            ServiceCompat.startForeground(this, NOTIFICATION, notification(now), type)
        }
        val awake = now == SoundUse.Recording || now == SoundUse.Playing
        lock?.let { if (awake && !it.isHeld) it.acquire() else if (!awake && it.isHeld) it.release() }
        if (now == SoundUse.None) {
            running = null
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        lock?.let { if (it.isHeld) it.release() }
        if (running === this) running = null
        super.onDestroy()
    }

    private fun notification(use: SoundUse): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, SuiteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val recording = use == SoundUse.Recording || use == SoundUse.RecordingPaused
        val title = when (use) {
            SoundUse.Recording -> tx("recorder_recording")
            SoundUse.RecordingPaused -> tx("recorder_paused")
            else -> tx("recorder_playing")
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_recorder_notification)
            .setContentTitle(title)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, if (use == SoundUse.RecordingPaused) tx("recorder_resume") else tx("recorder_pause"), action(ACTION_TOGGLE))
            .apply {
                if (recording) addAction(0, tx("recorder_stop"), action(ACTION_STOP))
                if (use == SoundUse.Recording) {
                    setUsesChronometer(true)
                    setWhen(System.currentTimeMillis() - RecorderServices.instance.engine.elapsedMs.value)
                } else setShowWhen(false)
            }
            .build()
    }

    private fun action(name: String): PendingIntent =
        PendingIntent.getService(this, name.hashCode(), Intent(this, RecorderService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)

    companion object {
        @Volatile
        internal var use = SoundUse.None

        @Volatile
        internal var running: RecorderService? = null
    }
}
