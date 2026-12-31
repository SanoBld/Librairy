package com.sanobld.suite.maps.ui

import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import com.sanobld.suite.ui.settings.ChoiceOption
import com.sanobld.suite.ui.settings.SettingChoiceRow
import com.sanobld.suite.maps.map.MapFilter
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.sanobld.suite.ui.components.M3Overlay
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Download
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3LabelButton
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Satellite
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.map.MapMode
import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.theme.m3Clickable

/** The faces of the map, and what it shows. */
@Composable
internal fun LayersContent(settings: SettingsStore, onDownload: () -> Unit) {
    val mode by settings.collectAsState(MapsPrefs.mode)
    val scheme = MaterialTheme.colorScheme
    for (row in MapMode.entries.chunked(2)) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        for (m in row) {
            val on = MapMode.of(mode) == m
            val (icon, color) = when (m) {
                MapMode.Standard -> Icons.Rounded.Map to Color(0xFF35A852)
                MapMode.Satellite -> Icons.Rounded.Satellite to Color(0xFF3B6E4F)
                MapMode.Transit -> Icons.Rounded.DirectionsTransit to Color(0xFF2F77D1)
                MapMode.Bike -> Icons.Rounded.DirectionsBike to Color(0xFF0F9D45)
            }
            Surface(
                Modifier.weight(1f).m3Clickable({ settings.put(MapsPrefs.mode, m.key) }, shape = RoundedCornerShape(18.dp)),
                shape = RoundedCornerShape(18.dp),
                color = if (on) scheme.secondaryContainer else scheme.surfaceContainerHighest,
                border = if (on) BorderStroke(2.dp, scheme.primary) else null,
            ) {
                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Mark(icon, color, 44)
                    Text(tx("maps_mode_map_${m.key}"), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
    @Composable
    fun toggle(icon: androidx.compose.ui.graphics.vector.ImageVector, key: String, pref: BoolPref) {
        val on by settings.collectAsState(pref)
        SettingSwitchRow(icon, tx(key), on, { settings.put(pref, it) })
    }
    M3LabelButton(tx("maps_offline_here"), onDownload, Modifier.padding(bottom = 8.dp), icon = Icons.Rounded.Download, kind = M3ButtonKind.Tonal, expand = true)
    DownloadProgress()
    Group {
        val key by settings.collectAsState(MapsPrefs.trafficKey)
        val traffic by settings.collectAsState(MapsPrefs.trafficLayer)
        SettingSwitchRow(Icons.Rounded.Traffic, tx("maps_traffic"), traffic && key.isNotEmpty(), {
            if (key.isEmpty()) M3Overlay.toast(tx("maps_traffic_need_key")) else settings.put(MapsPrefs.trafficLayer, it)
        })
        toggle(Icons.Rounded.Storefront, "maps_marks", MapsPrefs.marks)
    }
    Heading(tx("maps_show"))
    BuildingsRow(settings)
    FilterRows(settings)
}

/** Buildings standing, flat, or not at all. */
@Composable
internal fun BuildingsRow(settings: SettingsStore) {
    val style by settings.collectAsState(MapsPrefs.buildings)
    Group {
        SettingChoiceRow(Icons.Rounded.Apartment, tx("maps_buildings"), listOf("auto", "3d", "flat", "off").map { ChoiceOption(it, tx("maps_buildings_$it")) }, style, { settings.put(MapsPrefs.buildings, it) })
    }
}

/** What is written and marked on the map, kind by kind. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterRows(settings: SettingsStore) {
    val off by settings.collectAsState(MapsPrefs.hidden)
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (f in MapFilter.entries) {
            val on = f.key !in off
            FilterChip(on, { settings.put(MapsPrefs.hidden, if (on) off + f.key else off - f.key) }, { Text(tx("maps_show_${f.key}")) },
                leadingIcon = if (on) ({ Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }) else null)
        }
    }
}

/** The filters of the map as buttons over it. */
@Composable
internal fun MapChips(settings: SettingsStore, modifier: Modifier = Modifier) {
    val off by settings.collectAsState(MapsPrefs.hidden)
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (f in MapFilter.entries) {
            val on = f.key !in off
            FilterChip(
                on, { settings.put(MapsPrefs.hidden, if (on) off + f.key else off - f.key) }, { Text(tx("maps_show_${f.key}")) },
                leadingIcon = if (on) ({ Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }) else null,
                elevation = FilterChipDefaults.filterChipElevation(elevation = 3.dp),
                colors = FilterChipDefaults.filterChipColors(containerColor = scheme.surfaceContainerHigh, selectedContainerColor = scheme.secondaryContainer),
            )
        }
    }
}
