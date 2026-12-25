package com.sanobld.suite.maps.nav

import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.tx
import com.sanobld.suite.core.appDataDirectory
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.maps.Positioner
import com.sanobld.suite.maps.Speaker
import com.sanobld.suite.maps.Compass
import com.sanobld.suite.maps.data.Backend
import com.sanobld.suite.maps.data.DangerZones
import com.sanobld.suite.maps.data.eventsOn
import com.sanobld.suite.maps.resources.Res
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.NoRouteException
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.RouteRequest
import com.sanobld.suite.maps.data.TileStore
import com.sanobld.suite.maps.data.OfflineMaps
import com.sanobld.suite.maps.data.Travel
import androidx.compose.ui.graphics.ImageBitmap
import org.jetbrains.compose.resources.decodeToImageBitmap
import com.sanobld.suite.maps.data.bearing
import com.sanobld.suite.maps.data.distance
import com.sanobld.suite.maps.map.TileData
import com.sanobld.suite.maps.map.readTile
import com.sanobld.suite.maps.spokenInstruction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeSource

enum class Problem { NoPosition, NoRoute, Offline }

/** What the app is doing. */
sealed interface Trip {
    data object None : Trip

    /** A destination is chosen and its routes are shown. [via] are the stops on the way. */
    data class Planning(
        val to: Poi,
        val from: Poi? = null,
        val via: List<Poi> = emptyList(),
        val routes: List<Route> = emptyList(),
        val chosen: Int = 0,
        val busy: Boolean = false,
        val problem: Problem? = null,
    ) : Trip

    data class Driving(
        val to: Poi,
        val via: List<Poi>,
        val route: Route,
        val progress: Progress,
        val travel: Travel,
        val simulated: Boolean,
        val rerouting: Boolean = false,
    ) : Trip

    data class Arrived(val to: Poi) : Trip
}

/**
 * The part of the app that lives as long as it does, shared by the screens, the car and the service that keeps
 * guiding with the screen off. Everything here runs on the main thread.
 */
class Navigator(
    val settings: SettingsStore,
    val backend: Backend,
    private val positioner: Positioner?,
    private val speaker: Speaker?,
    private val scope: CoroutineScope,
    folder: String? = runCatching { appDataDirectory() + "/tiles" }.getOrNull(),
    screen: CoroutineContext = scope.coroutineContext,
    /** The public list of fixed cameras, to build the zones de danger. */
    private val cameras: suspend () -> String = { Res.readBytes("files/dangers.csv").decodeToString() },
    val compass: Compass? = null,
) {
    private var zones: DangerZones? = null

    /** The route with its zones de danger, for those who drive. */
    private suspend fun withZones(route: Route, travel: Travel): Route {
        if (travel != Travel.Car || !settings.get(MapsPrefs.dangers)) return route.copy(zones = emptyList())
        val all = zones ?: try {
            DangerZones(cameras()).also { zones = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return route
        }
        return route.copy(zones = all.on(route))
    }

    val offline = OfflineMaps(backend, folder?.let { "$it-offline" }, settings, scope)
    val tiles = TileStore<TileData>(backend, folder, ::readTile, scope, screen, downloaded = offline.folder)
    /** Aerial pictures of the IGN, for the satellite face of the map. */
    val pictures = TileStore<ImageBitmap>(
        backend, folder?.let { "$it-sat" }, { it.decodeToImageBitmap() }, scope, screen,
        address = { "https://data.geopf.fr/wmts?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0&LAYER=ORTHOIMAGERY.ORTHOPHOTOS&STYLE=normal&TILEMATRIXSET=PM&FORMAT=image/jpeg&TILEMATRIX=${it.z}&TILEROW=${it.y}&TILECOL=${it.x}" },
        extension = "jpg",
    )

    private val _trip = MutableStateFlow<Trip>(Trip.None)
    val trip: StateFlow<Trip> = _trip

    private val _position = MutableStateFlow<Fix?>(null)
    val position: StateFlow<Fix?> = _position

    private var planning: Job? = null
    private var simulation: Job? = null
    private var listening = 0

    val canLocate: Boolean get() = positioner != null
    val located: Boolean get() = positioner?.allowed() == true

    val travel: Travel get() = Travel.of(settings.get(MapsPrefs.travel))

    // ── Position ──────────────────────────────────────────────────────────

    /** A screen wants the position. Each call is undone by one [release]. */
    fun listen() {
        listening++
        restart()
    }

    fun release() {
        listening = (listening - 1).coerceAtLeast(0)
        if (listening == 0 && _trip.value !is Trip.Driving) {
            positioner?.stop()
            _position.value?.let { settings.put(MapsPrefs.lastPosition, "${it.point.lat},${it.point.lon}") }
        }
    }

    /** Called again after the permission is given. */
    fun restart() {
        val p = positioner ?: return
        if (p.allowed() && (_trip.value as? Trip.Driving)?.simulated != true) {
            p.start(precise = true) { fix -> if ((_trip.value as? Trip.Driving)?.simulated != true) onFix(fix) }
        }
    }

    fun lastKnown(): LatLon? = _position.value?.point ?: settings.get(MapsPrefs.lastPosition).split(',').let { p ->
        val lat = p.getOrNull(0)?.toDoubleOrNull()
        val lon = p.getOrNull(1)?.toDoubleOrNull()
        if (lat != null && lon != null) LatLon(lat, lon) else null
    }

    fun onFix(fix: Fix) {
        // A standing car keeps its last direction, a moving one without a compass gets the direction it moved
        val before = _position.value
        val moved = before?.let { if (distance(it.point, fix.point) > 8) bearing(it.point, fix.point) else null }
        _position.value = fix.copy(heading = fix.heading ?: moved ?: before?.heading)
        (_trip.value as? Trip.Driving)?.let { drive(it, fix) }
    }

    // ── Planning ──────────────────────────────────────────────────────────

    fun plan(to: Poi, from: Poi? = null, via: List<Poi> = emptyList()) {
        if (_trip.value is Trip.Driving) stop()
        _trip.value = Trip.Planning(to, from, via, busy = true)
        compute()
    }

    fun addStop(stop: Poi) {
        val t = _trip.value as? Trip.Planning ?: return
        _trip.value = t.copy(via = t.via + stop, busy = true)
        compute()
    }

    /** A stop asked while driving: the route is computed again, through it first. */
    fun stopOnTheWay(stop: Poi) {
        val t = _trip.value as? Trip.Driving ?: return
        through(t, listOf(stop) + t.via)
    }

    private fun through(t: Trip.Driving, via: List<Poi>) {
        val from = _position.value?.point ?: t.progress.on
        rerouting?.cancel()
        _trip.value = t.copy(rerouting = true)
        rerouting = scope.launch {
            try {
                val route = withZones(backend.routes(request(listOf(from) + via.map { it.point } + t.to.point, _position.value?.heading)).first(), t.travel)
                val now = _trip.value as? Trip.Driving ?: return@launch
                told = mutableSetOf()
                _trip.value = now.copy(via = via, route = route, progress = progress(route, from), rerouting = false)
                loadSpeeds(route)
                loadEvents()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                (_trip.value as? Trip.Driving)?.let { _trip.value = it.copy(rerouting = false) }
            }
        }
    }

    fun removeStop(index: Int) {
        val t = _trip.value as? Trip.Planning ?: return
        _trip.value = t.copy(via = t.via.filterIndexed { i, _ -> i != index }, busy = true)
        compute()
    }

    fun travelBy(travel: Travel) {
        settings.put(MapsPrefs.travel, travel.key)
        replan()
    }

    /** After a choice that changes the routes. */
    fun replan() {
        val t = _trip.value as? Trip.Planning ?: return
        _trip.value = t.copy(busy = true, routes = emptyList(), problem = null)
        compute()
    }

    fun choose(route: Int) {
        _trip.update { t -> if (t is Trip.Planning && route in t.routes.indices) t.copy(chosen = route) else t }
    }

    private fun request(points: List<LatLon>, heading: Double? = null) = RouteRequest(
        points, travel,
        avoidTolls = settings.get(MapsPrefs.avoidTolls),
        avoidHighways = settings.get(MapsPrefs.avoidHighways),
        avoidFerries = settings.get(MapsPrefs.avoidFerries),
        language = LocaleManager.code.value,
        heading = heading,
    )

    private fun compute() {
        planning?.cancel()
        planning = scope.launch {
            val t = _trip.value as? Trip.Planning ?: return@launch
            val start = t.from?.point ?: _position.value?.point ?: lastKnown()
            if (start == null) {
                _trip.value = t.copy(busy = false, problem = Problem.NoPosition)
                return@launch
            }
            val request = request(listOf(start) + t.via.map { it.point } + t.to.point)
            _trip.value = try {
                t.copy(routes = backend.routes(request).map { withZones(it, request.travel) }, chosen = 0, busy = false, problem = null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                t.copy(routes = emptyList(), busy = false, problem = if (e is NoRouteException) Problem.NoRoute else Problem.Offline)
            }
            loadEvents()
        }
    }

    // ── Guidance ──────────────────────────────────────────────────────────

    private var told = mutableSetOf<String>()
    private var strayed = 0
    private var rerouted = TimeSource.Monotonic.markNow()
    private var rerouting: Job? = null

    /** Starts the guidance on the chosen route. [simulated] drives along it without moving. */
    fun start(simulated: Boolean = false) {
        val t = _trip.value as? Trip.Planning ?: return
        val route = t.routes.getOrNull(t.chosen) ?: return
        // Public transport is followed on its list of parts, not guided turn by turn
        if (route.legs.isNotEmpty()) return
        remember(t.to)
        told = mutableSetOf()
        strayed = 0
        // Starting from a chosen place rather than from here is only a preview of the trip
        val away = _position.value?.point?.let { distance(it, route.points.first()) > 500 } ?: false
        val fake = simulated || positioner == null || (t.from != null && away)
        _trip.value = Trip.Driving(t.to, t.via, route, progress(route, route.points.first()), travel, fake)
        guide(spokenInstruction(route.steps.firstOrNull(), null))
        loadSpeeds(route)
        if (fake) simulate() else restart()
    }

    /** Adds the works and accidents to the routes shown or driven, when they arrive. */
    private fun loadEvents() {
        if (travel != Travel.Car || !settings.get(MapsPrefs.events)) return
        scope.launch {
            val news = backend.events()
            if (news.isEmpty()) return@launch
            _trip.update { t ->
                when (t) {
                    is Trip.Planning -> t.copy(routes = t.routes.map { it.copy(events = eventsOn(it, news)) })
                    is Trip.Driving -> t.copy(route = t.route.copy(events = eventsOn(t.route, news)))
                    else -> t
                }
            }
        }
    }

    /** The route while driving, computed again: after a change of what is avoided. */
    fun redo() {
        val t = _trip.value as? Trip.Driving ?: return
        through(t, t.via)
    }

    fun simulate() {
        val t = _trip.value as? Trip.Driving ?: return
        positioner?.stop()
        _trip.value = t.copy(simulated = true)
        simulation?.cancel()
        simulation = scope.launch {
            var done = (_trip.value as Trip.Driving).progress.done
            var route = (_trip.value as Trip.Driving).route
            var i = 0
            while (true) {
                val now = _trip.value as? Trip.Driving ?: break
                if (now.route.points !== route.points) {
                    route = now.route
                    done = 0.0
                    i = 0
                }
                while (i < route.points.lastIndex - 1 && route.along[i + 1] <= done) i++
                val a = route.points[i]
                val b = route.points[i + 1]
                val length = route.along[i + 1] - route.along[i]
                val f = if (length > 0) ((done - route.along[i]) / length).coerceIn(0.0, 1.0) else 0.0
                val speed = when (now.travel) {
                    Travel.Car -> (route.speedAt(i) ?: 50) / 3.6
                    Travel.Bike -> 5.0
                    Travel.Walk, Travel.Transit -> 1.4
                }
                onFix(Fix(com.sanobld.suite.maps.data.between(a, b, f), bearing(a, b), speed, 5f))
                if (done >= route.length) break
                delay(1000)
                done = (done + speed).coerceAtMost(route.length)
            }
        }
    }

    fun stop() {
        simulation?.cancel()
        rerouting?.cancel()
        planning?.cancel()
        speaker?.stop()
        val wasSimulated = (_trip.value as? Trip.Driving)?.simulated == true
        _trip.value = Trip.None
        if (wasSimulated) {
            _position.value = null
            if (listening > 0) restart()
        }
        if (listening == 0) positioner?.stop()
    }

    private fun loadSpeeds(route: Route) {
        scope.launch {
            val speeds = backend.speeds(route, travel)
            if (speeds.isEmpty()) return@launch
            // With the limits of the road known, the zones of motorways are as long as they must be
            val faster = withZones(route.copy(speeds = speeds), travel)
            _trip.update { t ->
                if (t is Trip.Driving && t.route.points === route.points) t.copy(route = t.route.copy(speeds = speeds)) else t
            }
        }
    }

    private fun say(text: String) {
        if (text.isNotEmpty() && settings.get(MapsPrefs.voice)) speaker?.speak(text, LocaleManager.code.value)
    }

    private var guided: TimeSource.Monotonic.ValueTimeMark? = null

    /** A turn: not said when only the alerts are wanted. */
    private fun guide(text: String) {
        if (settings.get(MapsPrefs.alertsOnly)) return
        guided = TimeSource.Monotonic.markNow()
        say(text)
    }

    /** An alert: the soft sound first, then the words. */
    private fun alert(text: String) {
        if (!settings.get(MapsPrefs.voice)) return
        if (!settings.get(MapsPrefs.chime)) return say(text)
        speaker?.chime()
        scope.launch {
            delay(600)
            // A turn being said is not cut: the alert waits for its end
            guided?.let { delay((3_500 - it.elapsedNow().inWholeMilliseconds).coerceAtLeast(0)) }
            say(text)
        }
    }

    private fun drive(t: Trip.Driving, fix: Fix) {
        val p = progress(t.route, fix.point, t.progress.index)
        val tolerance = (if (t.travel == Travel.Walk) 35.0 else 50.0) + fix.accuracy.coerceAtMost(50f)
        strayed = if (p.off > tolerance) strayed + 1 else 0

        if (p.remaining < (if (t.travel == Travel.Car) 35 else 15) && p.off <= tolerance) {
            guide(spokenInstruction(t.route.steps.lastOrNull(), null))
            simulation?.cancel()
            if (listening == 0) positioner?.stop()
            _trip.value = Trip.Arrived(t.to)
            return
        }
        if (strayed >= 3) {
            _trip.value = t.copy(progress = p, rerouting = true)
            reroute(t, fix)
            return
        }
        _trip.value = t.copy(progress = p, rerouting = false)
        warn(t.route, p, fix.speed * 3.6)
        announce(t, p, fix.speed)
    }

    private var speeding = false

    /** Said once each time: too fast, an event coming, the zone de danger one enters. */
    private fun warn(route: Route, p: Progress, kmh: Double) {
        val limit = route.speedAt(p.index)
        if (limit != null && kmh > limit + (settings.get(MapsPrefs.tolerance).toIntOrNull() ?: 5)) {
            if (!speeding && settings.get(MapsPrefs.speedAlert)) alert(tx("maps_slow_down"))
            speeding = true
        } else if (limit == null || kmh <= limit) speeding = false
        route.events.firstOrNull { it.at - p.done in 0.0..1_000.0 }?.let {
            if (told.add("event-${(it.at / 100).toInt()}")) alert(tx("maps_event_${it.event.kind.name.lowercase()}"))
        }
        val zone = route.zones.firstOrNull { p.done >= it.from && p.done < it.to } ?: return
        if (told.add("zone-${(zone.from / 100).toInt()}")) alert(tx("maps_danger_zone"))
    }

    /** Each instruction is said far ahead, then close, then on the spot; faster means earlier. */
    private fun announce(t: Trip.Driving, p: Progress, speed: Double) {
        val step = p.next ?: return
        val now = if (t.travel == Travel.Car) maxOf(40.0, speed * 4) else 15.0
        val near = if (t.travel == Travel.Car) maxOf(200.0, speed * 15) else 60.0
        val far = if (t.travel == Travel.Car) maxOf(800.0, speed * 40) else 0.0
        val stage = when {
            p.toNext <= now -> 0
            p.toNext <= near -> 1
            p.toNext <= far && p.toNext > near * 1.6 -> 2
            else -> return
        }
        val key = "${step.at}-$stage"
        if (!told.add(key)) return
        // Having said the closer one, the farther ones are pointless
        for (s in stage..2) told.add("${step.at}-$s")
        guide(spokenInstruction(step, if (stage == 0) null else p.toNext, settings.get(MapsPrefs.units)))
    }

    private fun reroute(t: Trip.Driving, fix: Fix) {
        if (rerouting?.isActive == true || rerouted.elapsedNow().inWholeSeconds < 8 && strayed > 3) return
        rerouting = scope.launch {
            // The stops already passed are not asked again
            val left = t.via.filter { stop ->
                val at = t.route.points.indices.minByOrNull { distance(t.route.points[it], stop.point) } ?: 0
                at > t.progress.index
            }
            try {
                val route = withZones(backend.routes(request(listOf(fix.point) + left.map { it.point } + t.to.point, fix.heading.takeIf { fix.speed > 3 })).first(), t.travel)
                told = mutableSetOf()
                strayed = 0
                val current = _trip.value as? Trip.Driving ?: return@launch
                _trip.value = current.copy(route = route, via = left, progress = progress(route, fix.point), rerouting = false)
                loadSpeeds(route)
                loadEvents()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No network: keep the old route on screen and try again a little later
                delay(8_000)
                strayed = 2
            }
            rerouted = TimeSource.Monotonic.markNow()
        }
    }

    // ── Places kept ───────────────────────────────────────────────────────

    private fun remember(p: Poi) {
        if (!settings.get(MapsPrefs.history)) return
        val kept = settings.get(MapsPrefs.recent).mapNotNull(::readPoi).filter { it.point != p.point }
        settings.put(MapsPrefs.recent, (listOf(p) + kept).take(20).map(::writePoi))
    }
}
