package com.sanobld.suite.maps.nav

import com.sanobld.suite.maps.data.Turn
import com.sanobld.suite.maps.data.straightened
import com.sanobld.suite.maps.data.Step
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.sanobld.suite.maps.data.habitFor
import com.sanobld.suite.maps.data.keep
import com.sanobld.suite.maps.data.habits
import com.sanobld.suite.maps.data.learn
import com.sanobld.suite.maps.data.fixed
import com.sanobld.suite.maps.data.addTrip
import kotlin.time.Clock
import com.sanobld.suite.maps.data.RoadEvent
import com.sanobld.suite.maps.data.EventKind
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
import com.sanobld.suite.maps.data.orderedAlong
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

/** Another route that saves [saved] seconds, to be taken before [until] metres of the present one. */
data class Faster(val route: Route, val saved: Double, val closed: Boolean, val until: Double)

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
        /** A better way round what is ahead, while it can still be taken. */
        val faster: Faster? = null,
    ) : Trip

    data class Arrived(val to: Poi, val metres: Double = 0.0, val seconds: Double = 0.0) : Trip
}

/** Beyond this doubt, in metres, a position does not move the guidance. */
/** Metres a second from which a turn is told from far: motorways and fast roads. */
private const val FAST = 19.0
const val ROUGH_FIX = 80f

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
    private val live: LiveLink? = null,
    /** A second link, for a convoy. */
    private val newLink: () -> LiveLink? = { null },
    /** Where the long sums are made, so that the screen does not wait for them. */
    private val heavy: CoroutineContext = Dispatchers.Default,
) {
    /** The trip shared live: its address and how many are watching. */
    data class Sharing(val link: String, val viewers: Int = 0)

    private val _sharing = MutableStateFlow<Sharing?>(null)
    val sharing: StateFlow<Sharing?> = _sharing
    val canShareLive: Boolean get() = live != null
    private var following: Job? = null

    /** Opens the link and keeps those watching up to date until the trip ends, twelve hours at most. */
    fun shareLive(): String? {
        _sharing.value?.let { return it.link }
        val link = live ?: return null
        if (_trip.value !is Trip.Driving) return null
        val id = liveId()
        val address = "$LIVE_PAGE#$id"
        link.open(id) { n -> _sharing.update { it?.copy(viewers = n) } }
        _sharing.value = Sharing(address)
        following = scope.launch {
            var sent: List<LatLon>? = null
            var ticks = 0
            while (ticks++ < 12 * 60 * 30) {
                val t = _trip.value as? Trip.Driving ?: break
                if (sent !== t.route.points) {
                    sent = t.route.points
                    link.route(liveRoute(t.route.points))
                }
                val fix = _position.value
                link.position(livePosition(fix?.point ?: t.progress.on, t.to.name, t.progress.remaining, Clock.System.now().toEpochMilliseconds() + (t.progress.secondsLeft * 1000).toLong()))
                delay(2_000)
            }
            stopSharing()
        }
        return address
    }

    fun stopSharing() {
        if (_sharing.value == null) return
        _sharing.value = null
        live?.close()
        following?.cancel()
        following = null
    }

    /** The other cars of a convoy, when in one. */
    val convoy = Convoy(newLink, scope) {
        val t = _trip.value as? Trip.Driving
        (_position.value?.point ?: t?.progress?.on)?.let { Here(it, _position.value?.heading, t?.to?.name.orEmpty(), t?.route?.points.orEmpty()) }
    }

    private var zones: DangerZones? = null

    /** The route with its zones de danger, for those who drive. */
    private suspend fun withZones(route: Route, travel: Travel): Route {
        if (travel == Travel.Walk) return route.copy(points = straightened(route.points), zones = emptyList())
        if (travel != Travel.Car || !settings.get(MapsPrefs.dangers)) return route.copy(zones = emptyList())
        // Reading the list and laying the zones on a long route take a moment: never on the thread of the screen
        val all = zones ?: try {
            val list = cameras()
            withContext(heavy) { DangerZones(list) }.also { zones = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return route
        }
        return withContext(heavy) { route.copy(zones = all.on(route)) }
    }

    val offline = OfflineMaps(backend, folder?.let { "$it-offline" }, settings, scope)
    val tiles = TileStore<TileData>(backend, folder, ::readTile, scope, screen, downloaded = offline.folder)
    /** Aerial pictures of the IGN, for the satellite face of the map. */
    val pictures = TileStore<ImageBitmap>(
        backend, folder?.let { "$it-sat" }, { it.decodeToImageBitmap() }, scope, screen,
        address = { "https://data.geopf.fr/wmts?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0&LAYER=ORTHOIMAGERY.ORTHOPHOTOS&STYLE=normal&TILEMATRIXSET=PM&FORMAT=image/jpeg&TILEMATRIX=${it.z}&TILEROW=${it.y}&TILECOL=${it.x}" },
        extension = "jpg",
    )

    /** Live speeds drawn over the map, with the person's key. Kept a few minutes only. */
    val flow = TileStore<ImageBitmap>(
        backend, null, { it.decodeToImageBitmap() }, scope, screen,
        address = { "https://api.tomtom.com/traffic/map/4/tile/flow/relative0/${it.z}/${it.x}/${it.y}.png?tileSize=256&key=${settings.get(MapsPrefs.trafficKey)}" },
        extension = "png",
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
        // A convoy goes on being told where this car is
        if (listening == 0 && _trip.value !is Trip.Driving && convoy.state.value == null) {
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

    // What the trip under way has covered, counted from the positions themselves
    private var driven = 0.0
    private var since: TimeSource.Monotonic.ValueTimeMark? = null
    private var counted: LatLon? = null

    private fun count(fix: Fix) {
        val t = _trip.value as? Trip.Driving ?: return
        if (t.simulated || fix.accuracy > 50f) return
        val from = counted
        // Standing still, a receiver wanders: only what is moved at some speed counts
        if (from == null || fix.speed > 1) {
            val step = from?.let { distance(it, fix.point) } ?: 0.0
            if (step < 500) driven += step
            counted = fix.point
        }
    }

    /** Ends the count of the trip and adds it to the statistics. */
    private fun keepCount(): Pair<Double, Double> {
        val metres = driven
        val seconds = since?.elapsedNow()?.inWholeSeconds?.toDouble() ?: 0.0
        since = null
        counted = null
        driven = 0.0
        if (metres > 100 && travel == Travel.Car && settings.get(MapsPrefs.keepStats)) {
            settings.addTrip(Clock.System.now().toString().take(7), metres, seconds)
        }
        return metres to seconds
    }

    fun onFix(fix: Fix) {
        count(fix)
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

    /** A stop chosen along the way shown: placed in the order the road meets it. */
    fun addStopAlong(stop: Poi) {
        val t = _trip.value as? Trip.Planning ?: return
        val route = t.routes.getOrNull(t.chosen) ?: return addStop(stop)
        _trip.value = t.copy(via = orderedAlong(route, t.via, stop), busy = true)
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
                _trip.value = now.copy(via = via, route = route, progress = progress(route, from), rerouting = false, faster = null)
                loadSpeeds(route)
                loadEvents()
                loadFixed()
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
        calm = settings.get(MapsPrefs.bikeCalm),
        flat = settings.get(MapsPrefs.bikeFlat),
        noStairs = settings.get(MapsPrefs.walkNoStairs),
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
                var found = backend.routes(request)
                // The usual way first, once it has been taken twice
                val habit = if (request.travel == Travel.Car && t.via.isEmpty() && settings.get(MapsPrefs.learn)) habitFor(settings.habits(), start, t.to.point) else null
                if (habit != null && habit.times >= 2) {
                    val mine = try {
                        backend.routes(request.copy(through = habit.via)).firstOrNull()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (mine != null) found = listOf(mine.copy(usual = true)) + found
                }
                t.copy(routes = found.map { withZones(it, request.travel) }, chosen = 0, busy = false, problem = null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                t.copy(routes = emptyList(), busy = false, problem = if (e is NoRouteException) Problem.NoRoute else Problem.Offline)
            }
            loadEvents()
            // Loaded while the routes are read, so that nothing is left to load when setting off
            warmVoice()
        }
    }

    private fun warmVoice() {
        if (!settings.get(MapsPrefs.voice)) return
        val language = LocaleManager.code.value
        val neural = Voices.ready(settings.get(MapsPrefs.voiceModel), language)
        if (neural != null) Voices.packs?.warm(neural) else speaker?.warm(language)
    }

    // ── Guidance ──────────────────────────────────────────────────────────

    private var told = mutableSetOf<String>()
    /** What the news said last, and the fixed things of the road: together they are the events of a route. */
    private var lastNews: List<RoadEvent> = emptyList()
    private var fixedThings: List<RoadEvent> = emptyList()
    /** Where the car actually went on this drive, and what had been proposed at its start. */
    private val trace = mutableListOf<LatLon>()
    private var proposed: List<LatLon> = emptyList()
    /** Metres of the route up to which speed bumps were asked. */
    private var fixedTo = 0.0

    private fun loadFixed() {
        val t = _trip.value as? Trip.Driving ?: return
        if (t.travel == Travel.Walk || !settings.get(MapsPrefs.bumps)) return
        val done = t.progress.done
        fixedTo = done + 25_000
        scope.launch {
            val ahead = t.route.points.drop(t.progress.index)
            var found = backend.calming(ahead)
            // The public servers are often busy: asked again a little later, while still on this route
            var tries = 0
            while (found == null && tries++ < 3) {
                delay(30_000L * tries)
                if ((_trip.value as? Trip.Driving)?.route?.points !== t.route.points) return@launch
                found = backend.calming(ahead)
            }
            if (found.isNullOrEmpty()) return@launch
            fixedThings = found
            _trip.update { now -> if (now is Trip.Driving) now.copy(route = now.route.copy(events = eventsOn(now.route, lastNews + fixedThings))) else now }
        }
    }
    private var strayed = 0
    private var rerouted = TimeSource.Monotonic.markNow()
    private var rerouting: Job? = null

    /** Starts the guidance on the chosen route. Started far from it, the way is computed again from here. */
    fun start() {
        val t = _trip.value as? Trip.Planning ?: return
        val route = t.routes.getOrNull(t.chosen) ?: return
        // Public transport is followed on its list of parts, not guided turn by turn
        if (route.legs.isNotEmpty()) return
        remember(t.to)
        told = mutableSetOf()
        strayed = 0
        _trip.value = Trip.Driving(t.to, t.via, route, progress(route, route.points.first()), travel, simulated = false)
        positioner?.background(true)
        guide(spokenInstruction(route.steps.firstOrNull(), null))
        loadSpeeds(route)
        turnedDown.clear()
        fixedThings = emptyList()
        loadFixed()
        trace.clear()
        // A habit taken again is judged against the route the service would have given
        proposed = (t.routes.firstOrNull { !it.usual } ?: route).points
        driven = 0.0
        counted = null
        since = TimeSource.Monotonic.markNow()
        watchTraffic()
        // Asked again on leaving: the routes may have waited on the screen
        if (settings.get(MapsPrefs.trafficKey).isNotEmpty()) loadEvents()
        restart()
    }

    /** Adds the works, accidents and jams to the routes shown or driven, when they arrive. */
    private fun loadEvents() {
        if (travel != Travel.Car || !settings.get(MapsPrefs.events)) return
        scope.launch {
            val key = settings.get(MapsPrefs.trafficKey)
            val ahead = when (val t = _trip.value) {
                is Trip.Driving -> t.route.points.drop(t.progress.index)
                is Trip.Planning -> t.routes.getOrNull(t.chosen)?.points.orEmpty()
                else -> emptyList()
            }
            val news = key.takeIf { it.isNotEmpty() }?.let { backend.traffic(it, ahead) } ?: backend.events()
            lastNews = news
            _trip.update { t ->
                when (t) {
                    is Trip.Planning -> t.copy(routes = t.routes.map { it.copy(events = eventsOn(it, news)) })
                    is Trip.Driving -> eventsOn(t.route, news + fixedThings).let { found ->
                        val route = t.route.copy(events = found)
                        // The time of arrival counts the jam at once, without waiting for the next position
                        t.copy(route = route, progress = progress(route, t.progress.on, t.progress.index))
                    }
                    else -> t
                }
            }
            lookRound(news)
        }
    }

    private var watching: Job? = null
    private val turnedDown = mutableListOf<LatLon>()

    /** While driving with live traffic, asked again every three minutes. */
    private fun watchTraffic() {
        watching?.cancel()
        if (settings.get(MapsPrefs.trafficKey).isEmpty()) return
        watching = scope.launch {
            while (true) {
                delay(180_000)
                if (_trip.value !is Trip.Driving) break
                loadEvents()
            }
        }
    }

    /**
     * A closed road or a long jam ahead, still far enough to leave before it: the way round is computed, and
     * offered only if it parts from this one far enough ahead to be taken calmly.
     */
    private suspend fun lookRound(news: List<RoadEvent>) {
        val t = _trip.value as? Trip.Driving ?: return
        val speed = _position.value?.speed ?: 0.0
        val done = t.progress.done
        val blocking = t.route.events.filter {
            (it.event.kind == EventKind.Closure && it.event.live || it.event.delay >= 180) &&
                it.at - done > maxOf(300.0, speed * 20) && turnedDown.none { p -> distance(p, it.point) < 200 }
        }
        if (blocking.isEmpty()) return
        val from = _position.value?.point ?: t.progress.on
        val stops = t.via.map { it.point } + t.to.point
        val round = try {
            backend.routes(request(listOf(from) + stops, _position.value?.heading).copy(around = blocking.map { it.point })).first()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        val other = withZones(round, t.travel).let { it.copy(events = eventsOn(it, news)) }
        val now = _trip.value as? Trip.Driving ?: return
        if (now.route.points !== t.route.points) return
        val closed = blocking.any { it.event.kind == EventKind.Closure }
        // Counted again here: the last position may be older than the jam
        val saved = progress(now.route, now.progress.on, now.progress.index).secondsLeft - other.expected
        if (!closed && saved < 120) return
        // Where the two ways part, along the new one
        val parts = other.points.indices.firstOrNull { progress(now.route, other.points[it], now.progress.index).off > 40 } ?: return
        if (other.along[parts] < maxOf(150.0, speed * 10)) return
        val until = progress(now.route, other.points[parts], now.progress.index).done - maxOf(50.0, speed * 4)
        _trip.value = now.copy(faster = Faster(other, saved, closed, until))
        alert(tx(if (closed) "maps_faster_closed" else "maps_faster_said"))
    }

    fun takeFaster() {
        val t = _trip.value as? Trip.Driving ?: return
        val faster = t.faster ?: return
        told = mutableSetOf()
        strayed = 0
        _trip.value = t.copy(route = faster.route, progress = progress(faster.route, _position.value?.point ?: t.progress.on), faster = null)
        loadSpeeds(faster.route)
    }

    fun refuseFaster() {
        val t = _trip.value as? Trip.Driving ?: return
        turnedDown += t.route.events.filter { it.event.delay >= 180 || it.event.kind == EventKind.Closure }.map { it.point }
        _trip.value = t.copy(faster = null)
    }

    /** The route while driving, computed again: after a change of what is avoided. */
    fun redo() {
        val t = _trip.value as? Trip.Driving ?: return
        through(t, t.via)
    }

    /** Drives the guidance along its route without moving: for Android Auto's check of a navigation app, and trial builds. */
    fun simulate() {
        val t = _trip.value as? Trip.Driving ?: return
        positioner?.stop()
        _trip.value = t.copy(simulated = true)
        simulation?.cancel()
        simulation = scope.launch {
            var done = (_trip.value as Trip.Driving).progress.done
            var route = (_trip.value as Trip.Driving).route
            var i = 0
            var speed = 0.0
            while (true) {
                val now = _trip.value as? Trip.Driving ?: break
                if (now.route.points !== route.points) {
                    done = 0.0
                    i = 0
                }
                // Taken again at each second: the speed limits come after the route itself
                route = now.route
                while (i < route.points.lastIndex - 1 && route.along[i + 1] <= done) i++
                val a = route.points[i]
                val b = route.points[i + 1]
                val length = route.along[i + 1] - route.along[i]
                val f = if (length > 0) ((done - route.along[i]) / length).coerceIn(0.0, 1.0) else 0.0
                val wanted = when (now.travel) {
                    Travel.Car -> route.drivingSpeed(i)
                    Travel.Bike -> 5.0
                    Travel.Walk, Travel.Transit -> 1.4
                }
                // Gathers speed and brakes as a car does, then holds the limit exactly
                speed = if (speed == 0.0) wanted else speed + (wanted - speed).coerceIn(-4.0, 2.5)
                onFix(Fix(com.sanobld.suite.maps.data.between(a, b, f), bearing(a, b), speed, 5f))
                if (done >= route.length) break
                delay(1000)
                done = (done + speed).coerceAtMost(route.length)
            }
        }
    }

    fun stop() {
        if (_trip.value is Trip.Driving) keepCount()
        stopSharing()
        watching?.cancel()
        simulation?.cancel()
        rerouting?.cancel()
        planning?.cancel()
        speaker?.stop()
        // The voice and its memory are given back once the trip is over
        Voices.packs?.rest()
        val wasSimulated = (_trip.value as? Trip.Driving)?.simulated == true
        _trip.value = Trip.None
        positioner?.background(false)
        if (wasSimulated) {
            _position.value = null
            if (listening > 0) restart()
        }
        if (listening == 0) positioner?.stop()
    }

    private fun loadSpeeds(route: Route) {
        scope.launch {
            val speeds = withContext(heavy) { backend.speeds(route, travel) }
            if (speeds.isEmpty()) return@launch
            // With the limits of the road known, the zones of motorways are as long as they must be
            val faster = withZones(route.copy(speeds = speeds), travel)
            _trip.update { t ->
                if (t is Trip.Driving && t.route.points === route.points) t.copy(route = t.route.copy(speeds = speeds, zones = faster.zones)) else t
            }
        }
    }

    private fun say(text: String) {
        speaker?.soft(settings.get(MapsPrefs.softVoice))
        if (text.isEmpty() || !settings.get(MapsPrefs.voice)) return
        val language = LocaleManager.code.value
        val chosen = Voices.ready(settings.get(MapsPrefs.voiceModel), language)
        val said = spokenText(text, language)
        if (chosen == null) speaker?.speak(said, language)
        else Voices.packs?.speak(chosen, spokenNumbers(said, language), language, if (settings.get(MapsPrefs.softVoice)) 0.45f else 1f) { speaker?.speak(said, language) }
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
        speaker?.soft(settings.get(MapsPrefs.softVoice))
        speaker?.chime()
        scope.launch {
            delay(350)
            // A turn being said is not cut: the alert waits for its end
            guided?.let { delay((3_500 - it.elapsedNow().inWholeMilliseconds).coerceAtLeast(0)) }
            say(text)
        }
    }

    private fun drive(t: Trip.Driving, fix: Fix) {
        if (!t.simulated && t.travel == Travel.Car && settings.get(MapsPrefs.learn) && fix.accuracy < 40f &&
            (trace.isEmpty() || distance(trace.last(), fix.point) > 60) && trace.size < 3_000
        ) trace += fix.point
        // A rough position (between tall buildings, leaving a tunnel) says nothing about the road: waited out
        if (!t.simulated && fix.accuracy > ROUGH_FIX) return
        val p = progress(t.route, fix.point, t.progress.index)
        val tolerance = (if (t.travel == Travel.Walk) 35.0 else 50.0) + fix.accuracy.coerceAtMost(50f)
        // Going straight on where the road leaves: off and heading elsewhere is told sooner than a blurred position
        val road = bearing(t.route.points[p.index], t.route.points[p.index + 1])
        val away = fix.speed > 5 && p.off > 30 && fix.heading?.let { kotlin.math.abs((it - road + 540) % 360 - 180) > 35 } == true
        strayed = if (p.off > tolerance || away) strayed + 1 else 0

        if (p.remaining < (if (t.travel == Travel.Car) 35 else 15) && p.off <= tolerance) {
            guide(spokenInstruction(t.route.steps.lastOrNull(), null))
            simulation?.cancel()
            if (listening == 0) positioner?.stop()
            stopSharing()
            if (trace.size > 5 && t.via.isEmpty()) settings.keep(learn(settings.habits(), trace, t.to.point, proposed))
            trace.clear()
            val (metres, seconds) = keepCount()
            _trip.value = Trip.Arrived(t.to, metres, seconds)
            positioner?.background(false)
            return
        }
        if (strayed >= 3) {
            _trip.value = t.copy(progress = p, rerouting = true)
            reroute(t, fix)
            return
        }
        _trip.value = t.copy(progress = p, rerouting = false, faster = t.faster?.takeIf { p.done < it.until })
        if (p.done > fixedTo - 5_000 && fixedTo < t.route.length) loadFixed()
        warn(t.route, p, fix.speed * 3.6)
        announce(t, p, fix.speed)
    }

    private var speeding = false

    /** Said once each time: too fast, an event coming, the zone de danger one enters. */
    private fun warn(route: Route, p: Progress, kmh: Double) {
        val limit = route.speedAt(p.index)
        if (limit != null && kmh > limit + (settings.get(MapsPrefs.tolerance).toIntOrNull() ?: 5)) {
            if (!speeding) when (settings.get(MapsPrefs.speedWarn)) {
                "voice" -> alert(tx("maps_slow_down"))
                // Only the soft sound, even with the voice off
                "sound" -> speaker?.chime()
            }
            speeding = true
        } else if (limit == null || kmh <= limit) speeding = false
        route.events.firstOrNull { !it.event.kind.fixed && it.at - p.done in 0.0..1_000.0 }?.let {
            if (told.add("event-${(it.at / 100).toInt()}")) alert(tx("maps_event_${it.event.kind.name.lowercase()}"))
        }
        // A speed bump is only worth a soft sound just before it, a level crossing its words
        route.events.firstOrNull { it.event.kind.fixed && it.at - p.done in 0.0..120.0 }?.let {
            if (told.add("fixed-${(it.at / 20).toInt()}")) {
                if (it.event.kind == EventKind.Crossing) alert(tx("maps_event_crossing"))
                else if (settings.get(MapsPrefs.voice)) speaker?.chime()
            }
        }
        val zone = route.zones.firstOrNull { p.done >= it.from && p.done < it.to } ?: return
        if (told.add("zone-${(zone.from / 100).toInt()}")) alert(tx("maps_danger_zone"))
    }

    private var prepared = ""

    private fun prepare(text: String) {
        val language = LocaleManager.code.value
        val chosen = Voices.ready(settings.get(MapsPrefs.voiceModel), language) ?: return
        val said = spokenNumbers(spokenText(text, language), language)
        if (said == prepared) return
        prepared = said
        Voices.packs?.prepare(chosen, said, language)
    }

    /** Each instruction is said far ahead, then close, then on the spot; faster means earlier. */
    private fun announce(t: Trip.Driving, p: Progress, speed: Double) {
        val step = p.next ?: return
        val now = if (t.travel == Travel.Car) maxOf(40.0, speed * 4) else 15.0
        val near = if (t.travel == Travel.Car) maxOf(200.0, speed * 15) else 60.0
        // Far ahead only on fast roads, and never when the voice is to say little
        val brief = settings.get(MapsPrefs.briefVoice)
        val far = if (t.travel == Travel.Car && speed > FAST && !brief) maxOf(800.0, speed * 40) else 0.0
        // Going on as before needs no words then
        if (brief && (step.turn == Turn.Straight || step.turn == Turn.Merge)) return
        // The natural voice takes a moment to make a sentence: the next one is made before it is needed
        if (settings.get(MapsPrefs.voice) && !settings.get(MapsPrefs.alertsOnly)) {
            val coming = when {
                p.toNext > far && far > 0 -> far
                p.toNext > near -> near
                else -> null
            }
            if (coming == null || p.toNext - coming < coming * 0.5) prepare(sentence(step, coming, lane = coming == near) + if (coming == null) next(t, p) else "")
        }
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
        // Told at the very distance that was prepared, when it is that close to it
        val at = if (stage == 1) near else far
        val told = if (p.toNext > at * 0.85 && p.toNext <= at) at else p.toNext
        guide(sentence(step, if (stage == 0) null else told, lane = stage == 1) + if (stage == 0) next(t, p) else "")
    }

    /** Said with a turn when the following one comes at once: there is no time to tell it on its own. */
    private fun next(t: Trip.Driving, p: Progress): String {
        val step = p.next ?: return ""
        val after = p.after?.takeIf { it.turn != Turn.Arrive } ?: return ""
        if (t.route.along[after.at] - t.route.along[step.at] > if (t.travel == Travel.Car) 90.0 else 30.0) return ""
        return ". ${tx("maps_then")} ${spokenInstruction(after, null)}"
    }

    /** The instruction, and on the way to it the side of the road to be on. */
    private fun sentence(step: Step, metres: Double?, lane: Boolean): String {
        val brief = settings.get(MapsPrefs.briefVoice)
        val said = spokenInstruction(step, metres, settings.get(MapsPrefs.units), brief)
        val side = step.side.takeIf { lane && !brief } ?: return said
        return "${said.trimEnd('.', '。')}. ${tx("maps_lane_$side")}"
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
                _trip.value = current.copy(route = route, via = left, progress = progress(route, fix.point), rerouting = false, faster = null)
                loadSpeeds(route)
                loadEvents()
                loadFixed()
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

/** The speed of the simulated car on the segment [i], in m/s: the limit, else the one before, else the average of the route. */
internal fun Route.drivingSpeed(i: Int): Double {
    val kmh = speedAt(i) ?: speeds.lastOrNull { it.to <= i }?.kmh
    return if (kmh != null) kmh / 3.6 else (if (seconds > 0) metres / seconds else 13.9).coerceIn(8.0, 36.0)
}
