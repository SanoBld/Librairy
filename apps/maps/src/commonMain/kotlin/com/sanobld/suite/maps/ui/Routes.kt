package com.sanobld.suite.maps.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TripOrigin
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.arrivalText
import com.sanobld.suite.maps.co2Text
import com.sanobld.suite.maps.data.Leg
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.durationText
import com.sanobld.suite.maps.nav.Problem
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.theme.m3Clickable
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** "14:05" from an instant written in ISO 8601. */
internal fun clock(iso: String): String = runCatching {
    val t = Instant.parse(iso).toLocalDateTime(TimeZone.currentSystemDefault())
    "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}.getOrDefault("")

/** The way to travel, above the routes: four equal buttons, all in sight. */
@Composable
internal fun TravelChoice(travel: Travel, onTravel: (Travel) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(6.dp)) {
        for (t in Travel.entries) {
            val on = t == travel
            Surface(
                Modifier.weight(1f).m3Clickable({ if (!on) onTravel(t) }, shape = RoundedCornerShape(14.dp)),
                shape = RoundedCornerShape(14.dp), color = if (on) scheme.primary else scheme.surfaceContainerHigh,
                contentColor = if (on) scheme.onPrimary else scheme.onSurface,
            ) {
                Column(Modifier.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(t.icon(), null, Modifier.size(20.dp))
                    Text(tx("maps_by_${t.key}"), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun RoutesContent(
    trip: Trip.Planning,
    travel: Travel,
    units: String,
    onChoose: (Int) -> Unit,
    onStop: () -> Unit,
    onFrom: () -> Unit,
    onSwap: () -> Unit,
    onRemoveStop: (Int) -> Unit,
    onRetry: () -> Unit,
    onStart: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Group {
        PointRow(Icons.Rounded.TripOrigin, trip.from?.name ?: tx("maps_my_position"), onFrom) {
            if (trip.from != null) RoundButton(Icons.Rounded.SwapVert, tx("maps_swap"), onClick = onSwap)
        }
        trip.via.forEachIndexed { i, stop ->
            PointRow(Icons.Rounded.Route, stop.name, {}) { RoundButton(Icons.Rounded.Close, tx("maps_remove_stop")) { onRemoveStop(i) } }
        }
        if (travel != Travel.Transit) PointRow(Icons.Rounded.Add, tx("maps_add_stop"), onStop) {}
    }
    when {
        trip.busy -> Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp)) }
        trip.problem != null -> {
            Note(tx(when (trip.problem) { Problem.NoPosition -> "maps_no_position"; Problem.NoRoute -> "maps_no_route"; Problem.Offline -> "maps_offline" }))
            if (trip.problem == Problem.NoPosition) M3LabelButton(tx("maps_choose_start"), onFrom, expand = true)
            else M3LabelButton(tx("maps_retry"), onRetry, expand = true)
        }
        else -> {
            trip.routes.forEachIndexed { i, r ->
                val on = i == trip.chosen
                Surface(
                    Modifier.padding(top = 8.dp).m3Clickable({ onChoose(i) }, shape = RoundedCornerShape(18.dp), bounce = false),
                    shape = RoundedCornerShape(18.dp), color = if (on) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh,
                    border = if (on) BorderStroke(2.dp, scheme.primary) else null,
                ) {
                    if (r.legs.isNotEmpty()) TransitRoute(r, on) else RoadRoute(r, travel, units, on) { onStart(false) }
                }
            }
            val best = trip.routes.getOrNull(trip.chosen)
            if (travel == Travel.Car && best != null && best.metres < 1500) Text(tx("maps_walk_instead"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = scheme.tertiary)
            if (travel == Travel.Transit) Text(tx("maps_transit_credit"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            else if (best != null) {
                M3LabelButton(tx("maps_simulate"), { onStart(true) }, Modifier.padding(top = 8.dp), icon = Icons.Rounded.PlayArrow, kind = M3ButtonKind.Tonal, expand = true)
                Steps(best, units)
            }
        }
    }
}

@Composable
private fun PointRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit, end: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().m3Clickable(onClick, shape = RoundedCornerShape(14.dp), bounce = false).padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 5.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        end()
    }
}

@Composable
private fun RoadRoute(r: Route, travel: Travel, units: String, chosen: Boolean, onStart: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(durationText(r.seconds), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(tx("maps_arrival_at", mapOf("t" to arrivalText(r.seconds))) + " · " + distanceText(r.metres, units), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            val marks = listOfNotNull(
                tx("maps_tolls").takeIf { r.tolls },
                tx("maps_highway").takeIf { r.highways },
                tx("maps_ferry").takeIf { r.ferry },
                co2Text(r.metres / 1000 * travel.co2).takeIf { travel.co2 > 0 },
            )
            if (marks.isNotEmpty()) Text(marks.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        // The green button of the chosen route starts it
        if (chosen) Surface(Modifier.m3Clickable(onStart, shape = RoundedCornerShape(18.dp)), shape = RoundedCornerShape(18.dp), color = Color(0xFF1E9E4A), contentColor = Color.White) {
            Text(tx("maps_start"), Modifier.padding(horizontal = 18.dp, vertical = 16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LineBadge(leg: Leg) {
    val color = leg.color?.let { Color(0xFF000000 or it.toLong()) } ?: MaterialTheme.colorScheme.primary
    Surface(shape = RoundedCornerShape(6.dp), color = color, contentColor = if (color.luminance() > 0.5f) Color.Black else Color.White) {
        Text(leg.line.ifEmpty { tx("maps_mode_${leg.mode.lowercase()}") }, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}

/** A trip by public transport: its lines at a glance, and every part when chosen. */
@Composable
private fun TransitRoute(r: Route, chosen: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(durationText(r.seconds), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${clock(r.legs.first().start)} → ${clock(r.legs.last().end)}", color = scheme.onSurfaceVariant)
        }
        Row(Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            for (leg in r.legs) if (leg.walk) Icon(Icons.Rounded.DirectionsWalk, tx("maps_by_walk"), Modifier.size(18.dp), tint = scheme.onSurfaceVariant) else LineBadge(leg)
        }
        if (!chosen) return@Column
        for (leg in r.legs) {
            Row(Modifier.padding(top = 10.dp)) {
                Text(clock(leg.start), Modifier.width(48.dp), style = MaterialTheme.typography.labelLarge)
                Column(Modifier.weight(1f)) {
                    if (leg.walk) Text(tx("maps_walk_to", mapOf("p" to leg.to.ifEmpty { tx("maps_arrival_point") })))
                    else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LineBadge(leg)
                            Text(leg.headsign, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        }
                        Text(leg.from, style = MaterialTheme.typography.bodyMedium)
                        Text(tx("maps_get_off", mapOf("p" to leg.to, "n" to "${leg.stops + 1}")), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    for (alert in leg.alerts.take(2)) Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, null, Modifier.size(14.dp), tint = scheme.error)
                        Text(alert, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodySmall, color = scheme.error)
                    }
                }
            }
        }
    }
}

/** Every turn of the chosen route, on demand. */
@Composable
private fun Steps(route: Route, units: String) {
    var open by remember { mutableStateOf(false) }
    M3LabelButton(tx(if (open) "maps_hide_steps" else "maps_show_steps"), { open = !open }, Modifier.padding(top = 8.dp), icon = Icons.Rounded.Directions, kind = M3ButtonKind.Tonal, expand = true)
    if (open) Group(Modifier.padding(top = 8.dp)) {
        route.steps.forEachIndexed { i, step ->
            val metres = route.along[route.steps.getOrNull(i + 1)?.at ?: route.points.lastIndex] - route.along[step.at]
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(step.turn.icon(), null, Modifier.size(24.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    Text(step.text, style = MaterialTheme.typography.bodyMedium)
                    if (metres > 0) Text(distanceText(metres, units), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
