package com.sanobld.suite.maps.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.data.StringPref
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.map.LineColors
import com.sanobld.suite.maps.map.lineColor
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3MorphSurface

/** The colour of the route or of the position: round swatches, the chosen one turns into a soft square. */
@Composable
internal fun ColorChoice(settings: SettingsStore, title: String, pref: StringPref) {
    val chosen by settings.collectAsState(pref)
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tx(title), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            for (key in LineColors) {
                val on = key == chosen
                val color by animateColorAsState(lineColor(key, dark, scheme))
                M3MorphSurface(
                    rest = M3Corners.all(if (on) 14.dp else 22.dp), pressed = M3Corners.all(8.dp), color = color,
                    modifier = Modifier.size(44.dp), pressedScale = 0.85f, onClick = { settings.put(pref, key) },
                ) {
                    if (on) Icon(Icons.Rounded.Check, tx("maps_color_$key"), tint = if (color.luminance() > 0.45f) Color.Black else Color.White)
                    else Icon(Icons.Rounded.Check, tx("maps_color_$key"), tint = Color.Transparent)
                }
            }
        }
    }
}

/** How the camera guides: framing each turn, or staying behind the car. */
@Composable
internal fun CameraChoice(settings: SettingsStore) {
    val chosen by settings.collectAsState(MapsPrefs.camera)
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        for (key in listOf("smart", "classic")) M3Chip(tx("maps_camera_$key"), chosen == key, { settings.put(MapsPrefs.camera, key) })
    }
}
