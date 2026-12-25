package com.sanobld.suite.maps.ui

import androidx.compose.material.icons.rounded.Traffic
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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

/** The next turn, big enough to read at a glance. A new instruction slides in from below, the old one leaves upwards. */
@Composable
internal fun Banner(trip: Trip.Driving, units: String) {
    val scheme = MaterialTheme.colorScheme
    val p = trip.progress
    val step = p.next ?: return
    Surface(
        Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f)),
        shape = RoundedCornerShape(28.dp), color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer, shadowElevation = 6.dp,
    ) {
        AnimatedContent(
            step to trip.rerouting,
            contentKey = { (s, rerouting) -> if (rerouting) "rerouting" else "${s.at}:${s.text}" },
            transitionSpec = {
                (slideInVertically(spring(dampingRatio = 0.75f, stiffness = 380f)) { it / 2 } + fadeIn(tween(220, delayMillis = 60)))
                    .togetherWith(slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(120)))
            },
        ) { (shown, rerouting) ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (rerouting) Text(tx("maps_rerouting"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 64.dp)) {
                        // The arrow grows a little as the turn comes
                        val near by animateFloatAsState(if (p.toNext < 80) 1.15f else 1f, spring(dampingRatio = 0.45f, stiffness = 300f))
                        Icon(shown.turn.icon(), null, Modifier.size(40.dp).graphicsLayer { scaleX = near; scaleY = near })
                        Text(distanceText(p.toNext, units), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(shown.text, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        val after = p.after
                        AnimatedVisibility(after != null && p.toNext < 400 && shown.turn != Turn.Arrive) {
                            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tx("maps_then"), style = MaterialTheme.typography.labelMedium)
                                if (after != null) Icon(after.turn.icon(), null, Modifier.padding(start = 6.dp).size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Comes in from the side and leaves the same way, keeping what it showed while it goes. */
@Composable
private fun <T : Any> Passing(value: T?, content: @Composable (T) -> Unit) {
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    AnimatedVisibility(
        value != null,
        enter = slideInHorizontally(spring(dampingRatio = 0.6f, stiffness = 400f)) { -it } + fadeIn() + scaleIn(initialScale = 0.8f) + expandVertically(),
        exit = slideOutHorizontally(tween(220)) { -it } + fadeOut() + shrinkVertically(),
    ) { last?.let { content(it) } }
}

internal val DangerColor = Color(0xFFF08A00)

/** In a zone de danger, or about to enter one. Nothing says where in it, and nothing may. */
@Composable
internal fun DangerSign(trip: Trip.Driving, units: String) {
    val done = trip.progress.done
    Passing(trip.route.zones.firstOrNull { done < it.to && done > it.from - 400 }) { zone ->
        val inside = done >= zone.from
        val through by animateFloatAsState(((done - zone.from) / (zone.to - zone.from)).toFloat().coerceIn(0f, 1f), tween(1000, easing = LinearEasing))
        // The sign knocks once on entering
        val knock = remember { Animatable(1f) }
        LaunchedEffect(inside) {
            if (!inside) return@LaunchedEffect
            knock.animateTo(1.14f, tween(140))
            knock.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 300f))
        }
        Surface(
            Modifier.padding(bottom = 8.dp).graphicsLayer {
                scaleX = knock.value
                scaleY = knock.value
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
            shape = RoundedCornerShape(22.dp), color = DangerColor, contentColor = Color.Black, shadowElevation = 4.dp,
        ) {
            Column(Modifier.width(220.dp).padding(horizontal = 12.dp, vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, null, Modifier.size(22.dp))
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(tx("maps_danger_zone") + " · " + distanceText(zone.to - zone.from, units), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (inside) tx("maps_danger_left", mapOf("d" to distanceText(zone.to - done, units)))
                            else tx("maps_danger_in", mapOf("d" to distanceText(zone.from - done, units))),
                            style = MaterialTheme.typography.labelMedium, maxLines = 1,
                        )
                    }
                }
                if (inside) Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0x40000000))) {
                    Box(Modifier.fillMaxWidth(through).height(4.dp).clip(CircleShape).background(Color.Black))
                }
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
        // A new limit pops in; going over it makes the sign beat three times
        val beat = remember { Animatable(1f) }
        LaunchedEffect(max) {
            beat.snapTo(0.6f)
            beat.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 350f))
        }
        LaunchedEffect(over) {
            if (over) repeat(3) {
                beat.animateTo(1.18f, tween(160))
                beat.animateTo(1f, tween(220))
            }
        }
        if (max != null) Surface(
            Modifier.graphicsLayer {
                scaleX = beat.value
                scaleY = beat.value
            },
            shape = CircleShape, color = Color(0xFFD32F2F), shadowElevation = 3.dp,
        ) {
            Box(Modifier.padding(6.dp).size(48.dp).clip(CircleShape).background(Color.White), Alignment.Center) {
                Rolling(max) { Text("$it", color = Color.Black, fontSize = 21.sp, fontWeight = FontWeight.Bold) }
            }
        }
        if (speed != null) {
            val scheme = MaterialTheme.colorScheme
            val color by animateColorAsState(if (over) scheme.error else scheme.surfaceContainerHigh, tween(300))
            val ink by animateColorAsState(if (over) scheme.onError else scheme.onSurface, tween(300))
            val corner by animateDpAsState(if (over) 18.dp else 30.dp, spring(dampingRatio = 0.6f, stiffness = 500f))
            Surface(shape = RoundedCornerShape(corner), color = color, contentColor = ink, shadowElevation = 3.dp) {
                Column(Modifier.size(60.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    Rolling(speed) { Text("$it", fontSize = 21.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold) }
                    Text(speedUnit(units), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** A number that rolls up when it grows and down when it falls. */
@Composable
private fun Rolling(value: Int, content: @Composable (Int) -> Unit) {
    AnimatedContent(
        value,
        transitionSpec = {
            val way = if (targetState > initialState) 1 else -1
            (slideInVertically(tween(220)) { it / 2 * way } + fadeIn(tween(220)))
                .togetherWith(slideOutVertically(tween(220)) { -it / 2 * way } + fadeOut(tween(140)))
                .using(SizeTransform(clip = false))
        },
    ) { content(it) }
}

@Composable
internal fun DrivingHead(trip: Trip.Driving, units: String, onStop: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(arrivalText(trip.progress.secondsLeft, h24 = rememberIs24Hours()), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = scheme.primary)
            Text(
                durationText(trip.progress.secondsLeft) + " · " + distanceText(trip.progress.remaining, units) +
                    if (trip.simulated) " · " + tx("maps_simulation") else "",
                color = scheme.onSurfaceVariant, maxLines = 2,
            )
        }
        M3LabelButton(tx("maps_stop"), onStop, Modifier.padding(start = 8.dp), icon = Icons.Rounded.Close, kind = M3ButtonKind.Tonal, height = 48.dp)
    }
}

/**
 * Pulled up while driving: add a stop, tell when one arrives, what is ahead on the road, the turns to come
 * and what the route avoids.
 */
@Composable
internal fun DrivingContent(trip: Trip.Driving, units: String, settings: SettingsStore, onAround: (PlaceKind) -> Unit, onSearch: () -> Unit, onRedo: () -> Unit) {
    val h24 = rememberIs24Hours()
    M3PressRow(Modifier.fillMaxWidth(), spacing = 3.dp) {
        Joined(0, 2, tx("maps_add_stop"), Icons.Rounded.Search, onSearch)
        Joined(1, 2, tx("maps_share_eta"), Icons.Rounded.Share, {
            shareText(tx("maps_eta_message", mapOf("t" to arrivalText(trip.progress.secondsLeft, h24 = h24), "p" to trip.to.name)))
        })
    }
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

internal fun EventKind.icon() = when (this) {
    EventKind.Jam -> Icons.Rounded.Traffic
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
    Passing(trip.route.events.firstOrNull { it.at - trip.progress.done in 0.0..2_000.0 }) { next ->
        Surface(
            Modifier.padding(bottom = 8.dp), shape = RoundedCornerShape(22.dp), shadowElevation = 4.dp,
            color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(next.event.kind.icon(), null, Modifier.size(22.dp))
                Column(Modifier.padding(start = 10.dp)) {
                    Text(
                        tx("maps_event_${next.event.kind.name.lowercase()}") + if (next.event.delay >= 60) " · +" + durationText(next.event.delay.toDouble()) else "",
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    )
                    Text(tx("maps_danger_in", mapOf("d" to distanceText((next.at - trip.progress.done).coerceAtLeast(0.0), units))), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** A way round a jam or a closed road, while there is still time to take it. */
@Composable
internal fun FasterCard(trip: Trip.Driving, onTake: () -> Unit, onRefuse: () -> Unit) {
    Passing(trip.faster) { faster ->
        Surface(
            Modifier.padding(bottom = 8.dp).widthIn(max = 300.dp), shape = RoundedCornerShape(22.dp), shadowElevation = 6.dp,
            color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    if (faster.closed) tx("maps_faster_closed") else tx("maps_faster", mapOf("t" to durationText(faster.saved))),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                )
                M3PressRow(Modifier.fillMaxWidth().padding(top = 8.dp), spacing = 3.dp) {
                    Joined(0, 2, tx("maps_take"), Icons.Rounded.AltRoute, onTake, main = true)
                    Joined(1, 2, tx("maps_keep"), Icons.Rounded.Close, onRefuse)
                }
            }
        }
    }
}

/** Coming to the end of a trip by car: the car parks of the destination are one touch away. */
@Composable
internal fun ParkingOffer(trip: Trip.Driving, enabled: Boolean, onSee: () -> Unit) {
    var refused by remember(trip.to) { mutableStateOf(false) }
    val near = enabled && !refused && trip.travel == Travel.Car && trip.progress.remaining < 700 && trip.progress.done > 200
    Passing(trip.to.takeIf { near }) {
        M3PressRow(Modifier.padding(bottom = 8.dp).width(300.dp), spacing = 3.dp) {
            Joined(0, 2, tx("maps_parking_near"), Icons.Rounded.LocalParking, onSee, main = true)
            Joined(1, 2, tx("maps_close"), Icons.Rounded.Close, { refused = true }, width = 56.dp)
        }
    }
}
