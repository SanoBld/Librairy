@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.sanobld.suite.maps.ui

import com.sanobld.suite.data.collectAsState
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.Canvas
import com.sanobld.suite.maps.data.kcal
import com.sanobld.suite.maps.data.Climb
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.data.SettingsStore
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.height
import com.sanobld.suite.ui.components.M3MorphSurface
import com.sanobld.suite.ui.components.M3Corners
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
import com.sanobld.suite.ui.theme.CookieShape
import androidx.compose.material.icons.rounded.Place
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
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
import com.sanobld.suite.maps.data.Weather
import com.sanobld.suite.ui.components.M3PressRow
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.LoadingIndicator
import com.sanobld.suite.maps.arrivalText
import com.sanobld.suite.maps.hourText
import com.sanobld.suite.ui.settings.rememberIs24Hours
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
internal fun clock(iso: String, h24: Boolean): String = runCatching {
    val t = Instant.parse(iso).toLocalDateTime(TimeZone.currentSystemDefault())
    hourText(t.hour, t.minute, h24)
}.getOrDefault("")

/** The way to travel, above the routes: connected buttons, the chosen one grows and says its name. */
@Composable
internal fun TravelChoice(travel: Travel, onTravel: (Travel) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    M3PressRow(Modifier.fillMaxWidth().padding(top = 8.dp), spacing = 4.dp) {
        Travel.entries.forEachIndexed { i, t ->
            val on = t == travel
            val name = tx("maps_by_${t.key}")
            val weight by animateFloatAsState(if (on) 2.2f else 1f, spring(dampingRatio = 0.7f, stiffness = 500f))
            M3MorphSurface(
                rest = if (on) M3Corners.all(24.dp) else joined(i, Travel.entries.size).first,
                pressed = joined(i, Travel.entries.size).second, color = if (on) scheme.primary else scheme.secondaryContainer,
                modifier = Modifier.weight(weight).height(48.dp), onClick = { if (!on) onTravel(t) },
            ) {
                val ink = if (on) scheme.onPrimary else scheme.onSecondaryContainer
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(t.icon(), name, Modifier.size(22.dp), tint = ink)
                    if (on) Text(name, Modifier.padding(start = 8.dp), color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Under the routes, always in sight: go. */
@Composable
internal fun StartBar(onStart: () -> Unit, /** Trial builds only. */ onTest: (() -> Unit)? = null) {
    M3PressRow(Modifier.fillMaxWidth(), spacing = 3.dp) {
        val n = if (onTest != null) 2 else 1
        Joined(0, n, tx("maps_start"), Icons.Rounded.Navigation, onStart, main = true, height = 60.dp)
        if (onTest != null) Joined(1, n, tx("maps_test_drive"), Icons.Rounded.PlayArrow, onTest, height = 60.dp)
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
    /** The sky at the destination when arriving. */
    weather: Weather? = null,
    /** The relief of the chosen way, on foot or by bike. */
    climb: Climb? = null,
    /** What stands under the routes: saving the trip, the stops of a long one. */
    extra: @Composable (Route) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Group {
        Waypoint(0, trip.from?.name ?: tx("maps_my_position"), first = true, onClick = onFrom) {
            if (trip.from != null) RoundButton(Icons.Rounded.SwapVert, tx("maps_swap"), onClick = onSwap)
        }
        trip.via.forEachIndexed { i, stop ->
            Waypoint(i + 1, stop.name) { RoundButton(Icons.Rounded.Close, tx("maps_remove_stop")) { onRemoveStop(i) } }
        }
        Waypoint(-1, trip.to.name, last = true) {}
    }
    if (travel != Travel.Transit) M3LabelButton(tx("maps_add_stop"), onStop, Modifier.padding(top = 8.dp), icon = Icons.Rounded.Add, kind = M3ButtonKind.Tonal, height = 44.dp)
    when {
        trip.busy -> Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { LoadingIndicator(Modifier.size(48.dp)) }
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
                    if (r.legs.isNotEmpty()) TransitRoute(r, on) else RoadRoute(r, travel, units)
                }
            }
            val best = trip.routes.getOrNull(trip.chosen)
            if (travel == Travel.Car && best != null && best.metres < 1500) Text(tx("maps_walk_instead"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = scheme.tertiary)
            if (travel == Travel.Transit) Text(tx("maps_transit_credit"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            else if (best != null) {
                extra(best)
                if (climb != null) ClimbCard(climb, travel, best.seconds)
                if (weather != null) Group(Modifier.padding(top = 8.dp)) { WeatherRow(weather, tx("maps_weather_arrival")) }
                if (best.events.isNotEmpty()) Group(Modifier.padding(top = 8.dp)) { for (e in best.events.take(5)) EventRow(e, e.at, units) }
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
private fun RoadRoute(r: Route, travel: Travel, units: String) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (r.usual) Text(tx("maps_usual_route"), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        Text(durationText(r.expected), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(tx("maps_arrival_at", mapOf("t" to arrivalText(r.expected, h24 = rememberIs24Hours()))) + " · " + distanceText(r.metres, units), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        val marks = listOfNotNull(
            tx("maps_tolls").takeIf { r.tolls },
            tx("maps_highway").takeIf { r.highways },
            tx("maps_ferry").takeIf { r.ferry },
            co2Text(r.metres / 1000 * travel.co2).takeIf { travel.co2 > 0 },
        )
        if (marks.isNotEmpty()) Text(marks.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        if (r.events.isNotEmpty()) Text(
            r.events.groupBy { it.event.kind }.entries.joinToString(" · ") { "${it.value.size} × " + tx("maps_event_${it.key.name.lowercase()}") },
            Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = scheme.tertiary,
        )
        if (r.zones.isNotEmpty()) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, null, Modifier.size(16.dp), tint = DangerColor)
            Text(
                tx("maps_danger_count", mapOf("n" to "${r.zones.size}", "d" to distanceText(r.zones.sumOf { it.to - it.from }, units))),
                Modifier.padding(start = 6.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
            )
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
    val h24 = rememberIs24Hours()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(durationText(r.expected), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${clock(r.legs.first().start, h24)} → ${clock(r.legs.last().end, h24)}", color = scheme.onSurfaceVariant)
        }
        Row(Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            for (leg in r.legs) if (leg.walk) Icon(Icons.Rounded.DirectionsWalk, tx("maps_by_walk"), Modifier.size(18.dp), tint = scheme.onSurfaceVariant) else LineBadge(leg)
        }
        if (!chosen) return@Column
        for (leg in r.legs) {
            Row(Modifier.padding(top = 10.dp)) {
                Text(clock(leg.start, h24), Modifier.width(48.dp), style = MaterialTheme.typography.labelLarge)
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
                Icon(step.picture(route), null, Modifier.size(28.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    Text(step.text, style = MaterialTheme.typography.bodyMedium)
                    if (metres > 0) Text(distanceText(metres, units), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** One point of the trip on its line: a ring to leave from, a numbered wavy mark for each stop, a pin to arrive. */
@Composable
private fun Waypoint(number: Int, name: String, first: Boolean = false, last: Boolean = false, onClick: (() -> Unit)? = null, end: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.m3Clickable(onClick, shape = RoundedCornerShape(14.dp), bounce = false) else Modifier)
            .height(52.dp).padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp).fillMaxHeight(), Alignment.Center) {
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).width(3.dp).background(if (first) Color.Transparent else scheme.outlineVariant))
                Box(Modifier.weight(1f).width(3.dp).background(if (last) Color.Transparent else scheme.outlineVariant))
            }
            when {
                first -> Box(Modifier.size(16.dp).border(4.dp, scheme.primary, CircleShape).background(scheme.surface, CircleShape))
                last -> Icon(Icons.Rounded.Place, null, Modifier.size(26.dp), tint = scheme.error)
                else -> Box(Modifier.size(24.dp).background(scheme.tertiaryContainer, remember { CookieShape(lobes = 9, amplitude = 0.07f) }), Alignment.Center) {
                    Text("$number", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = scheme.onTertiaryContainer)
                }
            }
        }
        Text(name, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
        end()
    }
}

/** What a walker or a cyclist may ask of the way. */
@Composable
internal fun RouteOptions(settings: SettingsStore, travel: Travel, onChanged: () -> Unit) {
    val options = when (travel) {
        Travel.Bike -> listOf("maps_bike_calm" to MapsPrefs.bikeCalm, "maps_bike_flat" to MapsPrefs.bikeFlat)
        Travel.Walk -> listOf("maps_walk_no_stairs" to MapsPrefs.walkNoStairs)
        else -> return
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((key, pref) in options) {
            val on by settings.collectAsState(pref)
            FilterChip(on, { settings.put(pref, !on); onChanged() }, { Text(tx(key)) }, leadingIcon = if (on) ({ Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }) else null)
        }
    }
}

/** The relief of the chosen way: its profile, what goes up and down, and the effort. */
@Composable
internal fun ClimbCard(climb: Climb, travel: Travel, seconds: Double) {
    val scheme = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(18.dp), color = scheme.surfaceContainerHigh) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("↗ ${climb.up} m   ↘ ${climb.down} m   ≈ ${kcal(travel, seconds, climb.up)} kcal", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val line = scheme.primary
            Canvas(Modifier.fillMaxWidth().height(44.dp).padding(top = 6.dp)) {
                val low = climb.heights.min()
                // A nearly flat way is not drawn as mountains
                val span = maxOf(30.0, climb.heights.max() - low)
                val path = Path()
                climb.heights.forEachIndexed { i, h ->
                    val x = size.width * i / (climb.heights.size - 1).coerceAtLeast(1)
                    val y = size.height - (size.height * (h - low) / span).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                val under = Path().apply {
                    addPath(path)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(under, line.copy(alpha = 0.18f))
                drawPath(path, line, style = Stroke(2.dp.toPx()))
            }
        }
    }
}
