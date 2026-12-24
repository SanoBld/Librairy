package com.sanobld.suite.clock

import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.Bedtime
import com.sanobld.suite.clock.model.EventKind
import com.sanobld.suite.clock.model.SavedCity
import com.sanobld.suite.clock.model.WAKE_ALARM_ID
import com.sanobld.suite.clock.sound.Sounds
import com.sanobld.suite.clock.sound.SoundSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MINUTE = 60_000L

class EngineTest {
    private val data get() = ClockEngine.data.value
    private val ringing get() = ClockEngine.ringing.value

    @Test
    fun alarmRingsSnoozesAndStops() = clockTest { platform, _ ->
        val a = ClockEngine.newAlarm(10, 10)
        assertEquals(at("2026-12-23T10:10"), a.nextAt)
        assertEquals(a.nextAt, platform.planned.alarms.single().ringsAt, "the system knows about it")
        assertTrue(ClockEngine.busy.value)
        testNow += MINUTE
        ClockEngine.check()
        assertTrue(ringing.isEmpty())
        testNow = a.nextAt
        ClockEngine.check()
        assertEquals(a.id, ringing.single().id)
        assertTrue(ClockEngine.isRinging.value)
        ClockEngine.snooze(ringing.single())
        assertFalse(ClockEngine.isRinging.value)
        assertEquals(testNow + 10 * MINUTE, data.alarms.single().ringsAt)
        testNow += 10 * MINUTE
        ClockEngine.check()
        ClockEngine.stop(ringing.single())
        assertTrue(ringing.isEmpty())
        assertFalse(data.alarms.single().enabled)
        assertFalse(ClockEngine.busy.value, "nothing left to wait for")
    }

    @Test
    fun aRestartForgetsNothing() = clockTest { platform, _ ->
        ClockEngine.saveAlarm(Alarm("a", 7, 0, "Travail", days = 0b1111111))
        ClockEngine.addTimer(5 * MINUTE)
        ClockEngine.toggleStopwatch()
        ClockEngine.addCity(SavedCity("1850147", "Asia/Tokyo"))
        ClockEngine.addCity(SavedCity("1850147", "Asia/Tokyo"))
        val before = data
        assertEquals(1, before.cities.size)
        testNow += 2 * MINUTE
        ClockEngine.start(SuiteContainer.instance, platform)
        assertEquals(before, data)
        assertEquals(3 * MINUTE, data.timers.single().left(testNow))
        assertEquals(2 * MINUTE, data.stopwatch.elapsed(testNow))
    }

    @Test
    fun whatWasMissedIsSaidNotRung() = clockTest { platform, _ ->
        ClockEngine.saveAlarm(Alarm("a", 11, 0, "Rendez-vous"))
        ClockEngine.addTimer(MINUTE)
        testNow = at("2026-12-23T12:00")
        ClockEngine.start(SuiteContainer.instance, platform)
        assertTrue(ringing.isEmpty())
        assertEquals(2, platform.notes.size, platform.notes.toString())
        assertTrue(platform.notes.any { "Alarme manquée · 11:00 · Rendez-vous" in it }, platform.notes.toString())
        assertFalse(data.alarms.single().enabled)
    }

    @Test
    fun aLittleLateStillRings() = clockTest { platform, _ ->
        ClockEngine.newAlarm(10, 10)
        testNow = at("2026-12-23T10:13")
        ClockEngine.start(SuiteContainer.instance, platform)
        assertEquals(1, ringing.size)
    }

    @Test
    fun timerLife() = clockTest { _, _ ->
        val id = ClockEngine.addTimer(5 * MINUTE).id
        fun t() = data.timers.single()
        testNow += MINUTE
        ClockEngine.toggleTimer(id)
        testNow += 30 * MINUTE
        assertEquals(4 * MINUTE, t().left(testNow))
        ClockEngine.toggleTimer(id)
        ClockEngine.addMinute(id)
        assertEquals(5 * MINUTE, t().left(testNow))
        testNow += 5 * MINUTE
        ClockEngine.check()
        assertEquals(EventKind.Timer, ringing.single().kind)
        ClockEngine.snooze(ringing.single()) // one more minute
        assertTrue(ringing.isEmpty())
        assertEquals(MINUTE, t().left(testNow))
        testNow += MINUTE
        ClockEngine.check()
        ClockEngine.stop(ringing.single())
        assertFalse(t().done || t().running)
        assertEquals(5 * MINUTE, t().remaining)
        ClockEngine.deleteTimer(id)
        assertTrue(data.timers.isEmpty())
    }

    @Test
    fun alarmsComeBeforeTimers() = clockTest { _, _ ->
        ClockEngine.addTimer(2 * MINUTE)
        ClockEngine.newAlarm(10, 10)
        testNow = at("2026-12-23T10:10")
        ClockEngine.check()
        assertEquals(listOf(EventKind.Alarm, EventKind.Timer), ringing.map { it.kind })
    }

    @Test
    fun nobodyAnswers() = clockTest(before = { it.put(ClockPrefs.silence, 1) }) { platform, _ ->
        ClockEngine.newAlarm(10, 9)
        testNow += MINUTE
        ClockEngine.check()
        testNow += 2 * MINUTE
        runBlocking { withTimeout(10_000) { ClockEngine.ringing.first { it.isEmpty() } } }
        // The message follows right after
        val end = System.currentTimeMillis() + 5_000
        while (platform.notes.isEmpty() && System.currentTimeMillis() < end) Thread.sleep(10)
        assertTrue("Alarme manquée" in platform.notes.single())
    }

    @Test
    fun itWaitsByItself() = clockTest(FakePlatform(waitsItself = true)) { _, _ ->
        ClockEngine.addTimer(100)
        testNow += 200
        ClockEngine.addTimer(60 * MINUTE) // any change wakes the wait
        runBlocking { withTimeout(5_000) { ClockEngine.ringing.first { it.isNotEmpty() } } }
    }

    @Test
    fun anotherTimeZone() = clockTest { _, _ ->
        ClockEngine.newAlarm(20, 0)
        ClockTime.zoneSource = { TimeZone.of("America/New_York") }
        ClockEngine.check()
        assertEquals(at("2026-12-23T20:00", TimeZone.of("America/New_York")), data.alarms.single().nextAt)
    }

    @Test
    fun bedtime() = clockTest { platform, _ ->
        ClockEngine.saveBedtime(Bedtime(true, 23, 0, 15), Alarm(WAKE_ALARM_ID, 7, 0, days = 0b1111111))
        testNow = at("2026-12-23T22:45")
        ClockEngine.check()
        assertTrue(ringing.isEmpty())
        assertTrue("Coucher dans 15 min" in platform.notes.single(), platform.notes.toString())
        ClockEngine.toggleAlarm(WAKE_ALARM_ID, false)
        assertFalse(data.bedtime.enabled)
        ClockEngine.toggleAlarm(WAKE_ALARM_ID, true)
        assertTrue(data.bedtime.enabled)
        ClockEngine.deleteAlarm(WAKE_ALARM_ID)
        assertEquals(0, data.bedtime.nextReminderAt)
    }

    @Test
    fun anOldDateRingsAtTheNextOccasion() = clockTest { _, _ ->
        val yesterday = kotlinx.datetime.LocalDate(2026, 12, 22).toEpochDays()
        assertFalse(ClockEngine.saveAlarm(Alarm("a", 9, 0, date = yesterday)).enabled)
        assertEquals(at("2026-12-24T09:00"), ClockEngine.toggleAlarm("a", true)?.nextAt)
    }

    @Test
    fun damagedDataDoesNotStopTheApp() = clockTest(before = { it.put(ClockPrefs.data, "{oops") }) { _, _ ->
        assertTrue(data.alarms.isEmpty())
    }

    @Test
    fun sounds() = clockTest { _, settings ->
        assertNull(Sounds.source(Sounds.SILENT))
        assertEquals("dawn", assertIs<SoundSource.Wav>(Sounds.source("tone:nothing-like-this")).name)
        val s = Sounds.import(settings, "Mon | son.wav", byteArrayOf(1, 2, 3))!!
        try {
            assertEquals("Mon   son", s.title)
            Sounds.import(settings, "Mon | son.wav", byteArrayOf(1, 2, 3))
            assertEquals(1, Sounds.imported(settings).size)
            assertTrue(java.io.File(assertIs<SoundSource.File>(Sounds.source(s.id)).path).isFile)
        } finally {
            Sounds.delete(settings, s.id)
        }
        assertTrue(Sounds.imported(settings).isEmpty())
        assertNull(Sounds.import(settings, "vide.wav", ByteArray(0)))
    }
}
