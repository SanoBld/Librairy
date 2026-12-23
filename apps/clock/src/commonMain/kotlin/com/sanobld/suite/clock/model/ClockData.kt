package com.sanobld.suite.clock.model

import kotlinx.serialization.Serializable

/** Id of the wake-up alarm that the Bedtime tab owns. */
const val WAKE_ALARM_ID = "bedtime"

/**
 * One alarm. Times are those of the wall clock where the person is; [nextAt] and [snoozedUntil] are real
 * moments (milliseconds since 1970, 0 = none), worked out by Schedule.kt.
 */
@Serializable
data class Alarm(
    val id: String,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    /** One bit per day, Monday first. 0 = rings once. */
    val days: Int = 0,
    /** Day of an alarm that rings once (days since 1970). Null = the next time the clock shows this hour. */
    val date: Long? = null,
    val enabled: Boolean = true,
    /** See SoundChoice. Empty = the default sound of the settings. */
    val sound: String = "",
    val vibrate: Boolean = true,
    /** First and last day without ringing (days since 1970), for an alarm that repeats. */
    val pauseFrom: Long? = null,
    val pauseTo: Long? = null,
    /** "Skip the next one": nothing rings up to this moment. */
    val skipUntil: Long = 0,
    val snoozedUntil: Long = 0,
    val nextAt: Long = 0,
) {
    /** When it rings next, snooze included. 0 = never. */
    val ringsAt: Long get() = if (snoozedUntil > 0) snoozedUntil else if (enabled) nextAt else 0
}

@Serializable
data class TimerItem(
    val id: String,
    /** Length in milliseconds, with the minutes added since. */
    val total: Long,
    val label: String = "",
    /** When it ends, while it runs. */
    val endAt: Long? = null,
    /** What is left while it is paused. */
    val remaining: Long = total,
    /** It has rung and waits for the person. */
    val done: Boolean = false,
    /** Length asked at first, for "reset". */
    val initial: Long = total,
) {
    val running: Boolean get() = endAt != null

    /** Below zero once it is over. */
    fun left(now: Long): Long = endAt?.let { it - now } ?: remaining
}

@Serializable
data class Stopwatch(
    val startedAt: Long? = null,
    val before: Long = 0,
    /** Total time at each lap, oldest first. */
    val laps: List<Long> = emptyList(),
) {
    val running: Boolean get() = startedAt != null
    fun elapsed(now: Long): Long = before + (startedAt?.let { (now - it).coerceAtLeast(0) } ?: 0)
}

@Serializable
data class Bedtime(
    val enabled: Boolean = false,
    val hour: Int = 23,
    val minute: Int = 0,
    /** Minutes before the time to sleep. Below 0: no reminder. */
    val remind: Int = 15,
    val nextReminderAt: Long = 0,
)

/** A place on the world clock: a line of cities.tsv. */
@Serializable
data class SavedCity(val id: String, val zone: String)

/** Everything the app remembers, apart from its settings. */
@Serializable
data class ClockData(
    val alarms: List<Alarm> = emptyList(),
    val timers: List<TimerItem> = emptyList(),
    val stopwatch: Stopwatch = Stopwatch(),
    val bedtime: Bedtime = Bedtime(),
    val cities: List<SavedCity> = emptyList(),
    /** Time zone the alarms were worked out for: when the device moves, they are worked out again. */
    val zone: String = "",
)
