package com.sanobld.suite.maps.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.StringPref
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.arrivalText
import com.sanobld.suite.maps.co2Text
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.Nearby
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.durationText
import com.sanobld.suite.maps.keepScreenOn
import com.sanobld.suite.maps.map.Camera
import com.sanobld.suite.maps.map.Overlay
import com.sanobld.suite.maps.map.mapColors
import com.sanobld.suite.maps.nav.Problem
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.maps.nav.readPoi
import com.sanobld.suite.maps.nav.writePoi
import com.sanobld.suite.maps.rememberLocationAsk
import com.sanobld.suite.maps.speedIn
import com.sanobld.suite.maps.speedUnit
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import com.sanobld.suite.ui.navigation.SettingsButton
import com.sanobld.suite.ui.theme.LocalPageActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the search panel shows. */
private sealed interface Found {
    data object Idle : Found
    data object Busy : Found
    class Places(val list: List<Poi>) : Found
    data object Offline : Found
}

/** What a search is for. */
private enum class Picking { Destination, Stop, Start, Home, Work }

private var keptMap: Pair<com.sanobld.suite.maps.nav.Navigator, MapState>? = null

@Composable
fun MapsScreen() {
    val navigator = Maps.navigator
    val settings = navigator.settings
    val trip by navigator.trip.collectAsState()
    val fix by navigator.position.collectAsState()
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()

    val map = remember(navigator) {
        keptMap?.takeIf { it.first === navigator }?.second ?: MapState(
            navigator.lastKnown()?.let { Camera(it, 15.0) } ?: Camera(LatLon(46.6, 2.4), 5.5),
        ).also { keptMap = navigator to it }
    }

    val units by settings.collectAsState(MapsPrefs.units)
    val theme by settings.collectAsState(MapsPrefs.mapTheme)
    val buildings by settings.collectAsState(MapsPrefs.buildings)
    val voice by settings.collectAsState(MapsPrefs.voice)
    val showSpeed by settings.collectAsState(MapsPrefs.speedLimit)
    val keep by settings.collectAsState(MapsPrefs.keepScreen)
    val travelKey by settings.collectAsState(MapsPrefs.travel)
    val reminded by settings.collectAsState(MapsPrefs.reminded)
    val favorites by settings.collectAsState(MapsPrefs.favorites)
    val home by settings.collectAsState(MapsPrefs.home)
    val work by settings.collectAsState(MapsPrefs.work)
    val recent by settings.collectAsState(MapsPrefs.recent)

    var selected by remember { mutableStateOf<Poi?>(null) }
    var picking by remember { mutableStateOf<Picking?>(null) }
    var around by remember { mutableStateOf<Nearby?>(null) }
    var pendingStart by remember { mutableStateOf<Boolean?>(null) }

    val scheme = MaterialTheme.colorScheme
    val appDark = scheme.surface.luminance() < 0.5f
    val dark = when (theme) {
        "light" -> false
        "dark" -> true
        else -> appDark
    }
    val colors = remember(dark, scheme) { mapColors(dark, scheme) }

    // The position is listened to while the map is on screen
    val active = LocalPageActive.current
    var permitted by remember { mutableStateOf(navigator.located) }
    DisposableEffect(active, permitted) {
        if (active) navigator.listen()
        onDispose { if (active) navigator.release() }
    }
    val ask = rememberLocationAsk { ok ->
        permitted = ok
        if (ok) {
            navigator.restart()
            map.follow = true
        } else M3Overlay.toast(tx("maps_position_denied"))
    }

    val driving = trip as? Trip.Driving
    DisposableEffect(driving != null, keep) {
        keepScreenOn(driving != null && keep)
        onDispose { keepScreenOn(false) }
    }

    fun show(p: Poi) {
        selected = p
        picking = null
        around = null
        map.moveByHand(Camera(p.point, maxOf(map.camera.zoom, 15.0), anchorY = 0.4f))
    }

    fun go(p: Poi) {
        selected = null
        picking = null
        around = null
        navigator.plan(p)
    }

    fun chose(p: Poi) {
        when (picking) {
            Picking.Home -> settings.put(MapsPrefs.home, writePoi(p))
            Picking.Work -> settings.put(MapsPrefs.work, writePoi(p))
            Picking.Stop -> navigator.addStop(p)
            Picking.Start -> (navigator.trip.value as? Trip.Planning)?.let { navigator.plan(it.to, p, it.via) }
            else -> {
                show(p)
                return
            }
        }
        picking = null
        around = null
    }

    fun atPoint(point: LatLon) {
        picking = null
        val bare = Poi(tx("maps_pin"), "${(point.lat * 1e5).toInt() / 1e5}, ${(point.lon * 1e5).toInt() / 1e5}", point)
        selected = bare
        scope.launch {
            val named = navigator.backend.reverse(point)
            if (named != null && selected === bare) selected = named
        }
    }

    // A link from another app
    val asked by Maps.asked.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(asked) {
        val a = asked ?: return@LaunchedEffect
        Maps.asked.value = null
        if (a.point != null) {
            atPoint(a.point)
            map.moveByHand(Camera(a.point, 16.0))
        } else {
            picking = Picking.Destination
            query = a.query
        }
    }

    // The camera follows: the person while guiding, the routes while choosing
    val planning = trip as? Trip.Planning
    LaunchedEffect(planning?.routes, planning?.chosen, map.size) {
        val routes = planning?.routes?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        val wide = map.size.width > 700 * density
        Camera.fit(routes[planning.chosen.coerceIn(routes.indices)].points, map.size, density, bottom = if (wide) 0f else map.size.height * 0.5f)
            ?.let { map.moveByHand(it) }
    }
    LaunchedEffect(driving != null) { if (driving != null) map.follow = true }
    LaunchedEffect(fix, driving?.progress, map.follow) {
        if (!map.follow) return@LaunchedEffect
        if (driving != null) {
            val p = driving.progress
            val car = driving.travel == Travel.Car
            // Closer as the next turn comes, farther at high speed
            val speed = fix?.speed ?: 0.0
            val zoom = if (!car) 17.5 else if (p.toNext < 150) 17.0 else if (speed > 22) 15.0 else 16.2
            val heading = com.sanobld.suite.maps.data.bearing(driving.route.points[p.index], driving.route.points[p.index + 1])
            map.camera = Camera(p.on, zoom, heading, anchorY = 0.66f)
        } else {
            val at = fix?.point ?: return@LaunchedEffect
            if (trip is Trip.None && selected == null) map.camera = Camera(at, if (map.camera.zoom < 10) 15.0 else map.camera.zoom)
        }
    }

    PlatformBackHandler(picking != null || selected != null || planning != null || trip is Trip.Arrived) {
        when {
            picking != null -> picking = null
            selected != null -> selected = null
            else -> navigator.stop()
        }
    }

    val saved = remember(favorites, home, work) { (favorites + home + work).mapNotNull(::readPoi).map { it.point } }
    val overlay = Overlay(
        routes = driving?.let { listOf(it.route.points) } ?: planning?.routes?.map { it.points }.orEmpty(),
        chosen = if (driving != null) 0 else planning?.chosen ?: 0,
        passed = driving?.progress?.index ?: 0,
        destination = selected?.point ?: driving?.to?.point ?: planning?.to?.point,
        stops = driving?.via?.map { it.point } ?: planning?.via?.map { it.point }.orEmpty(),
        saved = saved,
        me = driving?.progress?.takeIf { it.off < 40 }?.on ?: fix?.point,
        // While guiding, the arrow points along the road when the sensor gives no direction
        heading = driving?.takeIf { (fix?.speed ?: 0.0) < 1 || fix?.heading == null }?.let {
            com.sanobld.suite.maps.data.bearing(it.route.points[it.progress.index], it.route.points[it.progress.index + 1])
        } ?: fix?.heading,
        accuracy = fix?.accuracy ?: 0f,
        arrow = driving != null,
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 700.dp
        val panel = if (wide) Modifier.width(400.dp) else Modifier.fillMaxWidth()
        MapView(
            map, navigator.tiles, colors, overlay, buildings,
            onTap = { if (selected != null) selected = null },
            onLongPress = { if (driving == null) atPoint(it) },
            modifier = Modifier.fillMaxSize(),
        )

        // Top: search, or the next instruction while guiding
        Column(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp).then(panel)) {
            when {
                driving != null -> Banner(driving, units)
                picking != null -> SearchPanel(
                    query, { query = it }, picking!!, navigator, around, { around = it }, ::chose,
                    onClose = { picking = null; around = null; query = "" },
                    saved = listOf(Icons.Rounded.Home to home, Icons.Rounded.Work to work)
                        .mapNotNull { (icon, text) -> readPoi(text)?.let { icon to it } } +
                        favorites.mapNotNull(::readPoi).map { Icons.Rounded.Star to it } +
                        recent.mapNotNull(::readPoi).map { Icons.Rounded.History to it },
                )
                planning == null -> {
                    SearchBar { query = ""; around = null; picking = Picking.Destination }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                        // Home and work: one touch to go, or to set them the first time
                        for ((icon, text, key) in listOf(Triple(Icons.Rounded.Home, home, Picking.Home), Triple(Icons.Rounded.Work, work, Picking.Work))) {
                            val place = readPoi(text)
                            MapChip(icon, tx(if (key == Picking.Home) "maps_home" else "maps_work")) {
                                if (place != null) go(place) else { query = ""; around = null; picking = key }
                            }
                        }
                        for (kind in Nearby.entries) MapChip(kind.icon(), tx("maps_near_${kind.key}")) {
                            query = ""
                            around = kind
                            picking = Picking.Destination
                        }
                    }
                }
            }
        }

        // Right side: position and zoom
        Column(Modifier.align(Alignment.CenterEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (picking == null || wide) {
                if (PlatformHasButtons) {
                    MapButton(Icons.Rounded.Add, tx("maps_zoom_in")) { map.zoom(2f, density) }
                    MapButton(Icons.Rounded.Remove, tx("maps_zoom_out")) { map.zoom(0.5f, density) }
                }
                if (navigator.canLocate && (driving == null || !map.follow)) {
                    MapButton(Icons.Rounded.MyLocation, tx(if (driving != null) "maps_recenter" else "maps_my_position")) {
                        if (!navigator.located) ask() else {
                            map.follow = true
                            if (driving == null) fix?.let { map.camera = Camera(it.point, 16.0) }
                        }
                    }
                } else if (driving != null && !map.follow) {
                    MapButton(Icons.Rounded.MyLocation, tx("maps_recenter")) { map.follow = true }
                }
            }
        }

        // Bottom: the place chosen, the routes, the guidance
        Column(Modifier.align(Alignment.BottomStart).then(panel).padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
            Text(
                "© OpenStreetMap · OpenMapTiles · OpenFreeMap",
                Modifier.padding(start = 4.dp, bottom = 4.dp).clip(RoundedCornerShape(6.dp))
                    .clickable { M3Overlay.openUrl("https://www.openstreetmap.org/copyright") }
                    .padding(horizontal = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = colors.text,
            )
            if (driving != null && showSpeed) SpeedSign(driving.route.speedAt(driving.progress.index), fix?.speed?.times(3.6), units)
            val here = selected
            val t = trip
            when {
                picking != null -> {}
                driving != null -> DrivingBar(driving, units, voice, { settings.put(MapsPrefs.voice, !voice) }, navigator::stop)
                here != null -> Sheet {
                    PlaceCard(
                        here, isKept = favorites.mapNotNull(::readPoi).any { it.point == here.point },
                        onKeep = {
                            val list = favorites.mapNotNull(::readPoi)
                            val next = if (list.any { it.point == here.point }) list.filter { it.point != here.point } else list + here
                            settings.put(MapsPrefs.favorites, next.map(::writePoi))
                        },
                        onGo = { if (planning != null && planning.to.point != here.point) { navigator.plan(here); selected = null } else go(here) },
                        onClose = { selected = null },
                    )
                }
                t is Trip.Planning -> Sheet {
                    Routes(
                        t, Travel.of(travelKey), units, navigator::travelBy, navigator::choose,
                        onStop = { query = ""; around = null; picking = Picking.Stop },
                        onFrom = { query = ""; around = null; picking = Picking.Start },
                        onRemoveStop = navigator::removeStop,
                        onRetry = navigator::replan,
                        onStart = { simulated -> if (reminded) navigator.start(simulated) else pendingStart = simulated },
                        onClose = navigator::stop,
                    )
                }
                t is Trip.Arrived -> Sheet {
                    Text(tx("maps_arrived"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(t.to.name, color = scheme.onSurfaceVariant)
                    M3LabelButton(tx("maps_done"), navigator::stop, expand = true)
                }
            }
        }

        Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp)) {
            if (wide && picking == null) Surface(shape = CircleShape, color = scheme.surfaceContainerHigh, shadowElevation = 3.dp) { SettingsButton() }
        }
    }

    pendingStart?.let { simulated ->
        AlertDialog(
            onDismissRequest = { pendingStart = null },
            title = { Text(tx("maps_drive_title")) },
            text = { Text(tx("maps_drive_text")) },
            confirmButton = {
                TextButton(onClick = {
                    pendingStart = null
                    settings.put(MapsPrefs.reminded, true)
                    navigator.start(simulated)
                }) { Text(tx("maps_understood")) }
            },
            dismissButton = { TextButton(onClick = { pendingStart = null }) { Text(tx("maps_cancel")) } },
        )
    }
}

/** Zoom buttons for those without two fingers. */
private val PlatformHasButtons get() = com.sanobld.suite.core.PlatformCaps.name == "desktop"

@Composable
private fun MapButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    SmallFloatingActionButton(onClick = onClick, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.primary) {
        Icon(icon, label)
    }
}

@Composable
private fun MapChip(icon: ImageVector, text: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 2.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SearchBar(onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 3.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(tx("maps_search"), Modifier.weight(1f).padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            SettingsButton()
        }
    }
}

@Composable
private fun SearchPanel(
    query: String,
    onQuery: (String) -> Unit,
    picking: Picking,
    navigator: com.sanobld.suite.maps.nav.Navigator,
    around: Nearby?,
    onAround: (Nearby?) -> Unit,
    onPick: (Poi) -> Unit,
    onClose: () -> Unit,
    saved: List<Pair<ImageVector, Poi>>,
) {
    var found by remember { mutableStateOf<Found>(Found.Idle) }
    LaunchedEffect(query, around) {
        val near = navigator.lastKnown()
        if (around == null && query.trim().length < 3) {
            found = Found.Idle
            return@LaunchedEffect
        }
        // One request when the typing stops, not one for each letter
        if (around == null) delay(400)
        found = Found.Busy
        found = try {
            Found.Places(
                if (around != null) near?.let { navigator.backend.nearby(around, it) }.orEmpty()
                else navigator.backend.search(query.trim(), near, LocaleManager.code.value),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Found.Offline
        }
    }
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainerHigh, shadowElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).animateContentSize()) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.ArrowBack, tx("maps_back")) }
                TextField(
                    query,
                    { onAround(null); onQuery(it) },
                    Modifier.weight(1f),
                    placeholder = {
                        Text(tx(when {
                            around != null -> "maps_near_" + around.key
                            picking == Picking.Home -> "maps_search_home"
                            picking == Picking.Work -> "maps_search_work"
                            picking == Picking.Start -> "maps_search_start"
                            else -> "maps_search"
                        }), maxLines = 1)
                    },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, tx("maps_clear")) }
            }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when (val f = found) {
                    Found.Idle -> for ((icon, p) in saved.distinctBy { it.second.point }) PlaceRow(icon, p) { onPick(p) }
                    Found.Busy -> Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
                    Found.Offline -> Note(tx("maps_offline"))
                    is Found.Places -> if (f.list.isEmpty()) Note(tx(if (around != null && navigator.lastKnown() == null) "maps_no_position" else "maps_nothing"))
                    else for (p in f.list) PlaceRow(Icons.Rounded.Place, p, navigator.lastKnown()) { onPick(p) }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

@Composable
private fun PlaceRow(icon: ImageVector, place: Poi, from: LatLon? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(place.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (place.detail.isNotEmpty()) Text(place.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (from != null) Text(
            distanceText(com.sanobld.suite.maps.data.distance(from, place.point), Maps.navigator.settings.get(MapsPrefs.units)),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Sheet(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 4.dp) {
        Column(Modifier.fillMaxWidth().animateContentSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun PlaceCard(place: Poi, isKept: Boolean, onKeep: () -> Unit, onGo: () -> Unit, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(place.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(place.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onKeep) { Icon(if (isKept) Icons.Rounded.Star else Icons.Rounded.StarBorder, tx(if (isKept) "maps_forget" else "maps_keep"), tint = MaterialTheme.colorScheme.primary) }
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, tx("maps_close")) }
    }
    M3LabelButton(tx("maps_route"), onGo, icon = Icons.Rounded.Directions, expand = true)
}

@Composable
private fun Routes(
    trip: Trip.Planning,
    travel: Travel,
    units: String,
    onTravel: (Travel) -> Unit,
    onChoose: (Int) -> Unit,
    onStop: () -> Unit,
    onFrom: () -> Unit,
    onRemoveStop: (Int) -> Unit,
    onRetry: () -> Unit,
    onStart: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(trip.to.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    tx("maps_from", mapOf("p" to (trip.from?.name ?: tx("maps_my_position")))),
                    Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onFrom),
                    color = scheme.primary, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                )
            }
            IconButton(onClick = onStop) { Icon(Icons.Rounded.Add, tx("maps_add_stop")) }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, tx("maps_close")) }
        }
        trip.via.forEachIndexed { i, stop ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Route, null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                Text(stop.name, Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { onRemoveStop(i) }) { Icon(Icons.Rounded.Close, tx("maps_remove_stop")) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            for (t in Travel.entries) M3Chip(tx("maps_by_${t.key}"), t == travel, { if (t != travel) onTravel(t) }, icon = t.icon())
        }
        when {
            trip.busy -> Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp)) }
            trip.problem != null -> {
                Text(tx(when (trip.problem) { Problem.NoPosition -> "maps_no_position"; Problem.NoRoute -> "maps_no_route"; Problem.Offline -> "maps_offline" }))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (trip.problem == Problem.NoPosition) M3LabelButton(tx("maps_choose_start"), onFrom)
                    else M3LabelButton(tx("maps_retry"), onRetry)
                }
            }
            else -> {
                trip.routes.forEachIndexed { i, r ->
                    val on = i == trip.chosen
                    Surface(onClick = { onChoose(i) }, shape = RoundedCornerShape(18.dp), color = if (on) scheme.secondaryContainer else scheme.surfaceContainerHighest) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(durationText(r.seconds), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(" · " + distanceText(r.metres, units), Modifier.weight(1f), color = scheme.onSurfaceVariant)
                                Text(tx("maps_arrival_at", mapOf("t" to arrivalText(r.seconds))), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                            }
                            val marks = listOfNotNull(
                                tx("maps_tolls").takeIf { r.tolls },
                                tx("maps_highway").takeIf { r.highways },
                                tx("maps_ferry").takeIf { r.ferry },
                                co2Text(r.metres / 1000 * travel.co2).takeIf { travel.co2 > 0 },
                            )
                            if (marks.isNotEmpty()) Text(marks.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                val best = trip.routes.getOrNull(trip.chosen)
                if (travel == Travel.Car && best != null && best.metres < 1500) Text(tx("maps_walk_instead"), style = MaterialTheme.typography.bodySmall, color = scheme.tertiary)
            }
        }
    }
    if (trip.routes.isNotEmpty() && !trip.busy) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { M3LabelButton(tx("maps_start"), { onStart(false) }, icon = Icons.Rounded.Directions, expand = true) }
        M3LabelButton(tx("maps_simulate"), { onStart(true) }, icon = Icons.Rounded.PlayArrow, kind = M3ButtonKind.Tonal)
    }
}

/** The next turn, big enough to read at a glance. */
@Composable
private fun Banner(trip: Trip.Driving, units: String) {
    val scheme = MaterialTheme.colorScheme
    val p = trip.progress
    val step = p.next ?: return
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer, shadowElevation = 4.dp) {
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
            if (!trip.rerouting && after != null && p.toNext < 400 && step.turn != com.sanobld.suite.maps.data.Turn.Arrive) {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tx("maps_then"), style = MaterialTheme.typography.labelLarge)
                    Icon(after.turn.icon(), null, Modifier.padding(start = 6.dp).size(24.dp))
                }
            }
        }
    }
}

/** The limit of the road, and the speed of the person, red when above. */
@Composable
private fun SpeedSign(limit: Int?, kmh: Double?, units: String) {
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
private fun DrivingBar(trip: Trip.Driving, units: String, voice: Boolean, onVoice: () -> Unit, onStop: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Sheet {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(arrivalText(trip.progress.secondsLeft), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = scheme.primary)
                Text(
                    durationText(trip.progress.secondsLeft) + " · " + distanceText(trip.progress.remaining, units) +
                        if (trip.simulated) " · " + tx("maps_simulation") else "",
                    color = scheme.onSurfaceVariant, maxLines = 2,
                )
            }
            IconButton(onClick = onVoice) { Icon(if (voice) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff, tx(if (voice) "maps_mute" else "maps_unmute")) }
            M3LabelButton(tx("maps_stop"), onStop, icon = Icons.Rounded.Close, kind = M3ButtonKind.Tonal, height = 56.dp)
        }
    }
}
