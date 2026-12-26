package com.sanobld.suite.maps.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.MonthStat
import com.sanobld.suite.maps.data.StatsPref
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.durationText
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.settings.SettingsNote
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection

@Composable
private fun Figure(value: String, name: String, modifier: Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(name, style = MaterialTheme.typography.bodySmall, maxLines = 2)
        }
    }
}

@Composable
fun StatsPage(nav: NavController) {
    val settings = Maps.navigator.settings
    val units by settings.collectAsState(MapsPrefs.units)
    val lines by settings.collectAsState(StatsPref)
    val months = lines.mapNotNull(MonthStat::read).sortedBy { it.month }
    val metres = months.sumOf { it.metres }
    val seconds = months.sumOf { it.seconds }
    SettingsPageFrame(nav, tx("maps_stats")) {
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(distanceText(metres, units), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text(tx("maps_stats_total"))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Figure(months.sumOf { it.trips }.toString(), tx("maps_stats_trips"), Modifier.weight(1f).padding(end = 8.dp))
            Figure(durationText(seconds), tx("maps_stats_time"), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth()) {
            Figure(distanceText(months.maxOfOrNull { it.longest } ?: 0.0, units), tx("maps_stats_longest"), Modifier.weight(1f).padding(end = 8.dp))
            Figure(distanceText(months.lastOrNull()?.metres ?: 0.0, units), tx("maps_stats_month"), Modifier.weight(1f))
        }
        val shown = months.takeLast(6)
        if (shown.isNotEmpty()) {
            val most = shown.maxOf { it.metres }.coerceAtLeast(1.0)
            val grow = remember { Animatable(0f) }
            LaunchedEffect(Unit) { grow.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 200f)) }
            Group {
                for (month in shown) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(month.month, Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
                    Box(Modifier.weight(1f).height(12.dp)) {
                        Box(Modifier.fillMaxWidth((month.metres / most * grow.value).toFloat().coerceIn(0.02f, 1f)).height(12.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                    }
                    Text(distanceText(month.metres, units), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        SettingsSection(tx("maps_history")) {
            row {
                val on by settings.collectAsState(MapsPrefs.keepStats)
                SettingSwitchRow(Icons.Rounded.BarChart, tx("maps_stats_keep"), on, { settings.put(MapsPrefs.keepStats, it) })
            }
            row { SettingActionRow(Icons.Rounded.DeleteSweep, tx("maps_stats_erase"), onClick = { settings.put(StatsPref, emptyList()) }) }
        }
        SettingsNote(Icons.Rounded.Info, tx("maps_stats_note"), tone = 1)
    }
}
