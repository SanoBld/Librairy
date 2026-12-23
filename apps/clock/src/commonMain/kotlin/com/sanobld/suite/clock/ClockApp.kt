package com.sanobld.suite.clock

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.clock.resources.Res
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.TabPage

/** What this app gives to the common base (see SuiteApp). */
val ClockApp = SuiteApp(
    id = "clock",
    name = { tx("clock_app") },
    version = SUITE_VERSION,
    tabs = listOf(
        SuiteTab("alarms", Icons.Outlined.Alarm, Icons.Rounded.Alarm, { tx("clock_tab_alarms") }) { SoonTab("clock_tab_alarms", Icons.Rounded.Alarm) },
        SuiteTab("world", Icons.Outlined.Schedule, Icons.Rounded.Schedule, { tx("clock_tab_world") }) { WorldClockTab() },
        SuiteTab("timers", Icons.Outlined.HourglassEmpty, Icons.Rounded.HourglassEmpty, { tx("clock_tab_timers") }) { SoonTab("clock_tab_timers", Icons.Rounded.HourglassEmpty) },
        SuiteTab("stopwatch", Icons.Outlined.Timer, Icons.Rounded.Timer, { tx("clock_tab_stopwatch") }) { SoonTab("clock_tab_stopwatch", Icons.Rounded.Timer) },
    ),
    strings = { code -> Res.readBytes("files/strings/$code.json") },
)

/** Takes the place of a screen that is not written yet. */
@Composable
private fun SoonTab(titleKey: String, icon: ImageVector) {
    TabPage(tx(titleKey)) { EmptyState(icon, tx(titleKey), tx("clock_soon")) }
}
