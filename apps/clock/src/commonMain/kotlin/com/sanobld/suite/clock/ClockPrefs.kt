package com.sanobld.suite.clock

import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.IntPref
import com.sanobld.suite.data.StringPref

/** Settings of the clock. The suite's own are in Prefs. */
object ClockPrefs {
    /** ClockData as JSON. */
    val data = StringPref("clock_data")

    val face = StringPref("clock_face", "digital") // digital | analog
    val seconds = BoolPref("clock_seconds", false)
    /** Monday 1 to Sunday 7, 0 = as in the country of the device. */
    val weekStart = IntPref("clock_week_start", 0)
    /** Shows the time at home when the device is in another time zone. */
    val homeClock = BoolPref("clock_home", true)
    /** "id|zone" of a city. Empty = the first zone the app saw. */
    val homeCity = StringPref("clock_home_city")
    val homeZone = StringPref("clock_home_zone")

    val alarmSound = StringPref("clock_alarm_sound", "tone:dawn")
    val timerSound = StringPref("clock_timer_sound", "tone:pulse")
    /** Timer lengths typed by hand, newest first, in ms, separated by commas. */
    val recentTimers = StringPref("clock_recent_timers")
    val timerVibrate = BoolPref("clock_timer_vibrate", true)
    /** 0 to 100, on top of the alarm volume of the device. */
    val volume = IntPref("clock_volume", 80)
    /** Seconds to reach the full volume. 0 = at once. */
    val fadeIn = IntPref("clock_fade_in", 15)
    val timerFadeIn = IntPref("clock_timer_fade_in", 0)
    val snooze = IntPref("clock_snooze", 10)
    /** Minutes before an alarm nobody answers goes quiet. 0 = never. */
    val silence = IntPref("clock_silence", 10)
    /** Android: what the volume buttons do while an alarm rings: volume | snooze | stop. */
    val volumeButtons = StringPref("clock_volume_buttons", "volume")

    /** Imported sounds, "file name|title" one per line. */
    val sounds = StringPref("clock_sounds")
    val sleepSound = StringPref("clock_sleep_sound", "rain")
    val sleepMinutes = IntPref("clock_sleep_minutes", 30)
}
