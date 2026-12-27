package com.sanobld.suite.clock

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteOverlay
import com.sanobld.suite.SuiteSettingsPage
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.Bedtime
import com.sanobld.suite.clock.resources.Res
import com.sanobld.suite.clock.ui.AlarmsTab
import com.sanobld.suite.clock.ui.BedtimeTab
import com.sanobld.suite.clock.ui.ClockSettingsPage
import com.sanobld.suite.clock.ui.RingOverlay
import com.sanobld.suite.clock.ui.RingSettingsPage
import com.sanobld.suite.clock.ui.StopwatchTab
import com.sanobld.suite.clock.ui.TimersTab
import com.sanobld.suite.clock.ui.WorldTab
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BackupSpec

/** What this app gives to the common base (see SuiteApp). */
val ClockApp = SuiteApp(
    id = "clock",
    name = { tx("clock_app") },
    version = SUITE_VERSION,
    tabs = listOf(
        SuiteTab("alarms", Icons.Outlined.Alarm, Icons.Rounded.Alarm, { tx("clock_tab_alarms") }) { AlarmsTab() },
        SuiteTab("world", Icons.Outlined.Schedule, Icons.Rounded.Schedule, { tx("clock_tab_world") }) { WorldTab() },
        SuiteTab("timers", Icons.Outlined.HourglassEmpty, Icons.Rounded.HourglassEmpty, { tx("clock_tab_timers_short") }) { TimersTab() },
        SuiteTab("stopwatch", Icons.Outlined.Timer, Icons.Rounded.Timer, { tx("clock_tab_stopwatch_short") }) { StopwatchTab() },
        SuiteTab("bedtime", Icons.Outlined.Bedtime, Icons.Rounded.Bedtime, { tx("clock_tab_bedtime_short") }) { BedtimeTab() },
    ),
    strings = { code -> Res.readBytes("files/strings/$code.json") },
    settingsPages = listOf(
        SuiteSettingsPage("ring", Icons.Rounded.Alarm, { tx("clock_set_ring") }, { tx("clock_set_ring_text") }) { RingSettingsPage(it) },
        SuiteSettingsPage("clock", Icons.Rounded.Schedule, { tx("clock_set_clock") }, { tx("clock_set_clock_text") }) { ClockSettingsPage(it) },
    ),
    credits = listOf("GeoNames (CC BY 4.0)" to "https://www.geonames.org"),
    overlay = SuiteOverlay(ClockEngine.isRinging) { RingOverlay() },
    onStart = { ClockEngine.start(it) },
    keepsRunning = ClockEngine.busy,
    // The imported sounds; after a restore the alarms must be planned again
    backup = BackupSpec(folders = listOf("sounds"), onRestored = { ClockEngine.start(it) }),
)
