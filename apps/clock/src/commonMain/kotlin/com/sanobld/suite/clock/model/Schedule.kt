package com.sanobld.suite.clock.model

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

// When things ring. Only pure functions here: the time and the zone are always given.

/** An alarm found this late (device off or asleep) is announced as missed instead of ringing. */
const val LATE_MS = 5 * 60_000L

enum class EventKind { Alarm, Timer, Bedtime }

/** Something that will happen at [at]. */
data class ClockEvent(val kind: EventKind, val id: String, val at: Long, val label: String = "")

/** Something that rings now. [at] is when it should have rung, [since] when it began. */
data class Ringing(val kind: EventKind, val id: String, val at: Long, val since: Long, val label: String = "")

fun localDate(at: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(at).toLocalDateTime(zone).date

/** A moment that the clocks skip (summer time) moves forward by the length of the jump. */
fun momentOf(date: LocalDate, hour: Int, minute: Int, zone: TimeZone): Long =
    LocalDateTime(date, LocalTime(hour, minute)).toInstant(zone).toEpochMilliseconds()

fun Int.hasDay(date: LocalDate): Boolean = this shr date.dayOfWeek.ordinal and 1 == 1

/** Next time the alarm rings after [now], or 0 when there is none left. */
fun Alarm.nextAfter(now: Long, zone: TimeZone): Long {
    val after = maxOf(now, skipUntil)
    if (days == 0 && date != null) return momentOf(LocalDate.fromEpochDays(date.toInt()), hour, minute, zone).takeIf { it > after } ?: 0
    var day = localDate(after, zone)
    // Two years: enough to go past any pause, and an end for a pause that never stops
    repeat(740) {
        val paused = days != 0 && pauseFrom != null && pauseTo != null && day.toEpochDays().toLong() in pauseFrom..pauseTo
        if (!paused && (days == 0 || days.hasDay(day))) {
            val at = momentOf(day, hour, minute, zone)
            if (at > after) return at
        }
        day = day.plus(DatePeriod(days = 1))
    }
    return 0
}

/** The alarm with its next ring worked out. One whose date has gone turns itself off. */
fun Alarm.planned(now: Long, zone: TimeZone): Alarm {
    if (!enabled) return copy(nextAt = 0, skipUntil = 0)
    val next = nextAfter(now, zone)
    return copy(enabled = next > 0, nextAt = next, skipUntil = if (skipUntil > now) skipUntil else 0)
}

/** Skips the next ring of an alarm that repeats. */
fun Alarm.skippingNext(now: Long, zone: TimeZone): Alarm = copy(skipUntil = nextAfter(now, zone)).planned(now, zone)

/** Next reminder to go to bed. The evening can be the day before the alarm (23:00 for 7:00). */
fun Bedtime.nextReminder(wake: Alarm, now: Long, zone: TimeZone): Long {
    if (!enabled || remind < 0) return 0
    val dayBefore = hour * 60 + minute >= wake.hour * 60 + wake.minute
    // From the wake-ups after yesterday: tonight's reminder can belong to tomorrow's alarm
    var wakeAt = wake.copy(enabled = true).nextAfter(now, zone)
    repeat(3) {
        if (wakeAt == 0L) return 0
        val morning = localDate(wakeAt, zone)
        val evening = if (dayBefore) morning.plus(DatePeriod(days = -1)) else morning
        val at = momentOf(evening, hour, minute, zone) - remind * 60_000L
        if (at > now) return at
        wakeAt = wake.copy(enabled = true).nextAfter(wakeAt, zone)
    }
    return 0
}

/** Everything worked out again: after a change, a restart, or a new time zone. Snoozes stay. */
fun ClockData.planned(now: Long, zone: TimeZone): ClockData {
    val alarms = alarms.map { it.planned(now, zone) }
    val wake = alarms.firstOrNull { it.id == WAKE_ALARM_ID }
    return copy(
        alarms = alarms,
        bedtime = bedtime.copy(nextReminderAt = if (wake == null) 0 else bedtime.nextReminder(wake, now, zone)),
        zone = zone.id,
    )
}

/** What comes next, soonest first. */
fun ClockData.events(): List<ClockEvent> = buildList {
    for (a in alarms) if (a.ringsAt > 0) add(ClockEvent(EventKind.Alarm, a.id, a.ringsAt, a.label))
    for (t in timers) if (t.endAt != null && !t.done) add(ClockEvent(EventKind.Timer, t.id, t.endAt, t.label))
    if (bedtime.nextReminderAt > 0) add(ClockEvent(EventKind.Bedtime, WAKE_ALARM_ID, bedtime.nextReminderAt))
}.sortedBy { it.at }

/** Next alarm that will ring, for the head of the list and the widgets. */
fun ClockData.nextAlarm(): Alarm? = alarms.filter { it.ringsAt > 0 }.minByOrNull { it.ringsAt }

/** Result of [ClockData.fire]: the new data, and what is due. */
class Fired(val data: ClockData, val due: List<ClockEvent>)

/** Takes out everything due at [now] and plans what follows. */
fun ClockData.fire(now: Long, zone: TimeZone): Fired {
    val due = events().filter { it.at <= now }
    if (due.isEmpty()) return Fired(this, due)
    val ids = due.groupBy({ it.kind }, { it.id })
    val alarmIds = ids[EventKind.Alarm].orEmpty().toSet()
    val timerIds = ids[EventKind.Timer].orEmpty().toSet()
    val next = copy(
        alarms = alarms.map { a ->
            when {
                a.id !in alarmIds -> a
                // The snooze of an alarm that rings once: it was already turned off
                a.snoozedUntil > 0 -> a.copy(snoozedUntil = 0)
                a.days == 0 -> a.copy(enabled = false, nextAt = 0, date = null)
                else -> a.planned(now, zone)
            }
        },
        timers = timers.map { if (it.id in timerIds) it.copy(done = true) else it },
    )
    val wake = next.alarms.firstOrNull { it.id == WAKE_ALARM_ID }
    val reminder = if (wake == null) 0 else next.bedtime.nextReminder(wake, now, zone)
    return Fired(next.copy(bedtime = next.bedtime.copy(nextReminderAt = reminder)), due)
}

/** The clock of the device was set [delta] ms later: what is measured keeps its length. */
fun ClockData.shifted(delta: Long): ClockData = copy(
    timers = timers.map { t -> t.copy(endAt = t.endAt?.plus(delta)) },
    stopwatch = stopwatch.copy(startedAt = stopwatch.startedAt?.plus(delta)),
    alarms = alarms.map { a -> if (a.snoozedUntil > 0) a.copy(snoozedUntil = a.snoozedUntil + delta) else a },
)

/** The rings of the next [days] days, for a system that must know them in advance (iPhone). */
fun ClockData.upcoming(now: Long, zone: TimeZone, days: Int, limit: Int): List<ClockEvent> {
    val end = now + days * 86_400_000L
    val all = events().filter { it.at in (now + 1)..end }.toMutableList()
    for (a in alarms) if (a.enabled && a.days != 0) {
        var at = a.nextAt
        while (at > 0) {
            at = a.nextAfter(at, zone)
            if (at !in 1..end) break
            all += ClockEvent(EventKind.Alarm, a.id, at, a.label)
        }
    }
    return all.sortedBy { it.at }.take(limit)
}
