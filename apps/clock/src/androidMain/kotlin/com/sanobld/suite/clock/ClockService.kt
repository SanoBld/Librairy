package com.sanobld.suite.clock

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Keeps the app alive while something rings or a sound to sleep plays. It stops by itself. */
class ClockService : Service() {
    private val scope: CoroutineScope = MainScope()
    private var watch: Job? = null
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android wants the notification at once, whatever happens next
        show()
        if (lock == null) {
            lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "clock:ring")
                // The longest sleep sound lasts 8 hours
                .apply { acquire(9 * 3_600_000L) }
        }
        if (watch == null) {
            watch = scope.launch(Dispatchers.Main) {
                combine(ClockEngine.ringing, ClockEngine.sleeping) { r, s -> r to s }.collectLatest { (ringing, sleeping) ->
                    if (ringing.isEmpty() && sleeping == null) {
                        finish()
                    } else {
                        while (true) {
                            show()
                            delay(60_000)
                        }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun show() {
        val ringing = ClockEngine.ringing.value.firstOrNull()
        val note = if (ringing != null) Notices.ringing(ringing)
        else Notices.sleeping(((ClockEngine.sleeping.value?.until ?: 0) - ClockTime.now()).coerceAtLeast(0))
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, Notices.SERVICE_ID, note, type)
    }

    private fun finish() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        lock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    internal companion object {
        fun refresh(context: Context) {
            // Refused only if the person took the exact alarm right away: the notification then stands alone
            runCatching { ContextCompat.startForegroundService(context, Intent(context, ClockService::class.java)) }
                .onFailure { ClockEngine.ringing.value.firstOrNull()?.let { r -> runCatching { androidx.core.app.NotificationManagerCompat.from(context).notify(Notices.SERVICE_ID, Notices.ringing(r)) } } }
        }
    }
}
