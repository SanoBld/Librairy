package com.sanobld.suite.weather.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.PlatformCaps
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.StringPref
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.ChoiceOption
import com.sanobld.suite.ui.settings.PickItem
import com.sanobld.suite.ui.settings.PickSortSheet
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingChoiceRow
import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.settings.SettingsNote
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection
import com.sanobld.suite.weather.Weather
import com.sanobld.suite.weather.backgroundWarnings
import com.sanobld.suite.weather.data.DefaultBlocks
import com.sanobld.suite.weather.data.WeatherPrefs
import com.sanobld.suite.weather.rememberNotificationAsk

@Composable
fun UnitsPage(nav: NavController) {
    @Composable
    fun choice(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, pref: StringPref, ids: List<String>) {
        val settings = SuiteContainer.instance.settings
        val value by settings.collectAsState(pref)
        SettingChoiceRow(icon, title, ids.map { ChoiceOption(it, tx("weather_u_$it")) }, value, { settings.put(pref, it) })
    }
    SettingsPageFrame(nav, tx("weather_units")) {
        SettingsSection(tx("weather_units")) {
            row { choice(Icons.Rounded.Thermostat, tx("weather_h_temp"), WeatherPrefs.temp, listOf("c", "f")) }
            row { choice(Icons.Rounded.Air, tx("weather_b_wind"), WeatherPrefs.wind, listOf("kmh", "ms", "mph", "kn", "bft")) }
            row { choice(Icons.Rounded.Umbrella, tx("weather_b_rain"), WeatherPrefs.rain, listOf("mm", "in")) }
            row { choice(Icons.Rounded.Compress, tx("weather_b_pressure"), WeatherPrefs.pressure, listOf("hpa", "mmhg", "inhg")) }
            row { choice(Icons.Rounded.Straighten, tx("weather_distance"), WeatherPrefs.distance, listOf("km", "mi")) }
            row {
                val settings = SuiteContainer.instance.settings
                val on by settings.collectAsState(WeatherPrefs.hour12)
                SettingSwitchRow(Icons.Rounded.Schedule, tx("weather_hour12"), on, { settings.put(WeatherPrefs.hour12, it) }, subtitle = tx("weather_hour12_s"))
            }
        }
    }
}

@Composable
fun ScreenPage(nav: NavController) {
    val settings = SuiteContainer.instance.settings
    val blocks by settings.collectAsState(WeatherPrefs.blocks)
    var sorting by remember { mutableStateOf(false) }
    SettingsPageFrame(nav, tx("weather_screen")) {
        SettingsSection(tx("weather_screen")) {
            row { SettingActionRow(Icons.Rounded.Dashboard, tx("weather_blocks"), subtitle = tx("weather_blocks_s"), onClick = { sorting = true }) }
            row { Switch(Icons.Rounded.Animation, "weather_sky_moves", WeatherPrefs.animatedSky) }
            if (PlatformCaps.name != "desktop") row { Switch(Icons.Rounded.Vibration, "weather_sky_haptics", WeatherPrefs.skyHaptics) }
        }
        if (backgroundWarnings) {
            SettingsSection(tx("weather_notify")) {
                row { NotifyRow(Icons.Rounded.WarningAmber, "weather_notify_alerts", WeatherPrefs.notifyAlerts) }
                row { NotifyRow(Icons.Rounded.WaterDrop, "weather_notify_rain", WeatherPrefs.notifyRain) }
            }
            SettingsNote(Icons.Rounded.Info, tx("weather_notify_note"), tone = 1)
        }
    }
    if (sorting) PickSortSheet(
        tx("weather_blocks"), DefaultBlocks.map { PickItem(it, tx("weather_b_$it")) }, blocks,
        onSave = {
            settings.put(WeatherPrefs.blocks, it.selected)
            sorting = false
        },
        onDismiss = { sorting = false },
    )
}

@Composable
private fun Switch(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, pref: BoolPref) {
    val settings = SuiteContainer.instance.settings
    val on by settings.collectAsState(pref)
    SettingSwitchRow(icon, tx(text), on, { settings.put(pref, it) }, subtitle = tx(text + "_s"))
}

/** Turned on only when the system lets the app show notifications. */
@Composable
private fun NotifyRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, pref: BoolPref) {
    val settings = SuiteContainer.instance.settings
    val on by settings.collectAsState(pref)
    val ask = rememberNotificationAsk { ok ->
        if (ok) {
            settings.put(pref, true)
            Weather.onBackgroundChange()
        } else {
            M3Overlay.toast(tx("weather_notify_denied"))
        }
    }
    SettingSwitchRow(icon, tx(text), on, {
        if (it) ask() else {
            settings.put(pref, false)
            Weather.onBackgroundChange()
        }
    }, subtitle = tx(text + "_s"))
}
