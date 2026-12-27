package com.sanobld.suite.maps.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.distance
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.nav.sameWay
import com.sanobld.suite.maps.nav.writtenCode
import com.sanobld.suite.maps.shareText
import com.sanobld.suite.ui.components.M3DialogButtons
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3PressRow
import com.sanobld.suite.ui.settings.SettingsNote

/** One colour per car of a convoy, none of them that of one's own route. */
internal fun carColour(n: Int) = listOf(
    Color(0xFFE8710A), Color(0xFF8E44EC), Color(0xFF00897B), Color(0xFFD81B60), Color(0xFF6D4C41), Color(0xFF7CB342), Color(0xFF039BE5),
)[n.mod(7)]

/** Driving together: open a convoy or join one, then see who is where. */
@Composable
internal fun ConvoySection(settings: SettingsStore, units: String) {
    val navigator = Maps.navigator
    val convoy = navigator.convoy
    if (!convoy.possible) return
    val state by convoy.state.collectAsState()
    val name by settings.collectAsState(MapsPrefs.convoyName)
    var joining by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    val car = tx("maps_convoy_car")
    Heading(tx("maps_convoy"))
    val now = state
    fun invite(code: String) = shareText(tx("maps_convoy_message", mapOf("code" to writtenCode(code))))
    if (now == null) {
        M3PressRow(Modifier.fillMaxWidth(), spacing = 3.dp) {
            Joined(0, 2, tx("maps_convoy_open"), Icons.Rounded.Groups, {
                convoy.start(name.ifBlank { car })
                convoy.state.value?.let { invite(it.code) }
            }, main = true)
            Joined(1, 2, tx("maps_convoy_join"), Icons.Rounded.Login, { joining = true })
        }
    } else {
        Text(writtenCode(now.code), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (now.cars.isEmpty()) Text(tx("maps_convoy_waiting"), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium)
        val here = navigator.lastKnown()
        val mine = (navigator.trip.collectAsState().value as? com.sanobld.suite.maps.nav.Trip.Driving)?.route?.points.orEmpty()
        for (other in now.cars) Row(Modifier.padding(vertical = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(carColour(other.colour)), Alignment.Center) {
                Icon(Icons.Rounded.DirectionsCar, null, Modifier.size(20.dp), Color.White)
            }
            Column {
                Text(other.name.ifEmpty { car }, style = MaterialTheme.typography.titleMedium)
                val far = other.point?.let { at -> here?.let { distanceText(distance(it, at), units) } }
                val way = when {
                    other.way.size < 2 -> null
                    remember(mine, other.way) { sameWay(mine, other.way) } -> tx("maps_convoy_same")
                    else -> tx("maps_convoy_other") + if (other.to.isNotEmpty()) " · " + other.to else ""
                }
                Text(listOfNotNull(far, way).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
        }
        val cars by settings.collectAsState(MapsPrefs.convoyCars)
        val ways by settings.collectAsState(MapsPrefs.convoyWays)
        M3PressRow(Modifier.fillMaxWidth().padding(bottom = 3.dp), spacing = 3.dp) {
            Joined(0, 2, tx("maps_convoy_cars"), Icons.Rounded.DirectionsCar, { settings.put(MapsPrefs.convoyCars, !cars) }, main = cars)
            Joined(1, 2, tx("maps_convoy_ways"), Icons.Rounded.AltRoute, { settings.put(MapsPrefs.convoyWays, !ways) }, main = ways)
        }
        M3PressRow(Modifier.fillMaxWidth(), spacing = 3.dp) {
            Joined(0, 2, tx("maps_convoy_invite"), Icons.Rounded.Share, { invite(now.code) })
            Joined(1, 2, tx("maps_convoy_leave"), Icons.Rounded.Close, convoy::leave)
        }
    }
    SettingsNote(Icons.Rounded.Info, tx("maps_convoy_note"), Modifier.padding(top = 8.dp), tone = 1)

    if (joining) {
        var mineName by remember { mutableStateOf(name) }
        AlertDialog(
            onDismissRequest = { joining = false },
            title = { Text(tx("maps_convoy_join")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(typed, { typed = it.take(9) }, label = { Text(tx("maps_convoy_code")) }, singleLine = true)
                    OutlinedTextField(mineName, { mineName = it.take(16) }, label = { Text(tx("maps_convoy_name")) }, singleLine = true)
                }
            },
            confirmButton = {
                M3DialogButtons(
                    dismissLabel = tx("maps_cancel"),
                    onDismiss = { joining = false },
                    confirmLabel = tx("maps_convoy_join"),
                    onConfirm = {
                        settings.put(MapsPrefs.convoyName, mineName.trim())
                        if (convoy.join(typed, mineName.trim().ifEmpty { car })) {
                            joining = false
                            typed = ""
                        }
                    },
                )
            },
        )
    }
}
