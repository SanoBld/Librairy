package com.sanobld.suite.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sanobld.suite.SuiteContainer
import kotlinx.coroutines.launch

/** Alarms that are due, buttons of the notifications, restarts and changes of the clock of the phone. */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // The application has started the engine before this line
        val id = intent.data?.lastPathSegment.orEmpty()
        val ringing = ClockEngine.ringing.value.firstOrNull { it.id == id }
        when (intent.action) {
            WAKE, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> {
                ClockEngine.check()
                Scheduler.plan(ClockEngine.data.value)
                Notices.running(ClockEngine.data.value)
            }
            Intent.ACTION_TIME_CHANGED -> Scheduler.clockJump().let { if (kotlin.math.abs(it) > 2_000) ClockEngine.clockMoved(it) else ClockEngine.check() }
            SNOOZE -> ringing?.let { ClockEngine.snooze(it) }
            STOP -> ringing?.let { ClockEngine.stop(it) }
            TIMER_TOGGLE -> ClockEngine.toggleTimer(id)
            TIMER_ADD -> ClockEngine.addMinute(id)
            TIMER_RESET -> ClockEngine.resetTimer(id)
            WATCH_TOGGLE -> ClockEngine.toggleStopwatch()
            WATCH_LAP -> ClockEngine.lap()
            WATCH_RESET -> ClockEngine.resetStopwatch()
            SLEEP_STOP -> ClockEngine.stopSleep()
        }
        // Android may stop the app right after: the change must be on the disk first
        val pending = goAsync()
        SuiteContainer.instance.appScope.launch {
            try {
                ClockEngine.flush()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val WAKE = "com.sanobld.suite.clock.WAKE"
        const val SNOOZE = "com.sanobld.suite.clock.SNOOZE"
        const val STOP = "com.sanobld.suite.clock.STOP"
        const val TIMER_TOGGLE = "com.sanobld.suite.clock.TIMER_TOGGLE"
        const val TIMER_ADD = "com.sanobld.suite.clock.TIMER_ADD"
        const val TIMER_RESET = "com.sanobld.suite.clock.TIMER_RESET"
        const val WATCH_TOGGLE = "com.sanobld.suite.clock.WATCH_TOGGLE"
        const val WATCH_LAP = "com.sanobld.suite.clock.WATCH_LAP"
        const val WATCH_RESET = "com.sanobld.suite.clock.WATCH_RESET"
        const val SLEEP_STOP = "com.sanobld.suite.clock.SLEEP_STOP"
    }
}
