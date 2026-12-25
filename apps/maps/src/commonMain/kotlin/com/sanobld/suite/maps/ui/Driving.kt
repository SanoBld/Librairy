package com.sanobld.suite.maps.ui

import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.components.M3PressRow
import com.sanobld.suite.maps.shareText
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.data.RoadAhead
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.EventKind
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.data.BoolPref
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.CarCrash
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.arrivalText
import com.sanobld.suite.ui.settings.rememberIs24Hours
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.Turn
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.durationText
import com.sanobld.suite.maps.map.color
import com.sanobld.suite.maps.map.icon
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.maps.speedIn
import com.sanobld.suite.maps.speedUnit
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3LabelButton

/** The next turn, big enough to read at a glance. */
@Composable
internal fun Banner(trip: Trip.Driving, units: String) {
    val scheme = MaterialTheme.colorScheme
    val p = trip.progress
    val step = p.next ?: return
    Surface(shape = RoundedCornerShape(24.dp), color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer, shadowElevation = 6.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            if (trip.rerouting) Text(tx("maps_rerouting"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            else Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 72.dp)) {
                    Icon(step.turn.icon(), null, Modifier.size(52.dp))
                    Text(distanceText(p.toNext, units), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    step.text, Modifier.weight(1f).padding(start = 16.dp), fontSize = 22.sp, lineHeight = 27.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
            val after = p.after
            if (!trip.rerouting && after != null && p.toNext < 400 && step.turn != Turn.Arrive) {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tx("maps_then"), style = MaterialTheme.typography.labelLarge)
                    Icon(after.turn.icon(), null, Modifier.padding(start = 6.dp).size(24.dp))
                }
            }
        }
    }
}

internal val DangerColor = Color(0xFFF08A00)

/** In a zone de danger, or about to enter one. Nothing says where in it, and nothing may. */
@Composable
internal fun DangerSign(trip: Trip.Driving, units: String) {
    val done = trip.progress.done
    val zone = trip.route.zones.firstOrNull { done < it.to && done > it.from - 400 } ?: return
    val inside = done >= zone.from
    Surface(Modifier.padding(bottom = 8.dp), shape = RoundedCornerShape(20.dp), color = DangerColor, contentColor = Color.Black, shadowElevation = 4.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, null)
            Column(Modifier.padding(start = 10.dp)) {
                Text(tx("maps_danger_zone"), fontWeight = FontWeight.Bold)
                Text(
                    if (inside) tx("maps_danger_left", mapOf("d" to distanceText(zone.to - done, units)))
                    else tx("maps_danger_in", mapOf("d" to distanceText(zone.from - done, units))),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** The limit of the road, and the speed of the person, red when above. */
@Composable
internal fun SpeedSign(limit: Int?, kmh: Double?, units: String) {
    if (limit == null && kmh == null) return
    val speed = kmh?.let { speedIn(it, units) }
    val max = limit?.let { speedIn(it.toDouble(), units) }
    val over = speed != null && max != null && speed > max + 3
    Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (max != null) Surface(shape = CircleShape, color = Color(0xFFD32F2F), shadowElevation = 3.dp) {
            Box(Modifier.padding(5.dp).size(46.dp).clip(CircleShape), Alignment.Center) {
                Surface(shape = CircleShape, color = Color.White, modifier = Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) { Text("$max", color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
        if (speed != null) Surface(
            shape = CircleShape,
            color = if (over) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 3.dp,
        ) {
            Column(Modifier.size(56.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text("$speed", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(speedUnit(units), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
internal fun DrivingHead(trip: Trip.Driving, units: String, onStop: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(arrivalText(trip.progress.secondsLeft, h24 = rememberIs24Hours()), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = scheme.primary)
            Text(
                durationText(trip.progress.secondsLeft) + " · " + distanceText(trip.progress.remaining, units) +
                    if (trip.simulated) " · " + tx("maps_simulation") else "",
                color = scheme.onSurfaceVariant, maxLines = 2,
            )
        }
        M3LabelButton(tx("maps_stop"), onStop, Modifier.padding(start = 8.dp), icon = Icons.Rounded.Close, kind = M3ButtonKind.Tonal, height = 52.dp)
    }
}

/**
 * Pulled up while driving: add a stop, tell when one arrives, what is ahead on the road, the turns to come
 * and what the route avoids.
 */
@Composable
internal fun DrivingContent(trip: Trip.Driving, units: String, settings: SettingsStore, onAround: (PlaceKind) -> Unit, onSearch: () -> Unit, onRedo: () -> Unit) {
    val h24 = rememberIs24Hours()
    M3PressRow(Modifier.fillMaxWidth()) {
        M3LabelButton(tx("maps_add_stop"), onSearch, Modifier.weight(1f), icon = Icons.Rounded.Search, kind = M3ButtonKind.Tonal, height = 52.dp)
        M3LabelButton(tx("maps_share_eta"), {
            shareText(tx("maps_eta_message", mapOf("t" to arrivalText(trip.progress.secondsLeft, h24 = h24), "p" to trip.to.name)))
        }, Modifier.weight(1f), icon = Icons.Rounded.Share, kind = M3ButtonKind.Tonal, height = 52.dp)
    }
    Heading(tx("maps_camera"))
    CameraChoice(settings)
    Heading(tx("maps_stop_on_way"))
    for (row in AroundKinds.take(8).chunked(4)) Row(Modifier.fillMaxWidth()) {
        for (kind in row) MarkTile(kind.icon(), kind.color(), tx("maps_kind_${kind.key}"), Modifier.weight(1f)) { onAround(kind) }
    }
    val done = trip.progress.done
    val ahead = trip.route.events.filter { it.at > done }
    if (ahead.isNotEmpty()) {
        Heading(tx("maps_on_the_way"))
        Group { for (e in ahead.take(6)) EventRow(e, e.at - done, units) }
    }
    val steps = trip.route.steps.filter { trip.route.along[it.at] > done }
    if (steps.isNotEmpty()) {
        Heading(tx("maps_next_turns"))
        Group {
            for (step in steps.take(12)) Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(step.turn.icon(), null, Modifier.size(24.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    Text(step.text, style = MaterialTheme.typography.bodyMedium)
                    Text(distanceText(trip.route.along[step.at] - done, units), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (trip.travel == Travel.Car) {
        Heading(tx("maps_avoid"))
        Group {
            @Composable
            fun toggle(icon: ImageVector, key: String, pref: BoolPref) {
                val on by settings.collectAsState(pref)
                SettingSwitchRow(icon, tx(key), on, {
                    settings.put(pref, it)
                    onRedo()
                })
            }
            toggle(Icons.Rounded.Toll, "maps_avoid_tolls", MapsPrefs.avoidTolls)
            toggle(Icons.Rounded.AltRoute, "maps_avoid_highways", MapsPrefs.avoidHighways)
        }
    }
}

private fun EventKind.icon() = when (this) {
    EventKind.Accident -> Icons.Rounded.CarCrash
    EventKind.Works -> Icons.Rounded.Construction
    EventKind.Closure -> Icons.Rounded.Block
    EventKind.Obstacle -> Icons.Rounded.ReportProblem
    EventKind.Weather -> Icons.Rounded.Thunderstorm
}

/** One event of the road: what, where, how far. */
@Composable
internal fun EventRow(ahead: RoadAhead, metres: Double, units: String) {
    val event = ahead.event
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Mark(event.kind.icon(), DangerColor, 36)
        Column(Modifier.padding(start = 12.dp)) {
            Text(listOf(tx("maps_event_${event.kind.name.lowercase()}"), event.road).filter { it.isNotEmpty() }.joinToString(" · "), fontWeight = FontWeight.Medium)
            Text(
                listOf(distanceText(metres, units), event.text).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The next event of the road, when it is near. */
@Composable
internal fun EventSign(trip: Trip.Driving, units: String) {
    val next = trip.route.events.firstOrNull { it.at - trip.progress.done in 0.0..2_000.0 } ?: return
    Surface(
        Modifier.padding(bottom = 8.dp), shape = RoundedCornerShape(20.dp), shadowElevation = 4.dp,
        color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(next.event.kind.icon(), null)
            Column(Modifier.padding(start = 10.dp)) {
                Text(tx("maps_event_${next.event.kind.name.lowercase()}"), fontWeight = FontWeight.Bold)
                Text(tx("maps_danger_in", mapOf("d" to distanceText(next.at - trip.progress.done, units))), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
