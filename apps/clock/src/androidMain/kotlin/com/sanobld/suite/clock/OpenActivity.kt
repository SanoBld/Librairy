package com.sanobld.suite.clock

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.model.Alarm
import java.util.Calendar
import kotlin.random.Random

/**
 * No screen of its own: opens the app on a tab, for notifications and widgets, and answers the requests other
 * apps and assistants send ("set an alarm at 7", "start a 5 minute timer").
 */
class OpenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val silent = intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)
        val label = intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().take(60)
        var tab = intent.data?.lastPathSegment ?: "alarms"
        var show = true
        when (intent.action) {
            AlarmClock.ACTION_SET_ALARM -> if (intent.hasExtra(AlarmClock.EXTRA_HOUR)) {
                val hour = intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1)
                val minute = intent.getIntExtra(AlarmClock.EXTRA_MINUTES, 0)
                if (hour in 0..23 && minute in 0..59) {
                    // Calendar counts from Sunday = 1, the alarm from Monday = bit 0
                    val days = intent.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS).orEmpty()
                        .filter { it in Calendar.SUNDAY..Calendar.SATURDAY }.fold(0) { bits, d -> bits or (1 shl (d + 5) % 7) }
                    ClockEngine.saveAlarm(Alarm("s" + Random.nextLong().toULong().toString(36), hour, minute, label, days))
                    show = !silent
                }
            }
            AlarmClock.ACTION_SET_TIMER -> {
                tab = "timers"
                val seconds = intent.getIntExtra(AlarmClock.EXTRA_LENGTH, 0)
                if (seconds in 1..86_400) {
                    ClockEngine.addTimer(seconds * 1000L, label)
                    show = !silent
                }
            }
            "android.intent.action.SHOW_TIMERS" -> tab = "timers"
        }
        if (show) {
            ClockEngine.tabRequest.value = tab
            packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
        }
        SuiteContainer.instance.settings.let { settings -> kotlinx.coroutines.runBlocking { settings.flush() } }
        finish()
    }

    internal companion object {
        fun pending(tab: String): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, OpenActivity::class.java).setData(Uri.parse("clock://tab/$tab")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
