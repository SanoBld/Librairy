package com.sanobld.suite.maps.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.data.Fuel
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.data.bearing
import com.sanobld.suite.maps.data.distance
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.keepScreenOn
import com.sanobld.suite.maps.map.Camera
import com.sanobld.suite.maps.map.MapMode
import com.sanobld.suite.maps.map.Overlay
import com.sanobld.suite.maps.map.mapColors
import com.sanobld.suite.maps.nav.Navigator
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.maps.nav.readPoi
import com.sanobld.suite.maps.nav.writePoi
import com.sanobld.suite.maps.rememberLocationAsk
import com.sanobld.suite.ui.components.M3Chip
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** What the panel shows. */
private enum class Panel { Home, Search, Around, Place, Layers, Routes, Driving, Arrived }

private var keptMap: Pair<Navigator, MapState>? = null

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
    val mode by settings.collectAsState(MapsPrefs.mode)
    val buildings by settings.collectAsState(MapsPrefs.buildings)
    val marks by settings.collectAsState(MapsPrefs.marks)
    val voice by settings.collectAsState(MapsPrefs.voice)
    val showSpeed by settings.collectAsState(MapsPrefs.speedLimit)
    val keep by settings.collectAsState(MapsPrefs.keepScreen)
    val travelKey by settings.collectAsState(MapsPrefs.travel)
    val fuelKey by settings.collectAsState(MapsPrefs.fuel)
    val reminded by settings.collectAsState(MapsPrefs.reminded)
    val favoritesText by settings.collectAsState(MapsPrefs.favorites)
    val homeText by settings.collectAsState(MapsPrefs.home)
    val workText by settings.collectAsState(MapsPrefs.work)
    val parkedText by settings.collectAsState(MapsPrefs.parked)
    val recentText by settings.collectAsState(MapsPrefs.recent)
    val favorites = remember(favoritesText) { favoritesText.mapNotNull(::readPoi) }
    val recent = remember(recentText) { recentText.mapNotNull(::readPoi) }
    val home = remember(homeText) { readPoi(homeText) }
    val work = remember(workText) { readPoi(workText) }
    val parked = remember(parkedText) { readPoi(parkedText) }

    var selected by remember { mutableStateOf<Poi?>(null) }
    var picking by remember { mutableStateOf<Picking?>(null) }
    var around by remember { mutableStateOf<PlaceKind?>(null) }
    var results by remember { mutableStateOf<List<Poi>?>(null) }
    var byPrice by remember { mutableStateOf(false) }
    var layers by remember { mutableStateOf(false) }
    var pendingStart by remember { mutableStateOf<Boolean?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var detent by remember { mutableStateOf(Detent.Low) }
    val focus = remember { FocusRequester() }

    val scheme = MaterialTheme.colorScheme
    val appDark = scheme.surface.luminance() < 0.5f
    val dark = when (theme) {
        "light" -> false
        "dark" -> true
        else -> appDark
    }
    val colors = remember(dark, scheme, mode) { mapColors(dark, scheme, MapMode.of(mode)) }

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
    val planning = trip as? Trip.Planning
    DisposableEffect(driving != null, keep) {
        keepScreenOn(driving != null && keep)
        onDispose { keepScreenOn(false) }
    }

    val panel = when {
        layers -> Panel.Layers
        picking != null -> Panel.Search
        around != null -> Panel.Around
        selected != null -> Panel.Place
        driving != null -> Panel.Driving
        planning != null -> Panel.Routes
        trip is Trip.Arrived -> Panel.Arrived
        else -> Panel.Home
    }
    LaunchedEffect(panel) {
        detent = when (panel) {
            Panel.Home, Panel.Driving -> Detent.Low
            Panel.Search -> Detent.Full
            else -> Detent.Half
        }
        if (panel == Panel.Search) runCatching { focus.requestFocus() }
    }

    fun closeSearch() {
        picking = null
        query = ""
    }

    fun show(p: Poi) {
        selected = p
        closeSearch()
        around = null
        layers = false
        map.moveByHand(Camera(p.point, maxOf(map.camera.zoom, 16.0), map.camera.bearing, anchorY = 0.3f))
    }

    fun go(p: Poi) {
        selected = null
        closeSearch()
        around = null
        navigator.plan(p)
    }

    fun park() {
        val at = fix?.point ?: navigator.lastKnown()
        if (at == null) M3Overlay.toast(tx("maps_no_position")) else {
            settings.put(MapsPrefs.parked, writePoi(Poi(tx("maps_my_car"), "", at, PlaceKind.Parking.key)))
            M3Overlay.toast(tx("maps_parked"))
        }
    }

    fun keepFavorite(p: Poi) {
        if (favorites.none { it.point == p.point }) settings.put(MapsPrefs.favorites, (favorites + p).map(::writePoi))
    }

    /** A place chosen in the search. */
    fun chose(p: Poi) {
        when (picking) {
            Picking.Home -> settings.put(MapsPrefs.home, writePoi(p))
            Picking.Work -> settings.put(MapsPrefs.work, writePoi(p))
            Picking.Favorite -> keepFavorite(p)
            Picking.Stop -> navigator.addStop(p)
            Picking.Start -> (navigator.trip.value as? Trip.Planning)?.let { navigator.plan(it.to, p, it.via) }
            else -> {
                show(p)
                return
            }
        }
        closeSearch()
    }

    /** A place chosen among those around: a stop when a trip is going on. */
    fun choseAround(p: Poi) {
        val named = p.copy(name = p.name.ifEmpty { tx("maps_kind_${p.kind}") })
        when {
            driving != null -> {
                around = null
                navigator.stopOnTheWay(named)
                map.follow = true
            }
            else -> show(named)
        }
    }

    fun lookAround(kind: PlaceKind) {
        closeSearch()
        selected = null
        results = null
        byPrice = false
        around = kind
    }

    fun atPoint(point: LatLon) {
        closeSearch()
        layers = false
        around = null
        val bare = Poi(tx("maps_pin"), "", point)
        selected = bare
        scope.launch {
            val named = navigator.backend.reverse(point)
            if (named != null && selected === bare) selected = named
        }
    }

    // Around where the person looks, else where the person is
    LaunchedEffect(around, fuelKey) {
        val kind = around ?: return@LaunchedEffect
        val at = if (!map.follow && map.camera.zoom >= 12 && driving == null) map.camera.center else navigator.lastKnown() ?: map.camera.center
        results = null
        results = try {
            navigator.backend.nearby(kind, at, Fuel.of(fuelKey))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            M3Overlay.toast(tx("maps_offline"))
            emptyList()
        }
        val near = results.orEmpty().take(8).map { it.point }
        if (near.isNotEmpty() && driving == null) {
            Camera.fit(near + at, map.size, density, bottom = map.size.height * 0.55f)?.let { map.moveByHand(it.copy(zoom = it.zoom.coerceAtMost(16.0))) }
        }
    }

    // A link from another app
    val asked by Maps.asked.collectAsState()
    LaunchedEffect(asked) {
        val a = asked ?: return@LaunchedEffect
        Maps.asked.value = null
        if (a.point != null) {
            atPoint(a.point)
            map.moveByHand(Camera(a.point, 16.0, anchorY = 0.3f))
        } else {
            picking = Picking.Destination
            query = a.query
        }
    }

    // The camera follows: the person while guiding, the routes while choosing
    LaunchedEffect(planning?.routes, planning?.chosen, map.size) {
        val routes = planning?.routes?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        val wide = map.size.width > 700 * density
        Camera.fit(routes[planning.chosen.coerceIn(routes.indices)].points, map.size, density, bottom = if (wide) 0f else map.size.height * 0.55f)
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
            val zoom = if (!car) 17.5 else if (p.toNext < 150) 17.2 else if (speed > 22) 15.2 else 16.4
            val heading = bearing(driving.route.points[p.index], driving.route.points[p.index + 1])
            map.camera = Camera(p.on, zoom, heading, anchorY = 0.66f)
        } else {
            val at = fix?.point ?: return@LaunchedEffect
            if (trip is Trip.None && selected == null && around == null) {
                map.camera = Camera(at, if (map.camera.zoom < 10) 15.5 else map.camera.zoom, map.camera.bearing, anchorY = 0.4f)
            }
        }
    }

    PlatformBackHandler(panel != Panel.Home && panel != Panel.Driving) {
        when (panel) {
            Panel.Layers -> layers = false
            Panel.Search -> closeSearch()
            Panel.Around -> around = null
            Panel.Place -> selected = null
            else -> navigator.stop()
        }
    }

    val saved = remember(favorites, home, work) { (favorites + listOfNotNull(home, work)).map { it.point } }
    val chosenRoute = planning?.routes?.getOrNull(planning.chosen)
    val overlay = Overlay(
        routes = driving?.let { listOf(it.route.points) } ?: planning?.routes?.map { it.points }.orEmpty(),
        chosen = if (driving != null) 0 else planning?.chosen ?: 0,
        passed = driving?.progress?.index ?: 0,
        destination = selected?.point ?: driving?.to?.point ?: planning?.to?.point,
        stops = driving?.via?.map { it.point } ?: planning?.via?.map { it.point }.orEmpty(),
        saved = saved,
        parked = parked?.point,
        found = if (around != null) results.orEmpty().map { it.point } else emptyList(),
        legs = chosenRoute?.legs?.map { leg -> leg.points to if (leg.walk) null else Color(0xFF000000 or (leg.color ?: 0x2F77D1).toLong()) }.orEmpty(),
        me = driving?.progress?.takeIf { it.off < 40 }?.on ?: fix?.point,
        // While guiding, the arrow points along the road when the sensor gives no direction
        heading = driving?.takeIf { (fix?.speed ?: 0.0) < 1 || fix?.heading == null }?.let {
            bearing(it.route.points[it.progress.index], it.route.points[it.progress.index + 1])
        } ?: fix?.heading,
        accuracy = fix?.accuracy ?: 0f,
        arrow = driving != null,
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 700.dp
        val screen = maxHeight
        MapView(
            map, navigator.tiles, colors, overlay, buildings,
            onTap = {
                layers = false
                if (picking == null) selected = null
            },
            onLongPress = { if (driving == null) atPoint(it) },
            modifier = Modifier.fillMaxSize(),
            pictures = navigator.pictures,
            marks = marks && driving == null,
            onSpot = { hit ->
                if (driving == null) {
                    val kind = tx("maps_kind_${hit.kind.key}")
                    selected = Poi(hit.name.ifEmpty { kind }, kind, hit.point, hit.kind.key)
                    around = null
                    layers = false
                    closeSearch()
                }
            },
        )

        if (driving != null) Box(Modifier.align(if (wide) Alignment.TopEnd else Alignment.TopCenter).statusBarsPadding().padding(12.dp).then(if (wide) Modifier.width(420.dp) else Modifier.fillMaxWidth())) {
            Banner(driving, units)
        }

        // Right side: the faces of the map, the position, the compass
        Column(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = if (driving != null) 150.dp else 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (panel != Panel.Search || wide) {
                Controls {
                    Control(Icons.Rounded.Layers, tx("maps_layers")) { layers = !layers }
                    if (navigator.canLocate || driving != null) Control(Icons.Rounded.MyLocation, tx(if (driving != null) "maps_recenter" else "maps_my_position")) {
                        if (driving == null && !navigator.located) ask() else {
                            map.follow = true
                            if (driving == null) fix?.let { map.camera = Camera(it.point, 16.5, anchorY = 0.4f) }
                        }
                    }
                }
                if (driving == null && map.camera.bearing != 0.0) Controls {
                    Box(Modifier.size(44.dp).m3Clickable({ map.camera = map.camera.copy(bearing = 0.0) }, shape = CircleShape), Alignment.Center) {
                        Icon(Icons.Rounded.Navigation, tx("maps_north"), Modifier.rotate(-map.camera.bearing.toFloat()), tint = Color(0xFFE8453C))
                    }
                }
                if (PlatformHasButtons) Controls {
                    Control(Icons.Rounded.Add, tx("maps_zoom_in")) { map.zoom(2f, density) }
                    Control(Icons.Rounded.Remove, tx("maps_zoom_out")) { map.zoom(0.5f, density) }
                }
            }
        }

        // The panel: at the bottom, or at the side of a wide window
        Column(
            if (wide) Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp).width(390.dp)
            else Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            if (driving != null && showSpeed && !wide) Box(Modifier.padding(start = 12.dp)) {
                SpeedSign(driving.route.speedAt(driving.progress.index), fix?.speed?.times(3.6), units)
            }
            MapSheet(
                detent, { detent = it }, screen, wide,
                peek = if (panel == Panel.Home) 92.dp else 0.dp,
                head = {
                    when (panel) {
                        Panel.Home -> SearchBar {
                            query = ""
                            picking = Picking.Destination
                        }
                        Panel.Search -> SearchField(query, { query = it }, picking ?: Picking.Destination, focus, ::closeSearch)
                        Panel.Around -> around?.let { kind ->
                            SheetTitle(tx("maps_kind_${kind.key}"), tx(if (driving != null) "maps_stop_on_way" else "maps_around"), { around = null })
                        }
                        Panel.Place -> selected?.let { p ->
                            val from = fix?.point
                            val kind = PlaceKind.byKey(p.kind)?.let { tx("maps_kind_${it.key}") }
                            SheetTitle(
                                p.name,
                                listOfNotNull(kind, from?.let { distanceText(distance(it, p.point), units) }, p.detail.takeIf { it.isNotEmpty() && it != kind }).joinToString(" · "),
                                { selected = null },
                            )
                        }
                        Panel.Layers -> SheetTitle(tx("maps_layers"), "", { layers = false })
                        Panel.Routes -> planning?.let { t ->
                            SheetTitle(t.to.name, "", navigator::stop)
                            TravelChoice(Travel.of(travelKey), navigator::travelBy)
                        }
                        Panel.Driving -> driving?.let { DrivingHead(it, units, voice, { settings.put(MapsPrefs.voice, !voice) }, navigator::stop) }
                        Panel.Arrived -> (trip as? Trip.Arrived)?.let { SheetTitle(tx("maps_arrived"), it.to.name, navigator::stop) }
                    }
                },
            ) {
                when (panel) {
                    Panel.Home -> HomeContent(
                        home, work, parked, favorites, recent, units, fix?.point,
                        onPlace = ::show, onGo = ::go,
                        onSet = {
                            query = ""
                            picking = it
                        },
                        onAround = ::lookAround,
                        onPark = ::park,
                    )
                    Panel.Search -> {
                        val kept = listOfNotNull(home?.let { it to 0 }, work?.let { it to 1 }) + favorites.map { it to 2 } + recent.map { it to 3 }
                        SearchResults(query, navigator, kept, units, ::chose, ::lookAround)
                    }
                    Panel.Around -> AroundContent(around, results, byPrice, { byPrice = it }, fuelKey, { settings.put(MapsPrefs.fuel, it) }, fix?.point ?: map.camera.center, units, ::choseAround)
                    Panel.Place -> selected?.let { here ->
                        PlaceContent(
                            here, navigator,
                            isKept = favorites.any { it.point == here.point },
                            isParked = parked?.point == here.point,
                            onKeep = {
                                if (favorites.any { it.point == here.point }) {
                                    settings.put(MapsPrefs.favorites, favorites.filter { it.point != here.point }.map(::writePoi))
                                } else keepFavorite(here)
                            },
                            onForgetCar = {
                                settings.remove(MapsPrefs.parked)
                                selected = null
                            },
                            onGo = {
                                val t = navigator.trip.value
                                when {
                                    t is Trip.Driving -> {
                                        selected = null
                                        navigator.stopOnTheWay(here)
                                    }
                                    else -> go(here)
                                }
                            },
                        )
                    }
                    Panel.Layers -> LayersContent(settings)
                    Panel.Routes -> planning?.let { t ->
                        RoutesContent(
                            t, Travel.of(travelKey), units, navigator::choose,
                            onStop = {
                                query = ""
                                picking = Picking.Stop
                            },
                            onFrom = {
                                query = ""
                                picking = Picking.Start
                            },
                            onSwap = { t.from?.let { navigator.plan(it, t.to, t.via.reversed()) } },
                            onRemoveStop = navigator::removeStop,
                            onRetry = navigator::replan,
                            onStart = { simulated -> if (reminded) navigator.start(simulated) else pendingStart = simulated },
                        )
                    }
                    Panel.Driving -> DrivingContent(::lookAround)
                    Panel.Arrived -> {
                        M3LabelButton(tx("maps_done"), navigator::stop, expand = true)
                        if (travelKey == Travel.Car.key) M3LabelButton(tx("maps_park"), {
                            park()
                            navigator.stop()
                        }, Modifier.padding(top = 8.dp), expand = true)
                    }
                }
            }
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

/** The places of one kind, nearest first; the stations can be ordered by their price. */
@Composable
private fun AroundContent(
    kind: PlaceKind?,
    results: List<Poi>?,
    byPrice: Boolean,
    onByPrice: (Boolean) -> Unit,
    fuel: String,
    onFuel: (String) -> Unit,
    from: LatLon,
    units: String,
    onPick: (Poi) -> Unit,
) {
    if (kind == PlaceKind.Fuel) {
        ChipRow { for (f in Fuel.entries) M3Chip(f.label, Fuel.of(fuel) == f, { onFuel(f.key) }) }
        ChipRow {
            M3Chip(tx("maps_nearest"), !byPrice, { onByPrice(false) })
            M3Chip(tx("maps_cheapest"), byPrice, { onByPrice(true) })
        }
    }
    when {
        results == null -> Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
        results.isEmpty() -> Note(tx("maps_nothing"))
        else -> {
            // "1,940 €" sorts as text: same length, same place of the comma
            val shown = if (byPrice && kind == PlaceKind.Fuel) results.sortedBy { it.note.ifEmpty { "9" } } else results
            Group { for (p in shown) PlaceRow(p, metres = distance(from, p.point), units = units) { onPick(p) } }
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { content() }
}

/** Zoom buttons for those without two fingers. */
private val PlatformHasButtons get() = com.sanobld.suite.core.PlatformCaps.name == "desktop"

@Composable
private fun Controls(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.97f), shadowElevation = 4.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun Control(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).m3Clickable(onClick, shape = RoundedCornerShape(14.dp)), Alignment.Center) {
        Icon(icon, label, tint = MaterialTheme.colorScheme.primary)
    }
}
