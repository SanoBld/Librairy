@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.sanobld.suite.maps.ui

import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.heightIn
import com.sanobld.suite.maps.map.CarPin
import com.sanobld.suite.maps.data.climbOf
import com.sanobld.suite.maps.data.Climb
import androidx.compose.foundation.layout.Spacer
import com.sanobld.suite.maps.canControlMusic
import com.sanobld.suite.maps.StatusIcons
import com.sanobld.suite.maps.map.PinKind
import com.sanobld.suite.maps.map.PersonPin
import com.sanobld.suite.maps.map.MapFilter
import com.sanobld.suite.maps.durationText
import com.sanobld.suite.maps.map.legEnds
import kotlinx.coroutines.delay
import com.sanobld.suite.maps.data.EventKind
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
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.sanobld.suite.ui.components.M3DialogButtons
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
import com.sanobld.suite.maps.data.Weather
import com.sanobld.suite.maps.data.slice
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3ButtonKind
import androidx.compose.runtime.derivedStateOf
import androidx.compose.material.icons.rounded.LocationSearching
import com.sanobld.suite.ui.components.M3MorphSurface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ZoomOutMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Clock
import kotlin.time.TimeSource
import com.sanobld.suite.maps.data.Zone
import com.sanobld.suite.maps.data.slice
import com.sanobld.suite.maps.map.MapLook
import com.sanobld.suite.maps.map.bearingAfter
import com.sanobld.suite.maps.map.OVERHEAD_TILT
import com.sanobld.suite.maps.map.guideView
import com.sanobld.suite.maps.map.zoomKeeping
import com.sanobld.suite.maps.map.roadBearing
import com.sanobld.suite.maps.map.roundaboutHold
import com.sanobld.suite.maps.map.notable
import kotlin.time.Instant
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.data.Fuel
import androidx.compose.ui.geometry.Offset
import com.sanobld.suite.maps.data.OfflineArea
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

/** The time between two positions. */
private class Pace {
    private var last: TimeSource.Monotonic.ValueTimeMark? = null

    fun seconds(): Float {
        val since = last?.elapsedNow()?.inWholeMilliseconds
        last = TimeSource.Monotonic.markNow()
        return ((since ?: 1000) / 1000f).coerceIn(0.4f, 1.5f) * 1.05f
    }
}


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
    val style by settings.collectAsState(MapsPrefs.buildings)
    val buildings = style != "off"
    val off by settings.collectAsState(MapsPrefs.hidden)
    val hidden = remember(off) { MapFilter.entries.filter { it.key in off }.toSet() }
    val saver by settings.collectAsState(MapsPrefs.saver)
    val marks by settings.collectAsState(MapsPrefs.marks)
    val voice by settings.collectAsState(MapsPrefs.voice)
    val view by settings.collectAsState(MapsPrefs.view)
    val showSpeed by settings.collectAsState(MapsPrefs.speedLimit)
    val keep by settings.collectAsState(MapsPrefs.keepScreen)
    val travelKey by settings.collectAsState(MapsPrefs.travel)
    val fuelKey by settings.collectAsState(MapsPrefs.fuel)
    val reminded by settings.collectAsState(MapsPrefs.reminded)
    val pinnedKinds by settings.collectAsState(MapsPrefs.pinned)
    val homeOrder by settings.collectAsState(MapsPrefs.order)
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
    var moreAround by remember { mutableStateOf(false) }
    var layers by remember { mutableStateOf(false) }
    var pendingStart by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var detent by remember { mutableStateOf(Detent.Low) }
    val focus = remember { FocusRequester() }

    // On a wide screen the panel covers the left of the map: what matters is placed in the rest
    fun panelWidth() = if (map.size.width > 700 * density) 384f * density else 0f
    fun beside() = if (map.size.width > 0) panelWidth() / 2 / map.size.width else 0f

    val scheme = MaterialTheme.colorScheme
    val appDark = scheme.surface.luminance() < 0.5f
    val dark = when (theme) {
        "light" -> false
        "dark" -> true
        else -> appDark
    }
    val routeColor by settings.collectAsState(MapsPrefs.routeColor)
    val meColor by settings.collectAsState(MapsPrefs.meColor)
    val tinted by settings.collectAsState(MapsPrefs.tinted)
    val cameraStyle by settings.collectAsState(MapsPrefs.camera)
    val colors = remember(dark, scheme, mode, routeColor, meColor, tinted) { mapColors(dark, scheme, MapMode.of(mode), MapLook(routeColor, meColor, tinted)) }

    // The position is listened to while the map is on screen: not once the app is left, unless a trip goes on
    val active = LocalPageActive.current
    var permitted by remember { mutableStateOf(navigator.located) }
    LifecycleStartEffect(active, permitted) {
        if (active) navigator.listen()
        onStopOrDispose { if (active) navigator.release() }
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
        map.follow = false
        map.headingUp = false
        map.fly(Camera(p.point, maxOf(map.camera.zoom, 16.0), map.camera.bearing, anchorY = if (panelWidth() > 0) 0.5f else 0.3f, anchorX = 0.5f + beside()), density = density)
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
            Picking.Stop -> if (navigator.trip.value is Trip.Driving) {
                navigator.stopOnTheWay(p)
                map.follow = true
            } else navigator.addStop(p)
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
        moreAround = false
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
        val at = if (kind == PlaceKind.Parking && driving != null && driving.progress.remaining < 1500) driving.to.point
        else if (!map.follow && map.camera.zoom >= 12 && driving == null) map.camera.center else navigator.lastKnown() ?: map.camera.center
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
            Camera.fit(near + at, map.size, density, bottom = map.size.height * 0.55f)?.let {
                map.follow = false
                map.headingUp = false
                map.tilt = 0f
                map.fly(it.copy(zoom = it.zoom.coerceAtMost(16.0)), density = density)
            }
        }
    }

    // Downloaded areas more than a month old are offered again: the download is always the person's call
    LaunchedEffect(Unit) {
        if (navigator.offline.areas().any { it.old() }) M3Overlay.toast(tx("maps_offline_old_toast"))
    }

    // A link from another app
    val asked by Maps.asked.collectAsState()
    LaunchedEffect(asked) {
        val a = asked ?: return@LaunchedEffect
        Maps.asked.value = null
        if (a.point != null) {
            atPoint(a.point)
            map.follow = false
            map.fly(Camera(a.point, 16.0, anchorY = 0.3f), density = density)
        } else {
            picking = Picking.Destination
            query = a.query
        }
    }

    // The camera follows: the person while guiding, the routes while choosing
    LaunchedEffect(planning?.routes, planning?.chosen, map.size) {
        val routes = planning?.routes?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        Camera.fit(routes[planning.chosen.coerceIn(routes.indices)].points, map.size, density, bottom = if (panelWidth() > 0) 0f else map.size.height * 0.55f, left = panelWidth())
            ?.let {
                map.follow = false
                map.headingUp = false
                map.tilt = 0f
                map.fly(it, density = density)
            }
    }
    LaunchedEffect(driving != null) {
        map.headingUp = false
        if (driving != null) map.follow = true else map.tilt = 0f
    }
    // The view asked while guiding; how far it leans then depends on the turns
    LaunchedEffect(driving != null, view) { if (driving != null) map.tilt = when (view) { "tilted" -> 52f; "flat" -> OVERHEAD_TILT; else -> 0f } }
    // How long between two positions, so that the map glides from one to the next without stopping
    val pace = remember { Pace() }

    // The phone turns the map when asked to
    val compass = navigator.compass
    var pointing by remember { mutableStateOf<Double?>(null) }
    LifecycleStartEffect(active, compass, driving != null) {
        if (active && driving == null) compass?.start { h ->
            val last = pointing
            val turn = if (last == null) 360.0 else (h - last + 540) % 360 - 180
            // The sensor trembles: small moves are smoothed out
            if (kotlin.math.abs(turn) > 2) pointing = if (last == null) h else (last + turn * 0.6 + 360) % 360
        }
        onStopOrDispose { compass?.stop() }
    }
    LaunchedEffect(map.headingUp, pointing, fix?.point) {
        if (!map.headingUp) return@LaunchedEffect
        val at = fix?.point ?: return@LaunchedEffect
        map.fly(Camera(at, map.camera.zoom.coerceAtLeast(16.5), pointing ?: map.camera.bearing, anchorY = 0.55f), 300, density = density)
    }
    // Moving without a route: followed from behind, with an arrow. Starts at a bicycle's pace, ends when stopped
    val cruiseWanted by settings.collectAsState(MapsPrefs.cruise)
    var rolling by remember { mutableStateOf(false) }
    val speedNow = fix?.speed ?: 0.0
    if (speedNow > 4.0) rolling = true else if (speedNow < 1.0) rolling = false
    val cruising = cruiseWanted && rolling && trip is Trip.None && map.follow && !map.headingUp && selected == null && around == null && fix?.heading != null
    var cruised by remember { mutableStateOf(false) }
    LaunchedEffect(cruising) {
        if (cruising) {
            cruised = true
            map.tilt = 45f
        } else if (cruised) {
            cruised = false
            if (trip is Trip.None) {
                map.tilt = 0f
                map.fly(map.camera.copy(bearing = 0.0, anchorY = 0.4f), density = density)
            }
        }
    }
    LaunchedEffect(fix, driving?.progress, map.follow, view, cameraStyle) {
        val seconds = pace.seconds()
        if (!map.follow || map.headingUp) return@LaunchedEffect
        if (driving != null) {
            val p = driving.progress
            val route = driving.route
            val incoming = roadBearing(route, p.done, fix?.speed ?: 0.0)
            val to = guideView(
                view, cameraStyle == "smart", driving.travel != Travel.Car, fix?.speed ?: 0.0, p.toNext, p.next?.turn, incoming,
                p.next?.takeIf { it.at < route.points.lastIndex }?.let { bearingAfter(route, it) },
                dense = map.dense,
                held = if (driving.travel == Travel.Car) roundaboutHold(route, p.done) else 0.0,
            )
            map.tilt = to.tilt
            // Near a turn its junction stays on screen, however close the camera would like to be
            val junction = p.next?.takeIf { view != "north" && notable(it.turn) && p.toNext < 350 && roundaboutHold(route, p.done) < 0.5 }?.let { route.points[it.at.coerceIn(0, route.points.lastIndex)] }
            val zoom = junction?.let { zoomKeeping(to, p.on, it, to.anchorX + beside(), map.size, density) } ?: to.zoom
            map.follow(Camera(p.on, zoom, to.bearing, to.anchorY, to.anchorX + beside()), seconds, density)
        } else {
            val at = fix?.point ?: return@LaunchedEffect
            val course = fix?.heading
            if (cruising && course != null) map.follow(Camera(at, 16.8, course, 0.66f, 0.5f + beside()), seconds, density)
            else if (trip is Trip.None && selected == null && around == null) {
                map.fly(Camera(at, if (map.camera.zoom < 10) 15.5 else map.camera.zoom, map.camera.bearing, anchorY = if (panelWidth() > 0) 0.5f else 0.4f, anchorX = 0.5f + beside()), density = density)
            }
        }
    }

    // The sky here, and at the destination when arriving
    var here by remember { mutableStateOf<Weather?>(null) }
    var there by remember { mutableStateOf<Weather?>(null) }
    val from = fix?.point ?: navigator.lastKnown()
    LaunchedEffect(from?.let { (it.lat * 20).toInt() to (it.lon * 20).toInt() }) {
        here = from?.let { navigator.backend.weather(it).firstOrNull() }
    }
    val arriving = planning?.routes?.getOrNull(planning.chosen)
    LaunchedEffect(planning?.to?.point, arriving?.expected) {
        there = null
        val to = planning?.to?.point ?: return@LaunchedEffect
        val at = Clock.System.now() + (arriving?.expected ?: return@LaunchedEffect).toInt().seconds
        there = navigator.backend.weather(to).minByOrNull { w -> runCatching { (Instant.parse(w.time) - at).absoluteValue }.getOrDefault(Duration.INFINITE) }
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

    val puck by settings.collectAsState(MapsPrefs.puck)
    val signExtra by settings.collectAsState(MapsPrefs.signExtra)
    val showContacts by settings.collectAsState(MapsPrefs.contacts)
    var contacts by remember { mutableStateOf(emptyList<PersonPin>()) }
    LaunchedEffect(showContacts, active) {
        if (active) contacts = if (showContacts) contactPins(settings, navigator.backend) else emptyList()
    }
    val pins = remember(favorites, home, work, contacts) {
        listOfNotNull(
            home?.let { PersonPin(tx("maps_home"), it.point, PinKind.Home) },
            work?.let { PersonPin(tx("maps_work"), it.point, PinKind.Work) },
        ) + favorites.map { PersonPin(it.name.substringBefore(',').take(18), it.point, PinKind.Favorite, PlaceMarks.icon(it.mark), PlaceMarks.color(it.color)) } + contacts
    }
    val chosenRoute = planning?.routes?.getOrNull(planning.chosen)
    val shownRoute = driving?.route ?: chosenRoute
    val shownZones = remember(shownRoute?.points, shownRoute?.zones) { shownRoute?.let { r -> r.zones.map(r::slice) }.orEmpty() }
    val convoy by navigator.convoy.state.collectAsState()
    val showCars by settings.collectAsState(MapsPrefs.convoyCars)
    val showWays by settings.collectAsState(MapsPrefs.convoyWays)
    // How much of the screen the banner and the sheet cover, so that nothing is written under them
    var covered by remember { mutableIntStateOf(0) }
    var coveredBelow by remember { mutableIntStateOf(0) }
    val overlay = Overlay(
        routes = driving?.let { listOf(it.route.points) } ?: planning?.routes?.map { it.points }.orEmpty(),
        chosen = if (driving != null) 0 else planning?.chosen ?: 0,
        passed = driving?.progress?.index ?: 0,
        destination = selected?.point ?: driving?.to?.point ?: planning?.to?.point,
        stops = driving?.via?.map { it.point } ?: planning?.via?.map { it.point }.orEmpty(),
        stopKinds = (driving?.via ?: planning?.via).orEmpty().map { it.kind },
        people = pins,
        parked = parked?.point,
        found = if (around != null) results.orEmpty().map { it.point } else emptyList(),
        legs = chosenRoute?.legs?.map { leg -> leg.points to if (leg.walk) null else Color(0xFF000000 or (leg.color ?: 0x2F77D1).toLong()) }.orEmpty(),
        me = driving?.progress?.takeIf { it.off < 40 }?.on ?: fix?.point,
        meCentered = map.follow && (if (driving != null) driving.progress.off < 40 else panel == Panel.Home && trip is Trip.None),
        events = (driving?.route ?: chosenRoute)?.events?.map { it.point }.orEmpty(),
        // While guiding, the arrow points along the road when the sensor gives no direction
        puck = puck,
        quiet = driving != null,
        cars = if (showCars) convoy?.cars.orEmpty().mapNotNull { c ->
            c.point?.let { at -> CarPin(c.id, c.name, at, c.heading, carColour(c.colour), if (showWays) c.way else emptyList()) }
        } else emptyList(),
        heading = driving?.takeIf { (fix?.speed ?: 0.0) < 1 || fix?.heading == null }?.let {
            bearing(it.route.points[it.progress.index], it.route.points[it.progress.index + 1])
        } ?: pointing?.takeIf { driving == null && !cruising } ?: fix?.heading,
        accuracy = fix?.accuracy ?: 0f,
        arrow = driving != null || cruising,
        zones = shownZones,
        jams = shownRoute?.let { r -> r.events.filter { it.event.kind == EventKind.Jam }.map { r.slice(Zone(it.at, it.until)) } }.orEmpty(),
        eventKinds = shownRoute?.events?.map { it.event.kind }.orEmpty(),
        cuts = remember(shownRoute?.points, driving?.via, planning?.via) {
            val stops = (driving?.via ?: planning?.via).orEmpty()
            val route = shownRoute
            if (route == null || stops.isEmpty()) emptyList() else legEnds(route, stops.map { it.point }).map { end -> route.along.indexOfFirst { it >= end }.coerceAtLeast(0) }
        },
        // Where the routes differ is where their times are best written
        labels = planning?.routes?.takeIf { it.size > 1 }?.mapIndexed { i, r ->
            r.points[(r.points.size * (0.35 + 0.15 * i)).toInt().coerceIn(0, r.points.lastIndex)] to durationText(r.expected)
        }.orEmpty(),
        // The arrow of the next turn, drawn when it comes near
        turn = driving?.let { d ->
            val at = d.progress.next?.takeIf { notable(it.turn) && d.progress.toNext < 400 }?.at ?: return@let null
            val along = d.route.along
            d.route.slice(Zone(along[at.coerceIn(0, along.lastIndex)] - 30, along[at.coerceIn(0, along.lastIndex)] + 32))
        }.orEmpty(),
        turnName = driving?.progress?.next?.takeIf { signExtra != "off" && notable(it.turn) && driving.progress.toNext < 600 }?.street.orEmpty(),
        turnPicture = driving?.takeIf { signExtra == "arrow" }?.let { d -> d.progress.next?.takeIf { notable(it.turn) && d.progress.toNext < 600 }?.picture(d.route) },
        turnDistance = driving?.takeIf { signExtra == "distance" && it.progress.toNext < 600 }?.let { distanceText(it.progress.toNext, units) }.orEmpty(),
        turnRoad = driving?.let { d -> d.progress.next?.takeIf { d.progress.toNext < 600 && notable(it.turn) }?.let { step ->
            // Points of the road taken, past the junction and before the next one, the best first
            val from = d.route.along[(if (step.until >= 0) step.until else step.at).coerceIn(0, d.route.points.lastIndex)]
            val next = d.route.steps.firstOrNull { it.at > maxOf(step.at, step.until) }?.let { d.route.along[it.at] } ?: d.route.length
            listOf(48.0, 62.0, 40.0, 90.0, 20.0).filter { from + it <= next }.ifEmpty { listOf((next - from) / 2) }
                .map { metres -> d.route.slice(Zone(from, (from + metres).coerceAtMost(d.route.length).coerceAtLeast(from + 1))).last() }
        } }.orEmpty(),
    )

    val trafficKey by settings.collectAsState(MapsPrefs.trafficKey)
    val trafficLayer by settings.collectAsState(MapsPrefs.trafficLayer)
    // Traffic moves: what was drawn is asked again every three minutes
    LaunchedEffect(trafficKey, trafficLayer, active) {
        while (active && trafficLayer && trafficKey.isNotEmpty()) {
            delay(180_000)
            navigator.flow.forget()
        }
    }

    // In the small window over another app, only the road and the next turn
    val small by Maps.small.collectAsState()
    if (small && driving != null) {
        Box(Modifier.fillMaxSize()) {
            MapView(map, navigator.tiles, colors.copy(travel = driving.travel), overlay, buildings, onTap = {}, onLongPress = {}, modifier = Modifier.fillMaxSize(), marks = false, raised = style == "3d" || style == "auto", adaptive = style == "auto", hidden = hidden, calm = saver,
                speed = fix?.speed ?: 0.0, guided = driving.takeIf { it.progress.off < 40 }?.let { it.route to it.progress.done })
            SmallBanner(driving, units, Modifier.align(Alignment.TopCenter))
        }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 700.dp
        val screen = maxHeight
        MapView(
            map, navigator.tiles, colors.copy(travel = driving?.travel),
            with(LocalDensity.current) {
                // Wide windows have their panels at the side; the round buttons stand on the other one
                if (wide) overlay.copy(clearStart = 384.dp.toPx(), clearTop = 8.dp.toPx(), clearBottom = 8.dp.toPx(), clearEnd = 72.dp.toPx())
                else overlay.copy(clearTop = if (driving != null) covered.toFloat() else 60.dp.toPx(), clearBottom = coveredBelow.toFloat(), clearEnd = 72.dp.toPx())
            },
            buildings,
            onTap = {
                layers = false
                if (picking == null) selected = null
            },
            onLongPress = { if (driving == null) atPoint(it) },
            modifier = Modifier.fillMaxSize(),
            pictures = navigator.pictures,
            flow = navigator.flow.takeIf { trafficLayer && trafficKey.isNotEmpty() },
            raised = style == "3d" || style == "auto",
            adaptive = style == "auto",
            hidden = hidden,
            calm = saver && driving != null,
            marks = marks && driving == null,
            speed = fix?.speed ?: 0.0,
            guided = driving?.takeIf { it.progress.off < 40 }?.let { it.route to it.progress.done },
            onSpot = { hit ->
                if (driving == null) {
                    val kind = hit.kind?.let { tx("maps_kind_${it.key}") }.orEmpty()
                    selected = Poi(hit.name.ifEmpty { kind }, kind, hit.point, hit.kind?.key.orEmpty())
                    around = null
                    layers = false
                    closeSearch()
                }
            },
        )

        // A veil under the clock and the battery, so that they stay readable over the map
        val darkGround = dark || mode == MapMode.Satellite.key
        val veil = if (mode == MapMode.Satellite.key) Color.Black.copy(alpha = 0.55f) else colors.land.copy(alpha = 0.9f)
        StatusIcons(if (active) darkGround else null)
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(veil, veil.copy(alpha = veil.alpha * 0.75f), veil.copy(alpha = 0f)))).statusBarsPadding().height(20.dp))

        var bannerHeight by remember { mutableIntStateOf(0) }
        if (driving != null) Column(
            Modifier.align(if (wide) Alignment.TopStart else Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                .padding(12.dp).then(if (wide) Modifier.width(360.dp) else Modifier.fillMaxWidth())
                .onGloballyPositioned { covered = it.boundsInRoot().bottom.toInt() },
        ) {
            Box(Modifier.onSizeChanged { bannerHeight = it.height }) { Banner(driving, units) }
            Column(Modifier.padding(top = 8.dp)) {
                FasterCard(driving, navigator::takeFaster, navigator::refuseFaster)
                if (panel == Panel.Driving) {
                    RoadAlerts(driving, units)
                    // Under what the road says, which pushes it down when something comes
                    val music by settings.collectAsState(MapsPrefs.music)
                    if (music && canControlMusic()) MusicPill()
                }
            }
        }

        // What the map shows, one touch each
        val chips = panel == Panel.Home && !wide && detent != Detent.Full
        AnimatedVisibility(chips, Modifier.align(Alignment.TopStart), enter = fadeIn(), exit = fadeOut()) {
            MapChips(settings, Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)))
        }

        // Right side: the faces of the map, the view, the position, the compass
        Column(
            Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End))
                .padding(top = if (driving != null && !wide) with(LocalDensity.current) { bannerHeight.toDp() } + 24.dp else if (chips) 60.dp else 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (panel != Panel.Search || wide) {
                val items = mutableListOf(ControlItem(Icons.Rounded.Layers, tx("maps_layers")) { layers = !layers })
                if (driving != null) {
                    // Tilted like from behind the car, flat, north on top: one after the other
                    val icon = when (view) { "tilted" -> Icons.Rounded.ViewInAr; "flat" -> Icons.Rounded.Navigation; else -> Icons.Rounded.Explore }
                    items += ControlItem(icon, tx("maps_view_$view")) {
                        settings.put(MapsPrefs.view, when (view) { "tilted" -> "flat"; "flat" -> "north"; else -> "tilted" })
                        map.follow = true
                    }
                    items += ControlItem(Icons.Rounded.ZoomOutMap, tx("maps_overview")) {
                        val ahead = driving.route.points.drop(driving.progress.index)
                        Camera.fit(ahead, map.size, density, bottom = if (wide) 0f else map.size.height * 0.22f, top = if (wide) 0f else 160f * density, left = panelWidth())?.let {
                            map.follow = false
                            map.tilt = 0f
                            map.fly(it, density = density)
                        }
                    }
                    items += ControlItem(if (voice) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff, tx(if (voice) "maps_mute" else "maps_unmute")) {
                        settings.put(MapsPrefs.voice, !voice)
                    }
                } else {
                    // The map leaned back, as in perspective
                    items += ControlItem(Icons.Rounded.ViewInAr, tx(if (map.tilt > 0) "maps_flat" else "maps_3d"), strong = map.tilt > 0) {
                        map.tilt = if (map.tilt > 0) 0f else 48f
                    }
                    if (navigator.canLocate) {
                        // First to where one is, then turning with the phone
                        val icon = if (map.headingUp) Icons.Rounded.Explore else if (map.follow) Icons.Rounded.MyLocation else Icons.Rounded.LocationSearching
                        items += ControlItem(icon, tx("maps_my_position"), strong = true) {
                            when {
                                !navigator.located -> ask()
                                !map.follow -> {
                                    map.follow = true
                                    fix?.let { map.fly(Camera(it.point, 16.5, anchorY = 0.4f), density = density) }
                                }
                                compass != null && !map.headingUp -> {
                                    map.headingUp = true
                                    map.tilt = 45f
                                }
                                else -> {
                                    map.headingUp = false
                                    map.tilt = 0f
                                    map.fly(map.camera.copy(bearing = 0.0), density = density)
                                }
                            }
                        }
                    }
                }
                ControlStack(items)
                // Read through derivedStateOf: the screen is not composed again at each frame of a move
                val turned by remember(map) { derivedStateOf { map.camera.bearing != 0.0 } }
                AnimatedVisibility(driving == null && turned, enter = fadeIn(tween(300)), exit = fadeOut(tween(300))) {
                    M3MorphSurface(
                        rest = M3Corners.all(26.dp), pressed = M3Corners.all(14.dp), color = scheme.surfaceContainerHigh,
                        modifier = Modifier.size(52.dp), onClick = {
                            map.headingUp = false
                            map.fly(map.camera.copy(bearing = 0.0), density = density)
                        },
                    ) {
                        Icon(Icons.Rounded.Navigation, tx("maps_north"), Modifier.rotate(-map.camera.bearing.toFloat()), tint = Color(0xFFE8453C))
                    }
                }
                if (PlatformHasButtons) ControlStack(
                    listOf(
                        ControlItem(Icons.Rounded.Add, tx("maps_zoom_in")) { map.zoom(2f, density) },
                        ControlItem(Icons.Rounded.Remove, tx("maps_zoom_out")) { map.zoom(0.5f, density) },
                    ),
                )
            }
        }

        // The sky here, in a corner of the map
        val sky = here
        var lastSky by remember { mutableStateOf(sky) }
        if (sky != null) lastSky = sky
        AnimatedVisibility(
            sky != null && panel == Panel.Home, Modifier.align(if (wide) Alignment.BottomEnd else Alignment.TopStart), enter = fadeIn(tween(400)), exit = fadeOut(tween(250)),
        ) {
            lastSky?.let { WeatherChip(it, Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp).padding(top = if (chips) 48.dp else 0.dp)) }
        }

        // What the drive says, above the panel or beside it; put away while the panel is opened wide
        val cluster: @Composable () -> Unit = {
            if (driving != null) AnimatedVisibility(wide || (detent == Detent.Low && panel == Panel.Driving), enter = fadeIn() + slideInVertically { it / 3 }, exit = fadeOut()) {
                Column(Modifier.then(if (wide) Modifier.width(420.dp) else Modifier.fillMaxWidth()).padding(horizontal = 12.dp)) {
                    AnimatedVisibility(!map.follow, enter = fadeIn(tween(300)) + expandVertically(tween(300)), exit = fadeOut(tween(250)) + shrinkVertically(tween(300))) {
                        M3LabelButton(tx("maps_recenter"), { map.follow = true }, Modifier.padding(bottom = 8.dp), icon = Icons.Rounded.Navigation, height = 48.dp)
                    }
                    val offerParking by settings.collectAsState(MapsPrefs.parkingOffer)
                    // Near the end, the parking above the line: beside them it squeezed the name of the road to nothing
                    Box(Modifier.fillMaxWidth(), Alignment.CenterEnd) { ParkingOffer(driving, offerParking) { lookAround(PlaceKind.Parking) } }
                    // One line: how fast and the road one is on
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        // The limit of the road is the one of cars
                        if (showSpeed && driving.travel != Travel.Walk) SpeedSign(driving.route.speedAt(driving.progress.index).takeIf { driving.travel == Travel.Car }, fix?.speed?.times(3.6), units)
                        Box(Modifier.weight(1f).padding(horizontal = 6.dp).heightIn(min = 70.dp), Alignment.Center) {
                            StreetName(driving.progress.street)
                        }
                    }
                }
            }
        }
        if (wide) Box(
            Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Start))
                .padding(start = 372.dp, bottom = 12.dp),
        ) { cluster() }

        // The panel: at the bottom, or at the side of a wide window
        Column(
            if (wide) Modifier.align(if (driving != null) Alignment.BottomStart else Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)).padding(12.dp).width(360.dp)
            else Modifier.align(Alignment.BottomCenter).fillMaxWidth().onGloballyPositioned {
                coveredBelow = it.findRootCoordinates().size.height - it.boundsInRoot().top.toInt()
            },
        ) {
            if (!wide) cluster()
            MapSheet(
                detent, { detent = it }, if (wide && driving != null) screen - with(LocalDensity.current) { bannerHeight.toDp() } - 24.dp else screen, wide,
                peek = if (panel == Panel.Home) 92.dp else 0.dp,
                foldable = !wide || driving != null,
                shown = panel,
                footer = when {
                    panel == Panel.Routes && navigator.canLocate && planning?.routes?.getOrNull(planning.chosen)?.legs?.isEmpty() == true -> {
                        {
                            StartBar(
                                onStart = { if (reminded) navigator.start() else pendingStart = true },
                                onTest = if (Maps.testDrive) ({
                                    navigator.start()
                                    navigator.simulate()
                                }) else null,
                            )
                        }
                    }
                    panel == Panel.Place && selected != null -> {
                        {
                            selected?.let { p ->
                                PlaceBar(
                                    p,
                                    isKept = favorites.any { it.point == p.point },
                                    isParked = parked?.point == p.point,
                                    onKeep = {
                                        if (favorites.any { it.point == p.point }) {
                                            settings.put(MapsPrefs.favorites, favorites.filter { it.point != p.point }.map(::writePoi))
                                        } else keepFavorite(p)
                                    },
                                    onForgetCar = {
                                        settings.remove(MapsPrefs.parked)
                                        selected = null
                                    },
                                    onGo = {
                                        if (navigator.trip.value is Trip.Driving) {
                                            selected = null
                                            navigator.stopOnTheWay(p)
                                        } else go(p)
                                    },
                                )
                            }
                        }
                    }
                    else -> null
                },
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
                            RouteOptions(settings, Travel.of(travelKey), navigator::replan)
                        }
                        Panel.Driving -> driving?.let {
                            DrivingHead(it, units, navigator::stop)
                        }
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
                        pinned = pinnedKinds,
                        order = homeOrder,
                        onOrder = { settings.put(MapsPrefs.order, it) },
                        more = {
                            PlanList(settings) { p ->
                                settings.put(MapsPrefs.travel, p.travel)
                                navigator.plan(p.to, p.from, p.via)
                            }
                            ConvoySection(settings, units)
                        },
                    )
                    Panel.Search -> {
                        val kept = listOfNotNull(home?.let { it to 0 }, work?.let { it to 1 }) + favorites.map { it to 2 } +
                            contacts.map { Poi(it.name, "", it.point) to 4 } + recent.map { it to 3 }
                        SearchResults(query, navigator, kept, units, ::chose, ::lookAround)
                    }
                    Panel.Around -> AroundContent(around, results?.let { if (driving != null && !moreAround) it.take(4) else it }, byPrice, { byPrice = it }, fuelKey, { settings.put(MapsPrefs.fuel, it) }, fix?.point ?: map.camera.center, units, ::choseAround).also {
                        if (driving != null && !moreAround && (results?.size ?: 0) > 4) {
                            M3LabelButton(tx("maps_more"), { moreAround = true }, Modifier.padding(top = 8.dp), expand = true, kind = M3ButtonKind.Tonal)
                        }
                    }
                    Panel.Place -> selected?.let { p ->
                        PlaceContent(p, navigator)
                        favorites.firstOrNull { it.point == p.point }?.let { kept ->
                            PlaceStyle(kept) { changed ->
                                settings.put(MapsPrefs.favorites, favorites.map { writePoi(if (it.point == changed.point) changed else it) })
                                selected = changed
                            }
                        }
                    }
                    Panel.Layers -> LayersContent(settings) {
                        val size = map.size
                        val corners = listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height))
                            .map { map.camera.toPoint(it, size, density) }
                        val centre = map.camera.center
                        scope.launch {
                            val named = navigator.backend.reverse(centre)
                            val name = listOfNotNull(named?.detail?.ifEmpty { null } ?: named?.name, null).firstOrNull()
                                ?: "${(centre.lat * 100).toInt() / 100.0}, ${(centre.lon * 100).toInt() / 100.0}"
                            fetchArea(OfflineArea(name, corners.minOf { it.lat }, corners.minOf { it.lon }, corners.maxOf { it.lat }, corners.maxOf { it.lon }, 0, 0))
                        }
                    }
                    Panel.Routes -> planning?.let { t ->
                        var climb by remember { mutableStateOf<Climb?>(null) }
                        val way = t.routes.getOrNull(t.chosen)?.takeIf { Travel.of(travelKey) == Travel.Walk || Travel.of(travelKey) == Travel.Bike }
                        LaunchedEffect(way?.points) {
                            climb = null
                            val found = way?.let { navigator.backend.heights(it.points) }.orEmpty()
                            if (found.size > 1) climb = climbOf(found)
                        }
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
                            weather = there,
                            climb = climb,
                            extra = { best ->
                                if (Travel.of(travelKey) == Travel.Car) LongStops(settings, navigator.backend, best, units, navigator::addStopAlong)
                                val kept by settings.collectAsState(MapsPrefs.trips)
                                if (kept) SavePlan(settings, t.to, t.from, t.via, travelKey)
                            },
                        )
                    }
                    Panel.Driving -> driving?.let { d ->
                        DrivingContent(
                            d, units, settings,
                            onAround = ::lookAround,
                            onSearch = {
                                query = ""
                                picking = Picking.Stop
                            },
                            onRedo = navigator::redo,
                        )
                    }
                    Panel.Arrived -> {
                        (trip as? Trip.Arrived)?.takeIf { it.metres > 100 }?.let {
                            Note(distanceText(it.metres, units) + " · " + durationText(it.seconds))
                        }
                        M3LabelButton(tx("maps_done"), navigator::stop, expand = true)
                        if (travelKey == Travel.Car.key) M3LabelButton(tx("maps_parking_near"), {
                            navigator.stop()
                            lookAround(PlaceKind.Parking)
                        }, Modifier.padding(top = 8.dp), expand = true, kind = M3ButtonKind.Tonal)
                        if (travelKey == Travel.Car.key) M3LabelButton(tx("maps_park"), {
                            park()
                            navigator.stop()
                        }, Modifier.padding(top = 8.dp), expand = true)
                    }
                }
            }
        }
    }

    if (pendingStart) {
        AlertDialog(
            onDismissRequest = { pendingStart = false },
            title = { Text(tx("maps_drive_title")) },
            text = { Text(tx("maps_drive_text")) },
            confirmButton = {
                M3DialogButtons(
                    dismissLabel = tx("maps_cancel"),
                    onDismiss = { pendingStart = false },
                    confirmLabel = tx("maps_understood"),
                    onConfirm = {
                        pendingStart = false
                        settings.put(MapsPrefs.reminded, true)
                        navigator.start()
                    },
                )
            },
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
        results == null -> Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { LoadingIndicator(Modifier.size(48.dp)) }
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
