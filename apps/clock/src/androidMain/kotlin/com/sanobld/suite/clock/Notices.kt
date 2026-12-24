package com.sanobld.suite.clock

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sanobld.suite.apps.clock.R
import com.sanobld.suite.clock.model.ClockData
import com.sanobld.suite.clock.model.Ringing
import com.sanobld.suite.clock.model.EventKind
import com.sanobld.suite.clock.ui.countdownText
import com.sanobld.suite.clock.ui.durationText
import com.sanobld.suite.clock.ui.stopwatchText
import com.sanobld.suite.clock.ui.timeText
import com.sanobld.suite.core.tx

/** The notifications of the clock. */
internal object Notices {
    private const val RING = "ring"
    private const val RUNNING = "running"
    private const val MESSAGES = "messages"
    const val SERVICE_ID = 1
    private const val STOPWATCH_ID = 2

    private fun channel(id: String, name: String, importance: Int): String {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(id, name, importance).apply {
                // The app plays the sounds itself
                setSound(null, null)
                enableVibration(false)
            },
        )
        return id
    }

    private fun allowed() = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun builder(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_clock)
        .setOnlyAlertOnce(true)

    private fun action(action: String, id: String = ""): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ClockReceiver::class.java).setAction(action).setData(Uri.parse("clock://do/$id")),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun ringing(r: Ringing): Notification {
        val timer = r.kind == EventKind.Timer
        val title = r.label.ifEmpty { tx(if (timer) "clock_timer_over" else "clock_alarm") }
        val screen = PendingIntent.getActivity(
            context, 0, Intent(context, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return builder(channel(RING, tx("clock_set_ring"), NotificationManager.IMPORTANCE_HIGH))
            .setContentTitle(title)
            .setContentText(timeText(r.at))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .addAction(0, if (timer) tx("clock_add_minute") else tx("clock_snooze"), action(ClockReceiver.SNOOZE, r.id))
            .addAction(0, tx("clock_stop"), action(ClockReceiver.STOP, r.id))
            .build()
    }

    fun sleeping(left: Long): Notification = builder(channel(RUNNING, tx("clock_tab_timers"), NotificationManager.IMPORTANCE_LOW))
        .setContentTitle(tx("clock_sleep_sounds"))
        .setContentText(tx("clock_sleep_left", mapOf("time" to durationText(left))))
        .setContentIntent(OpenActivity.pending("bedtime"))
        .setOngoing(true)
        .addAction(0, tx("clock_stop"), action(ClockReceiver.SLEEP_STOP))
        .build()

    fun message(id: String, title: String, text: String): Boolean {
        if (!allowed()) return false
        val note = builder(channel(MESSAGES, tx("clock_app"), NotificationManager.IMPORTANCE_DEFAULT))
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(OpenActivity.pending(if (id == "bedtime") "bedtime" else "alarms"))
            .build()
        return post(id.hashCode(), note)
    }

    @Suppress("MissingPermission")
    private fun post(id: Int, note: Notification): Boolean = allowed() && runCatching { NotificationManagerCompat.from(context).notify(id, note) }.isSuccess

    /** One notification per timer under way, and one for the stopwatch. */
    fun running(data: ClockData) {
        val memory = context.getSharedPreferences("clock_android", Context.MODE_PRIVATE)
        val manager = NotificationManagerCompat.from(context)
        val now = ClockTime.now()
        val shown = mutableSetOf<String>()
        for (t in data.timers) {
            if (t.done || (!t.running && t.remaining == t.initial)) continue
            val note = builder(channel(RUNNING, tx("clock_tab_timers"), NotificationManager.IMPORTANCE_LOW))
                .setContentTitle(t.label.ifEmpty { tx("clock_tab_timers_short") })
                .setContentIntent(OpenActivity.pending("timers"))
                .setOngoing(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            val end = t.endAt
            if (end != null) note.setUsesChronometer(true).setChronometerCountDown(true).setWhen(end)
            else note.setShowWhen(false).setContentText(countdownText(t.remaining))
            note.addAction(0, tx(if (t.running) "clock_pause_it" else "clock_start"), action(ClockReceiver.TIMER_TOGGLE, t.id))
                .addAction(0, "+1:00", action(ClockReceiver.TIMER_ADD, t.id))
                .addAction(0, tx("clock_reset"), action(ClockReceiver.TIMER_RESET, t.id))
            post(t.id.hashCode(), note.build())
            shown += t.id.hashCode().toString()
        }
        val w = data.stopwatch
        if (w.running || w.before > 0) {
            val note = builder(channel(RUNNING, tx("clock_tab_timers"), NotificationManager.IMPORTANCE_LOW))
                .setContentTitle(tx("clock_tab_stopwatch"))
                .setContentIntent(OpenActivity.pending("stopwatch"))
                .setOngoing(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            if (w.running) {
                note.setUsesChronometer(true).setWhen(System.currentTimeMillis() - w.elapsed(now))
                    .addAction(0, tx("clock_pause_it"), action(ClockReceiver.WATCH_TOGGLE))
                    .addAction(0, tx("clock_lap"), action(ClockReceiver.WATCH_LAP))
            } else {
                note.setShowWhen(false).setContentText(stopwatchText(w.before).first)
                    .addAction(0, tx("clock_start"), action(ClockReceiver.WATCH_TOGGLE))
                    .addAction(0, tx("clock_reset"), action(ClockReceiver.WATCH_RESET))
            }
            post(STOPWATCH_ID, note.build())
            shown += STOPWATCH_ID.toString()
        }
        for (id in memory.getStringSet("shown", emptySet()).orEmpty() - shown) manager.cancel(id.toInt())
        memory.edit().putStringSet("shown", shown).apply()
    }
}
