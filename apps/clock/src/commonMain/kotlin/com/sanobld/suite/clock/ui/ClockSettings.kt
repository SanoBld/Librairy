package com.sanobld.suite.clock.ui

import androidx.compose.animation.fadeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsPaused
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockPrefs
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.PlatformCaps
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.IntPref
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.ChoiceOption
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingChoiceRow
import com.sanobld.suite.ui.settings.SettingSliderRow
import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection
import kotlin.math.roundToInt

@Composable
fun ClockSettingsPage(nav: NavController) {
    val settings = SuiteContainer.instance.settings
    val hours by settings.collectAsState(ClockPrefs.hours)
    val face by settings.collectAsState(ClockPrefs.face)
    val seconds by settings.collectAsState(ClockPrefs.seconds)
    val week by settings.collectAsState(ClockPrefs.weekStart)
    val home by settings.collectAsState(ClockPrefs.homeClock)
    val homeCity by settings.collectAsState(ClockPrefs.homeCity)
    val homeZone by settings.collectAsState(ClockPrefs.homeZone)
    val book = useCityBook()
    val language by LocaleManager.code.collectAsState()
    SettingsPageFrame(nav, tx("clock_set_clock")) {
        SettingsSection(tx("clock_set_show")) {
            row { SettingChoiceRow(Icons.Rounded.Schedule, tx("clock_set_face"), listOf(ChoiceOption("digital", tx("clock_digital")), ChoiceOption("analog", tx("clock_analog"))), face, { settings.put(ClockPrefs.face, it) }) }
            row { SettingSwitchRow(Icons.Rounded.AvTimer, tx("clock_set_seconds"), seconds, { settings.put(ClockPrefs.seconds, it) }) }
            row { SettingChoiceRow(Icons.Rounded.AccessTime, tx("clock_set_hours"), listOf(ChoiceOption("auto", tx("clock_set_device")), ChoiceOption("24", "24 h"), ChoiceOption("12", "12 h")), hours, { settings.put(ClockPrefs.hours, it) }) }
            row {
                val names = StringTable.array("clock_days_long")
                SettingChoiceRow(Icons.Rounded.CalendarToday, tx("clock_set_week"), listOf(ChoiceOption("0", tx("clock_set_device"))) + listOf(1, 6, 7).map { ChoiceOption(it.toString(), names.getOrElse(it - 1) { "" }) }, week.toString(), { settings.put(ClockPrefs.weekStart, it.toInt()) })
            }
        }
        SettingsSection(tx("clock_set_travel"), footer = tx("clock_set_home_note")) {
            row { SettingSwitchRow(Icons.Rounded.Home, tx("clock_set_home"), home, { settings.put(ClockPrefs.homeClock, it) }) }
            row {
                val city = book?.let { if ('|' in homeCity) it.city(homeCity.substringBefore('|')) else it.ofZone(homeZone) }
                SettingActionRow(Icons.Rounded.LocationCity, tx("clock_set_home_city"), subtitle = city?.let { book.name(it, language) } ?: homeZone, onClick = {
                    nav.push("home_city") { CityPage(it) { c -> settings.put(ClockPrefs.homeCity, "${c.id}|${c.zone}") } }
                })
            }
        }
    }
}

@Composable
fun RingSettingsPage(nav: NavController) {
    val settings = SuiteContainer.instance.settings
    val sound by settings.collectAsState(ClockPrefs.alarmSound)
    val timerSound by settings.collectAsState(ClockPrefs.timerSound)
    val timerVibrate by settings.collectAsState(ClockPrefs.timerVibrate)
    val volume by settings.collectAsState(ClockPrefs.volume)
    val fade by settings.collectAsState(ClockPrefs.fadeIn)
    val timerFade by settings.collectAsState(ClockPrefs.timerFadeIn)
    val snooze by settings.collectAsState(ClockPrefs.snooze)
    val silence by settings.collectAsState(ClockPrefs.silence)
    val buttons by settings.collectAsState(ClockPrefs.volumeButtons)
    @Composable
    fun fadeRow(value: Int, pref: IntPref) = SettingChoiceRow(
        Icons.AutoMirrored.Rounded.VolumeUp, tx("clock_set_fade"),
        listOf(0, 5, 15, 30, 60).map { ChoiceOption(it.toString(), if (it == 0) tx("clock_never") else tx("clock_unit_s", mapOf("n" to it.toString()))) },
        value.toString(), { settings.put(pref, it.toInt()) },
    )
    SettingsPageFrame(nav, tx("clock_set_ring")) {
        AlarmNotices()
        ClockEngine.platform.autostart?.let { auto ->
            var on by remember { mutableStateOf(auto.enabled) }
            SettingsSection(tx("clock_set_computer")) {
                row { SettingSwitchRow(Icons.Rounded.PowerSettingsNew, tx("clock_set_autostart"), on, { auto.enabled = it; on = auto.enabled }, subtitle = tx("clock_set_autostart_text")) }
            }
        }
        SettingsSection(tx("clock_tab_alarms")) {
            row { SettingActionRow(Icons.Rounded.MusicNote, tx("clock_set_default_sound"), subtitle = soundTitle(sound), onClick = { nav.push("sound") { SoundPage(it, sound, false) { id -> settings.put(ClockPrefs.alarmSound, id) } } }) }
            row {
                SettingSliderRow(
                    Icons.AutoMirrored.Rounded.VolumeUp, tx("clock_set_volume"), "$volume %", volume.toFloat(), 5f, 100f, 19,
                    { settings.put(ClockPrefs.volume, it.roundToInt()) }, { ClockEngine.preview(settings.get(ClockPrefs.alarmSound)) },
                )
            }
            row { fadeRow(fade, ClockPrefs.fadeIn) }
            row { SettingChoiceRow(Icons.Rounded.Snooze, tx("clock_set_snooze"), listOf(1, 2, 5, 10, 15, 20, 30).map { ChoiceOption(it.toString(), durationText(it * 60_000L)) }, snooze.toString(), { settings.put(ClockPrefs.snooze, it.toInt()) }) }
            row { SettingChoiceRow(Icons.Rounded.NotificationsPaused, tx("clock_set_silence"), listOf(1, 5, 10, 15, 20, 30, 0).map { ChoiceOption(it.toString(), if (it == 0) tx("clock_never") else durationText(it * 60_000L)) }, silence.toString(), { settings.put(ClockPrefs.silence, it.toInt()) }) }
            if (PlatformCaps.name == "android") row {
                SettingChoiceRow(Icons.Rounded.SmartButton, tx("clock_set_buttons"), listOf("volume" to "clock_set_buttons_volume", "snooze" to "clock_snooze", "stop" to "clock_stop").map { (id, k) -> ChoiceOption(id, tx(k)) }, buttons, { settings.put(ClockPrefs.volumeButtons, it) })
            }
        }
        SettingsSection(tx("clock_tab_timers")) {
            row { SettingActionRow(Icons.Rounded.MusicNote, tx("clock_sound"), subtitle = soundTitle(timerSound), onClick = { nav.push("sound") { SoundPage(it, timerSound, false) { id -> settings.put(ClockPrefs.timerSound, id) } } }) }
            row { fadeRow(timerFade, ClockPrefs.timerFadeIn) }
            if (PlatformCaps.name != "desktop") row { SettingSwitchRow(Icons.Rounded.Vibration, tx("clock_vibrate"), timerVibrate, { settings.put(ClockPrefs.timerVibrate, it) }) }
        }
    }
    DisposableEffect(Unit) { onDispose { ClockEngine.stopPreview() } }
}
