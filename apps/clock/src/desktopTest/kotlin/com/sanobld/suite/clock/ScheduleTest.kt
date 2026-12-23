package com.sanobld.suite.clock

import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.Bedtime
import com.sanobld.suite.clock.model.ClockData
import com.sanobld.suite.clock.model.EventKind
import com.sanobld.suite.clock.model.Stopwatch
import com.sanobld.suite.clock.model.TimerItem
import com.sanobld.suite.clock.model.WAKE_ALARM_ID
import com.sanobld.suite.clock.model.fire
import com.sanobld.suite.clock.model.lapList
import com.sanobld.suite.clock.model.nextAlarm
import com.sanobld.suite.clock.model.planned
import com.sanobld.suite.clock.model.shifted
import com.sanobld.suite.clock.model.skippingNext
import com.sanobld.suite.clock.model.upcoming
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val PARIS = TimeZone.of("Europe/Paris")
private const val EVERY_DAY = 0b1111111
private const val WEEKDAYS = 0b0011111

/** Milliseconds of "2026-12-23T10:08" in Paris, or in [zone]. */
fun at(text: String, zone: TimeZone = PARIS): Long = LocalDateTime.parse(text).toInstant(zone).toEpochMilliseconds()

private fun day(text: String) = LocalDate.parse(text).toEpochDays()

class ScheduleTest {
    private val now = at("2026-12-23T10:08") // a Wednesday

    private fun Alarm.next(from: Long = now) = planned(from, PARIS).nextAt

    @Test
    fun onceIsTodayOrTomorrow() {
        assertEquals(at("2026-12-23T10:09"), Alarm("a", 10, 9).next())
        assertEquals(at("2026-12-24T10:08"), Alarm("a", 10, 8).next(), "the minute that has begun is over")
        assertEquals(at("2026-12-24T07:00"), Alarm("a", 7, 0).next())
    }

    @Test
    fun daysOfTheWeek() {
        assertEquals(at("2026-12-28T07:00"), Alarm("a", 7, 0, days = 1).next()) // Monday
        assertEquals(at("2026-12-28T07:00"), Alarm("a", 7, 0, days = WEEKDAYS).next(at("2026-12-25T08:00"))) // Friday to Monday
        assertEquals(at("2026-12-30T07:00"), Alarm("a", 7, 0, days = 0b100).next()) // same day next week
    }

    @Test
    fun oneDate() {
        assertEquals(at("2027-01-31T06:30"), Alarm("a", 6, 30, date = day("2027-01-31")).next())
        val gone = Alarm("a", 6, 30, date = day("2026-12-23")).planned(now, PARIS)
        assertFalse(gone.enabled)
        assertEquals(0, gone.nextAt)
    }

    @Test
    fun summerTime() {
        // 28 March 2027: 02:00 becomes 03:00. 02:30 does not exist and rings at 03:30.
        assertEquals(at("2027-03-28T03:30"), Alarm("a", 2, 30, days = EVERY_DAY).next(at("2027-03-27T12:00")))
        // 31 October 2027: 02:30 happens twice and rings once
        val first = Alarm("a", 2, 30, days = EVERY_DAY).next(at("2027-10-30T12:00"))
        assertEquals(at("2027-11-01T02:30"), Alarm("a", 2, 30, days = EVERY_DAY).next(first))
        // 7:00 stays 7:00 on both sides
        assertEquals(at("2027-03-28T07:00"), Alarm("a", 7, 0, days = EVERY_DAY).next(at("2027-03-27T12:00")))
    }

    @Test
    fun pauseAndSkip() {
        val a = Alarm("a", 7, 0, days = EVERY_DAY, pauseFrom = day("2026-12-24"), pauseTo = day("2027-01-03"))
        assertEquals(at("2027-01-04T07:00"), a.next())
        val skipped = Alarm("a", 7, 0, days = EVERY_DAY).skippingNext(now, PARIS)
        assertEquals(at("2026-12-25T07:00"), skipped.nextAt)
        assertEquals(at("2026-12-25T07:00"), skipped.next(at("2026-12-23T20:00")), "still skipped after a restart")
        assertEquals(0, skipped.planned(at("2026-12-24T09:00"), PARIS).skipUntil, "forgotten once it is over")
        // A pause without end does not loop for ever
        assertEquals(0, a.copy(pauseTo = day("2090-01-01")).next())
    }

    @Test
    fun fireTurnsOffOnceAndPlansTheNextDay() {
        val data = ClockData(alarms = listOf(Alarm("once", 10, 30), Alarm("daily", 10, 30, days = EVERY_DAY), Alarm("later", 11, 0))).planned(now, PARIS)
        assertTrue(data.fire(at("2026-12-23T10:29:59"), PARIS).due.isEmpty())
        val fired = data.fire(at("2026-12-23T10:30"), PARIS)
        assertEquals(setOf("once", "daily"), fired.due.map { it.id }.toSet())
        assertFalse(fired.data.alarms[0].enabled)
        assertEquals(at("2026-12-24T10:30"), fired.data.alarms[1].nextAt)
        assertEquals("later", fired.data.nextAlarm()?.id)
        assertTrue(fired.data.fire(at("2026-12-23T10:30"), PARIS).due.isEmpty(), "rings only once")
    }

    @Test
    fun snoozeRingsAgainAndKeepsTheDays() {
        val late = at("2026-12-23T10:40")
        val data = ClockData(alarms = listOf(Alarm("a", 10, 30, days = EVERY_DAY, snoozedUntil = late))).planned(now, PARIS)
        assertEquals(late, data.nextAlarm()?.ringsAt)
        val fired = data.planned(at("2026-12-23T10:31"), PARIS).fire(late, PARIS)
        assertEquals(1, fired.due.size)
        assertEquals(at("2026-12-24T10:30"), fired.data.alarms[0].ringsAt)
    }

    @Test
    fun aTripMovesTheAlarmsNotTheTimers() {
        val data = ClockData(alarms = listOf(Alarm("a", 7, 0)), timers = listOf(TimerItem("t", 60_000, endAt = now + 60_000))).planned(now, PARIS)
        val tokyo = data.planned(now, TimeZone.of("Asia/Tokyo"))
        assertEquals(at("2026-12-24T07:00", TimeZone.of("Asia/Tokyo")), tokyo.alarms[0].nextAt)
        assertEquals(now + 60_000, tokyo.timers[0].endAt)
        assertEquals("Asia/Tokyo", tokyo.zone)
    }

    @Test
    fun aClockThatIsSetKeepsLengths() {
        val hour = 3_600_000L
        val data = ClockData(timers = listOf(TimerItem("t", 60_000, endAt = now + 60_000)), stopwatch = Stopwatch(startedAt = now - 5_000)).shifted(hour)
        assertEquals(60_000, data.timers[0].left(now + hour))
        assertEquals(5_000, data.stopwatch.elapsed(now + hour))
    }

    @Test
    fun bedtimeReminder() {
        fun reminder(bed: Bedtime, wake: Alarm, from: Long) = ClockData(alarms = listOf(wake), bedtime = bed).planned(from, PARIS).bedtime.nextReminderAt
        val wake = Alarm(WAKE_ALARM_ID, 7, 0, days = WEEKDAYS)
        val bed = Bedtime(true, 23, 0, 15)
        assertEquals(at("2026-12-23T22:45"), reminder(bed, wake, now))
        // Friday evening: the next morning with an alarm is Monday, so the reminder is on Sunday
        assertEquals(at("2026-12-27T22:45"), reminder(bed, wake, at("2026-12-25T12:00")))
        // After midnight: the evening is the same day as the alarm
        assertEquals(at("2026-12-24T00:15"), reminder(Bedtime(true, 0, 30, 15), wake, now))
        // Tonight's reminder has gone: tomorrow's
        assertEquals(at("2026-12-24T22:45"), reminder(bed, wake, at("2026-12-23T22:50")))
        assertEquals(0, reminder(bed.copy(remind = -1), wake, now))
        assertEquals(0, reminder(bed.copy(enabled = false), wake, now))
    }

    @Test
    fun upcomingListsEveryRing() {
        val data = ClockData(alarms = listOf(Alarm("d", 7, 0, days = EVERY_DAY), Alarm("o", 12, 0)), timers = listOf(TimerItem("t", 1000, endAt = now + 1000))).planned(now, PARIS)
        val list = data.upcoming(now, PARIS, 3, 60)
        assertEquals(listOf("t", "o", "d", "d", "d"), list.map { it.id })
        assertEquals(list.map { it.at }.sorted(), list.map { it.at })
        assertEquals(2, data.upcoming(now, PARIS, 300, 2).size)
    }

    @Test
    fun timerAndLaps() {
        val t = TimerItem("t", 60_000, endAt = now + 60_000)
        val fired = ClockData(timers = listOf(t)).fire(now + 60_000, PARIS)
        assertEquals(EventKind.Timer, fired.due.single().kind)
        assertTrue(fired.data.timers[0].done)
        assertEquals(-5_000, fired.data.timers[0].left(now + 65_000))

        val laps = Stopwatch(before = 60_000, laps = listOf(10_000, 15_000, 35_000)).lapList()
        assertEquals(listOf(3, 2, 1), laps.map { it.number })
        assertEquals(listOf(20_000L, 5_000L, 10_000L), laps.map { it.length })
        assertTrue(laps[0].worst && laps[1].best && !laps[2].best)
        assertTrue(Stopwatch(laps = listOf(5, 20)).lapList().none { it.best || it.worst })
    }
}
