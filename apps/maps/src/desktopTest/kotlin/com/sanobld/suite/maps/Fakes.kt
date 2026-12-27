package com.sanobld.suite.maps

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.maps.data.Backend
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.Weather
import com.sanobld.suite.maps.data.Sky
import com.sanobld.suite.maps.data.Review
import com.sanobld.suite.maps.data.RoadEvent
import com.sanobld.suite.maps.data.EventKind
import com.sanobld.suite.maps.data.Fuel
import com.sanobld.suite.maps.data.parseFuel
import com.sanobld.suite.maps.data.parseTransit
import com.sanobld.suite.maps.data.NoRouteException
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.RouteRequest
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.data.parseIgnPlaces
import com.sanobld.suite.maps.data.parseSpeeds
import com.sanobld.suite.maps.data.parseValhalla
import com.sanobld.suite.maps.nav.Fix
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files

fun resource(name: String): String = checkNotNull(object {}.javaClass.getResource("/$name")) { name }.readText()
fun bytes(name: String): ByteArray = checkNotNull(object {}.javaClass.getResource("/$name")) { name }.readBytes()

/** A real route in Lyon, as the service gave it. */
fun lyon(): List<Route> = parseValhalla(resource("valhalla-lyon.json"))

val Start = Poi("Place des Terreaux", "69001 Lyon", LatLon(45.7640, 4.8357))
val Goal = Poi("Part-Dieu", "69003 Lyon", LatLon(45.7500, 4.8500))

class FakeBackend : Backend {
    var fail: Exception? = null
    val asked = mutableListOf<RouteRequest>()
    /** Real tiles: the pictures of the tests may take them from a folder given with -Dsuite.tiles. */
    val folder = System.getProperty("suite.tiles")

    override suspend fun search(query: String, near: LatLon?, language: String): List<Poi> {
        fail?.let { throw it }
        return if (query.startsWith("tour", true)) parseIgnPlaces(resource("ign-search.json")) else emptyList()
    }
    override suspend fun reverse(point: LatLon): Poi = Poi("12 Rue de la République", "69002 Lyon", point)
    override suspend fun nearby(kind: PlaceKind, around: LatLon, fuel: Fuel) =
        if (kind == PlaceKind.Fuel) parseFuel(resource("fuel-lyon.json"), fuel) else listOf(Poi("Parking", "69002 Lyon", LatLon(45.76, 4.836), "parking"))
    override suspend fun routes(request: RouteRequest): List<Route> {
        asked += request
        fail?.let { throw it }
        if (request.travel == Travel.Transit) return parseTransit(resource("transit-lyon.json"))
        routed?.let { return it(request) }
        return lyon().ifEmpty { throw NoRouteException() }
    }
    override suspend fun speeds(route: Route, travel: Travel) = parseSpeeds(resource("speeds-lyon.json"), route.points.size)
    override suspend fun weather(point: LatLon) = listOf(Weather(7, Sky.PartCloudy, 12, 0.0, "2026-12-24T12:00:00Z"))
    override suspend fun reviews(place: Poi) = listOf(Review(4.5, "Très belle vue, à faire au coucher du soleil.", "Renard", 1_790_000_000))
    /** Works on the route of the tests. */
    override suspend fun events(): List<RoadEvent> = listOf(
        RoadEvent(EventKind.Works, listOf(lyon().first().points.let { it[it.size * 2 / 3] }), "N6", "Chantier de nuit"),
    )
    var jams: List<RoadEvent>? = null
    var routed: ((RouteRequest) -> List<Route>)? = null
    override suspend fun traffic(key: String, ahead: List<LatLon>) = jams
    var bumps: List<RoadEvent> = emptyList()
    override suspend fun heights(points: List<LatLon>) = List(40) { 170.0 + 25 * kotlin.math.sin(it / 6.0) }
    override suspend fun calming(ahead: List<LatLon>) = bumps
    override suspend fun tileTemplate() = "{z}-{x}-{y}"
    override suspend fun tile(url: String): ByteArray? = folder?.let { File(it, "$url.pbf") }?.takeIf { it.exists() }?.readBytes()
}

class FakePositioner : Positioner {
    var granted = true
    var listener: ((Fix) -> Unit)? = null
    override fun allowed() = granted
    override fun start(precise: Boolean, onFix: (Fix) -> Unit) { listener = onFix }
    override fun stop() { listener = null }
}

class FakeCompass : Compass {
    var listener: ((Double) -> Unit)? = null
    override fun start(onHeading: (Double) -> Unit) { listener = onHeading }
    override fun stop() { listener = null }
}

class FakeSpeaker : Speaker {
    val said = mutableListOf<String>()
    override fun speak(text: String, language: String) { said += text }
    override fun stop() {}
    var chimes = 0
    override fun chime() { chimes++ }
}

fun freshSettings(): SettingsStore {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val file = File(Files.createTempDirectory("maps").toFile(), "s.preferences_pb").toOkioPath()
    return runBlocking { SettingsStore.create(PreferenceDataStoreFactory.createWithPath(scope = scope) { file }, scope) }
}
