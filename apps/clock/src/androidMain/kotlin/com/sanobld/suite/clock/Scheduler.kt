package com.sanobld.suite.clock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import com.sanobld.suite.clock.model.ClockData
import com.sanobld.suite.clock.model.EventKind
import com.sanobld.suite.clock.model.events

/** Tells Android when to wake the app. */
internal object Scheduler {
    private fun memory() = context.getSharedPreferences("clock_android", Context.MODE_PRIVATE)

    private fun wake(key: String): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ClockReceiver::class.java).setAction(ClockReceiver.WAKE).setData(Uri.parse("clock://event/$key")),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun plan(data: ClockData) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()
        val keys = mutableSetOf<String>()
        for (e in data.events()) {
            val key = "${e.kind.name}/${e.id}"
            keys += key
            val intent = wake(key)
            when {
                !exact -> manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, e.at, intent)
                // Shown by the system as an alarm clock, and never delayed by the battery saver
                e.kind == EventKind.Alarm -> manager.setAlarmClock(AlarmManager.AlarmClockInfo(e.at, OpenActivity.pending("alarms")), intent)
                else -> manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, e.at, intent)
            }
        }
        val old = memory().getStringSet("keys", emptySet()).orEmpty()
        for (key in old - keys) manager.cancel(wake(key))
        memory().edit().putStringSet("keys", keys).putLong("offset", offset()).apply()
    }

    private fun offset() = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    /** How far the person moved the clock of the phone since the last plan. */
    fun clockJump(): Long {
        val saved = memory().getLong("offset", 0)
        return if (saved == 0L) 0 else offset() - saved
    }
}
