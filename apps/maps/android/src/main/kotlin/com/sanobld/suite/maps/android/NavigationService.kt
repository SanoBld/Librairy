package com.sanobld.suite.maps.android

import android.os.Bundle
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.car.app.notification.CarAppExtender
import androidx.car.app.notification.CarNotificationManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.sanobld.suite.SuiteActivity
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.arrivalText
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.durationText
import com.sanobld.suite.maps.nav.Trip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val CHANNEL = "guidance"
private const val ID = 1
private const val STOP = "stop"

/** Holds the guidance while it runs: the position keeps coming and the next turn stays in the notification. */
class NavigationService : Service() {
    private var scope: CoroutineScope? = null
    private var shownStep = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) Maps.navigator.stop()
        val trip = Maps.navigator.trip.value as? Trip.Driving
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, tx("maps_guidance"), NotificationManager.IMPORTANCE_LOW),
        )
        // A started service must show its notification, even to stop just after
        val started = runCatching {
            ServiceCompat.startForeground(this, ID, notification(trip), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        }.isSuccess
        if (!started || trip == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (scope == null) {
            val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            scope = s
            s.launch {
                Maps.navigator.trip.collect { t ->
                    if (t is Trip.Driving) {
                        CarNotificationManager.from(this@NavigationService).notify(ID, builder(t))
                    } else {
                        ServiceCompat.stopForeground(this@NavigationService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(t: Trip.Driving?): Notification = builder(t).build()

    private fun builder(t: Trip.Driving?): NotificationCompat.Builder {
        val units = Maps.navigator.settings.get(MapsPrefs.units)
        val step = t?.progress?.next
        val title = when {
            t == null -> tx("maps_app")
            t.rerouting -> tx("maps_rerouting")
            step != null -> distanceText(t.progress.toNext, units) + " · " + step.text
            else -> t.to.name
        }
        val text = t?.let { tx("maps_arrival_at", mapOf("t" to arrivalText(it.progress.secondsLeft))) + " · " + durationText(it.progress.secondsLeft) }.orEmpty()
        val open = PendingIntent.getActivity(this, 0, Intent(this, SuiteActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, NavigationService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        // The car shows a banner at each new instruction only, not at each metre
        val fresh = step != null && step.at != shownStep
        if (step != null) shownStep = step.at
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_navigation)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply {
                if (t != null && t.route.length > 0) setProgress(1000, (t.progress.done / t.route.length * 1000).toInt().coerceIn(0, 1000), false)
            }
            // Android 16 and later: kept in sight on the lock screen and in the status bar
            .addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
            .addAction(R.drawable.ic_navigation, tx("maps_stop"), stop)
            .extend(
                CarAppExtender.Builder()
                    .setImportance(if (fresh) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_LOW)
                    .build(),
            )
    }

    override fun onDestroy() {
        scope?.cancel()
        super.onDestroy()
    }
}
