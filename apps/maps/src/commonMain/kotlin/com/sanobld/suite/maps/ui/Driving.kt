package com.sanobld.suite.maps.ui

import com.sanobld.suite.maps.data.laneArrow
import com.sanobld.suite.maps.data.Lane
import com.sanobld.suite.maps.data.Zone
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import kotlinx.coroutines.delay
import com.sanobld.suite.ui.theme.m3Clickable
import androidx.compose.material.icons.rounded.Pause
import com.sanobld.suite.maps.nowPlaying
import com.sanobld.suite.maps.askTrackAccess
import com.sanobld.suite.maps.canReadTracks
import com.sanobld.suite.maps.Track
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import com.sanobld.suite.maps.musicKey
import com.sanobld.suite.maps.data.Step
import com.sanobld.suite.maps.data.fixed
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.collectAsState
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.ui.settings.SettingsNote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ShareLocation
import com.sanobld.suite.maps.map.legEnds
import com.sanobld.suite.maps.map.legShade
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.navigation.openSettings
import com.sanobld.suite.ui.navigation.SettingsButton
import androidx.compose.material.icons.rounded.NotificationImportant
import androidx.compose.material.icons.rounded.Satellite
import androidx.compose.material.icons.rounded.Settings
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

/** What to do at the turn, in a few words: "take the 2nd exit", "turn right". */
@Composable
private fun actionText(step: Step): String = when {
    step.turn == Turn.Roundabout && step.exit > 0 -> tx("maps_take_exit", mapOf("n" to step.exit.toString()))
    else -> tx("maps_turn_${step.turn.name.lowercase()}")
}

/** The next turn, big enough to read at a glance. A new instruction slides in from below, the old one leaves upwards. */
@Composable
internal fun Banner(trip: Trip.Driving, units: String) {
    val scheme = MaterialTheme.colorScheme
    val p = trip.progress
    val step = p.next ?: return
    Surface(
        Modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f)),
        shape = RoundedCornerShape(24.dp), color = scheme.primary, contentColor = scheme.onPrimary, shadowElevation = 6.dp,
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
                        Box(Modifier.graphicsLayer { scaleX = near; scaleY = near }, Alignment.Center) {
                            Icon(shown.picture(trip.route), null, Modifier.size(52.dp))
                            // Which exit, in the middle of the roundabout
                            if (shown.turn == Turn.Roundabout && shown.exit > 0) Text("${shown.exit}", Modifier.padding(bottom = 2.dp), fontSize = 12.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        // A sentence: how far, what to do, then where to
                        if (p.toNext >= 20) Text(tx("maps_banner_in", mapOf("d" to distanceText(p.toNext, units))), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(actionText(shown), fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (shown.street.isNotEmpty() && shown.turn != Turn.Arrive) Text(shown.street, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (shown.exitNumber.isNotEmpty() || shown.toward.isNotEmpty()) Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (shown.exitNumber.isNotEmpty()) Surface(shape = RoundedCornerShape(8.dp), color = scheme.onPrimary, contentColor = scheme.primary) {
                                Text(tx("maps_exit_number", mapOf("n" to shown.exitNumber)), Modifier.padding(horizontal = 7.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            if (shown.toward.isNotEmpty()) Text(
                                shown.toward, Modifier.padding(start = if (shown.exitNumber.isNotEmpty()) 8.dp else 0.dp),
                                style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val after = p.after
                        AnimatedVisibility(after != null && p.toNext < 400 && shown.turn != Turn.Arrive) {
                            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(tx("maps_then"), style = MaterialTheme.typography.labelMedium)
                                if (after != null) Icon(after.picture(trip.route), null, Modifier.padding(start = 6.dp).size(22.dp))
                            }
                        }
                    }
                }
                if (!rerouting && shown.lanes.size > 1 && p.toNext < 800) Lanes(shown.lanes)
            }
        }
    }
}

/** The lanes of the road before the turn: the ones to be in stand out. */
@Composable
private fun Lanes(lanes: List<Lane>) {
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val on = MaterialTheme.colorScheme.onPrimary
        for (lane in lanes) {
            val good = lane.active != 0
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (good) on else Color.Transparent).padding(vertical = 4.dp), Alignment.Center) {
                Icon(laneArrow(if (good) lane.active else lane.directions).icon(), null, Modifier.size(24.dp), tint = if (good) MaterialTheme.colorScheme.primary else on.copy(alpha = 0.45f))
            }
        }
    }
}

/** The road one is on, under the arrow as on the signs. */
@Composable
internal fun StreetName(name: String) {
    AnimatedContent(name, Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) { street ->
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
        if (street.isNotEmpty()) Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 3.dp) {
            Text(street, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        }
    }
}

/** The next turn in the small window: its arrow and how far. */
@Composable
internal fun SmallBanner(trip: Trip.Driving, units: String, modifier: Modifier = Modifier) {
    val step = trip.progress.next ?: return
    Surface(modifier.padding(6.dp).fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(step.picture(trip.route), null, Modifier.size(30.dp))
            Text(distanceText(trip.progress.toNext, units), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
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

internal val DangerColor = com.sanobld.suite.maps.map.DangerTint

/** What the road says, on one line: the zone de danger and the next event side by side, as short as they can be. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoadAlerts(trip: Trip.Driving, units: String) {
    val done = trip.progress.done
    val zone = trip.route.zones.firstOrNull { done < it.to && done > it.from - 400 }
    val coming = trip.route.events.filter { it.at - done in 0.0..(if (it.event.kind.fixed) 200.0 else 2_000.0) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Passing(zone) { DangerPill(it, done, units) }
        Passing(coming.firstOrNull()) { next -> EventPill(next, done, units, short = zone != null, more = coming.size - 1) }
    }
}

/** In a zone de danger, or about to enter one. Nothing says where in it, and nothing may. */
@Composable
private fun DangerPill(zone: Zone, done: Double, units: String) {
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
        shape = CircleShape, color = DangerColor, contentColor = Color.White, shadowElevation = 4.dp,
    ) {
        // Once inside, the pill fills as the zone goes by
        Row(
            Modifier.drawBehind { if (inside) drawRect(Color(0x33000000), size = size.copy(width = size.width * through)) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Warning, tx("maps_danger_zone"), Modifier.size(20.dp))
            val d = distanceText(if (inside) zone.to - done else zone.from - done, units)
            Text(
                if (inside) tx("maps_danger_left", mapOf("d" to d)) else tx("maps_danger_zone") + " · " + d,
                Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1,
            )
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
    val scheme = MaterialTheme.colorScheme
    val color by animateColorAsState(if (over) scheme.errorContainer else scheme.surfaceContainerHigh, tween(300))
    val ink by animateColorAsState(if (over) scheme.onErrorContainer else scheme.onSurface, tween(300))
    // A new limit pops in; going over it makes its sign beat three times
    val beat = remember { Animatable(1f) }
    LaunchedEffect(max) {
        beat.snapTo(0.6f)
        beat.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 350f))
    }
    LaunchedEffect(over) {
        if (over) repeat(3) {
            beat.animateTo(1.14f, tween(160))
            beat.animateTo(1f, tween(220))
        }
    }
    // One capsule: the limit and the speed side by side, round again when only one is known
    Surface(Modifier.padding(bottom = 8.dp), shape = CircleShape, color = color, contentColor = ink, shadowElevation = 3.dp) {
        Row(Modifier.animateContentSize(spring(dampingRatio = 0.75f, stiffness = 400f)).height(62.dp).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (max != null) Box(
                Modifier.graphicsLayer {
                    scaleX = beat.value
                    scaleY = beat.value
                }.size(52.dp).clip(CircleShape).background(Color(0xFFD32F2F)).padding(5.dp).clip(CircleShape).background(Color.White),
                Alignment.Center,
            ) {
                Rolling(max) { Text("$it", color = Color.Black, fontSize = 19.sp, fontWeight = FontWeight.Bold) }
            }
            if (speed != null) Column(Modifier.widthIn(min = 52.dp).padding(horizontal = if (max != null) 6.dp else 0.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Rolling(speed) { Text("$it", fontSize = 22.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold) }
                Text(speedUnit(units), style = MaterialTheme.typography.labelSmall)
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
        RoundButton(Icons.Rounded.Close, tx("maps_stop"), onClick = onStop)
        Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(durationText(trip.progress.secondsLeft), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = scheme.primary, maxLines = 1)
            Text(
                distanceText(trip.progress.remaining, units) + " · " + arrivalText(trip.progress.secondsLeft, h24 = rememberIs24Hours()) +
                    if (trip.simulated) " · " + tx("maps_simulation") else "",
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        SettingsButton()
    }
}

/** The whole trip on one line: a stretch for each stop, in its own shade, filled as far as one has come. */
@Composable
private fun TripLine(trip: Trip.Driving) {
    val scheme = MaterialTheme.colorScheme
    val cuts = remember(trip.route.points, trip.via) { legEnds(trip.route, trip.via.map { it.point }) }
    val done by animateFloatAsState(trip.progress.done.toFloat(), tween(900, easing = LinearEasing))
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        var from = 0.0
        cuts.forEachIndexed { i, to ->
            val length = (to - from).coerceAtLeast(1.0)
            val shade = legShade(scheme.primary, i)
            val filled = ((done - from) / length).toFloat().coerceIn(0f, 1f)
            Box(Modifier.weight((length / trip.route.length.coerceAtLeast(1.0)).toFloat().coerceAtLeast(0.06f)).height(10.dp).clip(CircleShape).background(shade.copy(alpha = 0.3f))) {
                Box(Modifier.fillMaxWidth(filled).height(10.dp).clip(CircleShape).background(shade))
            }
            from = to
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        (trip.via + trip.to).forEachIndexed { i, stop ->
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(legShade(scheme.primary, i), CircleShape))
                Text(stop.name, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The trip followed live by those given its link. Said plainly to be in testing. */
@Composable
private fun LiveSection() {
    val navigator = Maps.navigator
    if (!navigator.canShareLive) return
    val sharing by navigator.sharing.collectAsState()
    Heading(tx("maps_live"))
    val now = sharing
    if (now == null) M3LabelButton(
        tx("maps_live_start"), { navigator.shareLive()?.let { shareText(tx("maps_live_message") + " " + it) } },
        icon = Icons.Rounded.ShareLocation, expand = true,
    ) else {
        Text(tx("maps_live_viewers", mapOf("n" to now.viewers.toString())), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium)
        M3PressRow(Modifier.fillMaxWidth(), spacing = 3.dp) {
            Joined(0, 2, tx("maps_live_link"), Icons.Rounded.Share, { shareText(tx("maps_live_message") + " " + now.link) }, main = true)
            Joined(1, 2, tx("maps_live_stop"), Icons.Rounded.Close, navigator::stopSharing)
        }
    }
    SettingsNote(Icons.Rounded.Info, tx("maps_live_note"), Modifier.padding(top = 8.dp), tone = 1)
}

/** What is changed often while driving, a touch away. Everything else is in the settings. */
@Composable
private fun QuickOptions(settings: SettingsStore) {
    val voice by settings.collectAsState(MapsPrefs.voice)
    val alerts by settings.collectAsState(MapsPrefs.alertsOnly)
    val mode by settings.collectAsState(MapsPrefs.mode)
    Heading(tx("maps_voice"))
    M3PressRow(Modifier.fillMaxWidth(), spacing = 3.dp) {
        val chosen = if (!voice) 2 else if (alerts) 1 else 0
        listOf(
            Triple("maps_sound_all", Icons.Rounded.VolumeUp, true to false),
            Triple("maps_sound_alerts", Icons.Rounded.NotificationImportant, true to true),
            Triple("maps_sound_off", Icons.Rounded.VolumeOff, false to false),
        ).forEachIndexed { i, (key, icon, value) ->
            Joined(i, 3, tx(key), icon, {
                settings.put(MapsPrefs.voice, value.first)
                settings.put(MapsPrefs.alertsOnly, value.second)
            }, main = chosen == i)
        }
    }
    val warn by settings.collectAsState(MapsPrefs.speedWarn)
    Heading(tx("maps_speed_alert"))
    M3PressRow(Modifier.fillMaxWidth(), spacing = 3.dp) {
        listOf("voice" to Icons.Rounded.VolumeUp, "sound" to Icons.Rounded.MusicNote, "off" to Icons.Rounded.VolumeOff).forEachIndexed { i, (key, icon) ->
            Joined(i, 3, tx("maps_warn_$key"), icon, { settings.put(MapsPrefs.speedWarn, key) }, main = warn == key)
        }
    }
    Group {
        SettingSwitchRow(Icons.Rounded.Satellite, tx("maps_mode_map_satellite"), mode == "satellite", {
            settings.put(MapsPrefs.mode, if (it) "satellite" else "standard")
        })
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
    TripLine(trip)
    Heading(tx("maps_stop_on_way"))
    // What helps on this kind of trip; by car the parking comes first when the end is near
    val kinds = when {
        trip.travel == Travel.Bike -> listOf(PlaceKind.BikeShare, PlaceKind.Toilets, PlaceKind.Cafe, PlaceKind.Bakery)
        trip.travel == Travel.Walk -> listOf(PlaceKind.Toilets, PlaceKind.Cafe, PlaceKind.Pharmacy, PlaceKind.BikeShare)
        trip.progress.remaining < 3_000 -> listOf(PlaceKind.Parking) + (AroundKinds.take(8) - PlaceKind.Parking)
        else -> AroundKinds.take(8)
    }
    for (row in kinds.chunked(4)) Row(Modifier.fillMaxWidth()) {
        for (kind in row) MarkTile(kind.icon(), kind.color(), tx("maps_kind_${kind.key}"), Modifier.weight(1f)) { onAround(kind) }
    }
    // What is shared comes after the stops
    LiveSection()
    ConvoySection(settings, units)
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
                Icon(step.picture(trip.route), null, Modifier.size(28.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    Text(step.text, style = MaterialTheme.typography.bodyMedium)
                    Text(distanceText(trip.route.along[step.at] - done, units), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    QuickOptions(settings)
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
    val nav = currentNav()
    M3LabelButton(tx("maps_all_settings"), { nav.openSettings() }, Modifier.padding(top = 12.dp), icon = Icons.Rounded.Settings, kind = M3ButtonKind.Tonal, expand = true)
}

internal fun EventKind.icon() = when (this) {
    EventKind.Jam -> Icons.Rounded.Traffic
    EventKind.Bump -> BumpIcon
    EventKind.Crossing -> Icons.Rounded.Train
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

/** The next event of the road: named when it is alone, only its sign and distance next to a zone. */
@Composable
private fun EventPill(next: RoadAhead, done: Double, units: String, short: Boolean, more: Int) {
    Surface(
        Modifier.padding(bottom = 8.dp), shape = CircleShape, shadowElevation = 4.dp,
        color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val name = tx("maps_event_${next.event.kind.name.lowercase()}")
            Icon(next.event.kind.icon(), name, Modifier.size(20.dp))
            val parts = listOfNotNull(
                name.takeUnless { short },
                distanceText((next.at - done).coerceAtLeast(0.0), units),
                if (next.event.delay >= 60) "+" + durationText(next.event.delay.toDouble()) else null,
            )
            Text(
                parts.joinToString(" · ") + if (more > 0) "  +$more" else "",
                Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1,
            )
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
        M3PressRow(Modifier.padding(bottom = 8.dp).width(184.dp), spacing = 3.dp) {
            Joined(0, 2, tx("maps_park_short"), Icons.Rounded.LocalParking, onSee, main = true)
            Joined(1, 2, tx("maps_close"), Icons.Rounded.Close, { refused = true }, width = 48.dp)
        }
    }
}

/** The music of the phone, without leaving the road of the eyes: the three buttons, and under them what plays. */
@Composable
internal fun MusicPill() {
    var track by remember { mutableStateOf<Track?>(null) }
    var allowed by remember { mutableStateOf(canReadTracks()) }
    LaunchedEffect(Unit) {
        while (true) {
            allowed = canReadTracks()
            track = if (allowed) nowPlaying() else null
            delay(1_500)
        }
    }
    Column(Modifier.padding(bottom = 8.dp).width(168.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        M3PressRow(Modifier.fillMaxWidth(), spacing = 3.dp) {
            Joined(0, 3, tx("maps_music_previous"), Icons.Rounded.SkipPrevious, { musicKey(0) }, width = 56.dp)
            Joined(1, 3, tx("maps_music_play"), if (track?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, { musicKey(1) }, main = false, width = 56.dp, art = track?.art)
            Joined(2, 3, tx("maps_music_next"), Icons.Rounded.SkipNext, { musicKey(2) }, width = 56.dp)
        }
        val playing = track
        if (playing != null || !allowed) Surface(
            if (allowed) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().m3Clickable({ askTrackAccess() }, shape = RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 3.dp,
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(playing?.title ?: tx("maps_music_allow"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
