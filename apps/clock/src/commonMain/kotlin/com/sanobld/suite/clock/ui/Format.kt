package com.sanobld.suite.clock.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockPrefs
import com.sanobld.suite.clock.ClockTime
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.time.Instant

private fun resolve(mode: String) = when (mode) {
    "24" -> true
    "12" -> false
    else -> ClockEngine.platform.uses24Hours()
}

/** 24 hour clock? Follows the setting, else the device. */
fun is24(): Boolean = resolve(SuiteContainer.instance.settings.get(Prefs.hourFormat))

@Composable
fun use24(): Boolean {
    val mode by SuiteContainer.instance.settings.collectAsState(Prefs.hourFormat)
    return resolve(mode)
}

private fun two(n: Long) = n.toString().padStart(2, '0')

/** "07:05", or "7:05" on a 12 hour clock ([halfDay] gives the rest). */
fun digits(hour: Int, minute: Int, h24: Boolean): String =
    (if (h24) two(hour.toLong()) else (if (hour % 12 == 0) 12 else hour % 12).toString()) + ":" + two(minute.toLong())

fun halfDay(hour: Int): String = tx(if (hour < 12) "clock_am" else "clock_pm")

fun timeText(hour: Int, minute: Int, h24: Boolean = is24()): String =
    digits(hour, minute, h24) + if (h24) "" else " " + halfDay(hour)

fun timeText(at: Long, zone: TimeZone = ClockTime.zone()): String {
    val t = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone)
    return timeText(t.hour, t.minute)
}

/** "mercredi 23 décembre", in the order of the language. */
fun dateText(date: LocalDate, short: Boolean = false): String {
    val days = StringTable.array(if (short) "clock_days_short" else "clock_days_long")
    val months = StringTable.array(if (short) "clock_months_short" else "clock_months_long")
    return tx(
        "clock_date",
        mapOf(
            "weekday" to (days.getOrNull(date.dayOfWeek.ordinal) ?: ""),
            "month" to (months.getOrNull(date.month.ordinal) ?: ""),
            "day" to date.day.toString(),
        ),
    )
}

/** "7 h 32 min", "2 j 4 h", "moins d'une minute". Rounded up: an alarm in 9 min 30 s is "in 10 min". */
fun durationText(ms: Long): String {
    val minutes = (ms + 59_999) / 60_000
    val d = minutes / 1440
    val h = minutes / 60 % 24
    val m = minutes % 60
    fun part(key: String, n: Long) = if (n > 0) tx(key, mapOf("n" to n.toString())) else null
    val parts = if (d > 0) listOfNotNull(part("clock_unit_d", d), part("clock_unit_h", h)) else listOfNotNull(part("clock_unit_h", h), part("clock_unit_min", m))
    return parts.joinToString(" ").ifEmpty { tx("clock_unit_min", mapOf("n" to "0")) }
}

/** "5:00", "1:05:00", "-0:12" for a timer. A second that has begun counts, so 5:00 shows at once and 0:00 only at the end. */
fun countdownText(ms: Long): String {
    val s = if (ms >= 0) (ms + 999) / 1000 else abs(ms) / 1000
    val sign = if (ms < 0 && s > 0) "-" else ""
    val h = s / 3600
    val m = s / 60 % 60
    return sign + if (h > 0) "$h:${two(m)}:${two(s % 60)}" else "$m:${two(s % 60)}"
}

/** "02:07" or "1:02:07", then the hundredths apart. */
fun stopwatchText(ms: Long): Pair<String, String> {
    val s = ms / 1000
    val h = s / 3600
    val main = (if (h > 0) "$h:" else "") + two(s / 60 % 60) + ":" + two(s % 60)
    return main to two(ms / 10 % 100)
}

fun offsetMinutes(at: Long, zone: TimeZone): Int = zone.offsetAt(Instant.fromEpochMilliseconds(at)).totalSeconds / 60

/** "+5 h 30 min", "-3 h", or "même heure". */
fun differenceText(minutes: Int): String {
    if (minutes == 0) return tx("clock_same_time")
    return (if (minutes > 0) "+" else "\u2212") + durationText(abs(minutes) * 60_000L)
}

/** Days in the order of the week the person uses, Monday = 0. */
fun weekOrder(first: Int): List<Int> = (0..6).map { (first - 1 + it) % 7 }

@Composable
fun useWeekOrder(): List<Int> {
    val first by SuiteContainer.instance.settings.collectAsState(ClockPrefs.weekStart)
    return weekOrder(if (first in 1..7) first else ClockEngine.platform.firstDayOfWeek())
}

/** "Tous les jours", "Lun, Mar", in the order of the week. */
fun daysText(days: Int, order: List<Int>): String = when (days) {
    0b1111111 -> tx("clock_every_day")
    0b0011111 -> tx("clock_weekdays")
    0b1100000 -> tx("clock_weekend")
    else -> {
        val names = StringTable.array("clock_days_short")
        order.filter { days shr it and 1 == 1 }.joinToString(", ") { names.getOrElse(it) { "" } }
    }
}
