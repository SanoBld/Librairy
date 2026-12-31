package com.sanobld.suite.maps.data

import io.ktor.http.parameters
import io.ktor.client.request.forms.submitForm
import com.sanobld.suite.core.AppJson
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.asArray
import com.sanobld.suite.core.bool
import com.sanobld.suite.core.double
import com.sanobld.suite.core.get
import com.sanobld.suite.core.int
import com.sanobld.suite.core.parseJson
import com.sanobld.suite.core.path
import com.sanobld.suite.core.text
import com.sanobld.suite.core.tx
import kotlin.time.Clock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import io.ktor.http.encodeURLPathPart
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.time.TimeSource

/** Where the data comes from. The tests give their own. */
interface Backend {
    suspend fun search(query: String, near: LatLon?, language: String): List<Poi>
    suspend fun reverse(point: LatLon): Poi?
    /** Places of one kind around a point, nearest first. */
    suspend fun nearby(kind: PlaceKind, around: LatLon, fuel: Fuel = Fuel.Gazole): List<Poi>
    suspend fun details(place: Poi): Details? = null
    suspend fun streetPhoto(point: LatLon): StreetPhoto? = null
    /** The hours ahead at a place, empty when unknown. */
    suspend fun weather(point: LatLon): List<Weather> = emptyList()
    suspend fun reviews(place: Poi): List<Review> = emptyList()
    /** The article told by the tag "fr:Title". */
    suspend fun article(tag: String): Article? = null
    suspend fun bytes(url: String): ByteArray? = null
    /** Speed bumps and level crossings along the road ahead; null when nobody answered. */
    suspend fun calming(ahead: List<LatLon>): List<RoadEvent>? = emptyList()
    /** A small picture of a known place, from Wikipedia; null when there is none. */
    suspend fun thumbnail(place: Poi, language: String): ByteArray? = null
    /** The heights along a route, in metres; empty when unknown. */
    suspend fun heights(points: List<LatLon>): List<Double> = emptyList()
    /** Works and accidents now on the national roads of France. */
    suspend fun events(): List<RoadEvent> = emptyList()

    /** Live traffic around the road ahead, with the person's own TomTom key. Null when it cannot be had. */
    suspend fun traffic(key: String, ahead: List<LatLon>): List<RoadEvent>? = null
    /** Small pictures of the street around a place. */
    suspend fun streetPhotos(point: LatLon): List<StreetPhoto> = listOfNotNull(streetPhoto(point))
    /** The best route first. Never empty: throws when there is none. */
    suspend fun routes(request: RouteRequest): List<Route>
    suspend fun speeds(route: Route, travel: Travel): List<SpeedSpan>
    /** Address of the tiles with {z}, {x}, {y}. */
    suspend fun tileTemplate(): String
    suspend fun tile(url: String): ByteArray?
}

class NoRouteException : Exception("no route")

/** Internet client of this system. */
internal expect fun platformHttpClient(): HttpClient

/**
 * The real services, all free and without a key: OpenFreeMap (map), IGN Géoplateforme (addresses and places in
 * France, routes in France when the other service fails), Open-Meteo (towns of the world), Valhalla of FOSSGIS
 * (routes and speed limits).
 */
class OnlineBackend : Backend {
    private val client by lazy {
        platformHttpClient().config {
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = 30_000
            }
        }
    }

    private fun agent() = "LibrairyMap/$SUITE_VERSION (+https://github.com/SanoBld/Librairy)"

    private suspend fun get(url: String, vararg params: Pair<String, Any>): String = body(
        client.get(url) {
            header(HttpHeaders.UserAgent, agent())
            for ((k, v) in params) parameter(k, v)
        },
    )

    private suspend fun body(r: HttpResponse): String {
        if (!r.status.isSuccess()) throw IllegalStateException("HTTP ${r.status.value}")
        return r.bodyAsText()
    }

    /** The public Valhalla server asks for one request per second at most. */
    private val gate = Mutex()
    private var last = TimeSource.Monotonic.markNow()
    private var first = true

    private suspend fun valhalla(path: String, json: String): String = gate.withLock {
        val wait = 1_100 - last.elapsedNow().inWholeMilliseconds
        if (!first && wait > 0) delay(wait)
        first = false
        try {
            val r = client.post("https://valhalla1.openstreetmap.de/$path") {
                header(HttpHeaders.UserAgent, agent())
                header("X-Client-Id", "librairy-gps")
                contentType(ContentType.Application.Json)
                setBody(json)
            }
            // 400: the service answered, and there is no way between these points
            if (r.status.value == 400) throw NoRouteException()
            body(r)
        } finally {
            last = TimeSource.Monotonic.markNow()
        }
    }

    private suspend fun <T> quietly(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override suspend fun search(query: String, near: LatLon?, language: String): List<Poi> {
        val france = quietly {
            val params = mutableListOf<Pair<String, Any>>("q" to query, "index" to "address,poi", "limit" to 8, "autocomplete" to 1)
            if (near != null) {
                params += "lat" to near.lat
                params += "lon" to near.lon
            }
            parseIgnPlaces(get("https://data.geopf.fr/geocodage/search", *params.toTypedArray()))
        }
        // Towns of the whole world, after what France knows
        val world = quietly {
            parseTowns(get("https://geocoding-api.open-meteo.com/v1/search", "name" to query, "count" to 5, "language" to language))
        }
        // Where France has nothing to say, the search of OpenStreetMap by Komoot
        val elsewhere = if (france.isNullOrEmpty()) quietly {
            val params = mutableListOf<Pair<String, Any>>("q" to query, "limit" to 8)
            if (near != null) {
                params += "lat" to near.lat
                params += "lon" to near.lon
            }
            parsePhoton(get("https://photon.komoot.io/api/", *params.toTypedArray()))
        } else null
        if (france == null && world == null && elsewhere == null) throw IllegalStateException("offline")
        // A big town asked by its name ("Barcelone") comes before the French hamlets of the same name
        val town = world?.firstOrNull()?.takeIf { it.name.equals(query.trim(), ignoreCase = true) }
        // Shops, restaurants... around, by their name
        val close = near?.let { at ->
            val words = query.trim()
            val found = mutableListOf<Poi>()
            for (ring in 0..2) for (square in squaresAround(at, ring)) {
                found += quietly { places(square) }.orEmpty().filter { answers(it.name, words) }
            }
            found.sortedBy { distance(at, it.point) }.take(6)
        }.orEmpty()
        return (listOfNotNull(town) + close + france.orEmpty() + elsewhere.orEmpty() + world.orEmpty()).distinctBy { it.name to it.point }
    }

    override suspend fun reverse(point: LatLon): Poi? = quietly {
        parseIgnPlaces(get("https://data.geopf.fr/geocodage/reverse", "lat" to point.lat, "lon" to point.lon, "index" to "address", "limit" to 1))
            .firstOrNull()?.copy(point = point)
    } ?: quietly {
        parsePhoton(get("https://photon.komoot.io/reverse", "lat" to point.lat, "lon" to point.lon, "limit" to 1)).firstOrNull()?.copy(point = point)
    }

    override suspend fun nearby(kind: PlaceKind, around: LatLon, fuel: Fuel): List<Poi> {
        if (kind == PlaceKind.BikeShare) return bikes(around)
        // The official prices know the stations of France; elsewhere the map shows them
        if (kind == PlaceKind.Fuel) {
            val official = quietly {
                parseFuel(
                    get(
                        "https://data.economie.gouv.fr/api/explore/v2.1/catalog/datasets/prix-des-carburants-en-france-flux-instantane-v2/records",
                        "where" to "within_distance(geom, geom'POINT(${around.lon} ${around.lat})', 10km)",
                        "limit" to 80,
                    ),
                    fuel,
                )
            }.orEmpty()
            if (official.isNotEmpty()) return official.sortedBy { distance(around, it.point) }.take(30)
        }
        // The national list of chargers says their power; elsewhere the map shows them
        if (kind == PlaceKind.Charging) {
            val near = quietly { chargers(around, 0.02, 0) }.orEmpty()
            // Few close by: the fast ones farther, for those on the road
            val far = if (near.size < 8) quietly { chargers(around, 0.15, 50) }.orEmpty() else emptyList()
            val official = (near + far).distinctBy { it.detail to it.point }
            if (official.isNotEmpty()) return official.sortedBy { distance(around, it.point) }.take(30)
        }
        // IGN ranks by the words first: many answers are asked, then the nearest are kept
        if (kind == PlaceKind.Rest) {
            return parseIgnPlaces(
                get("https://data.geopf.fr/geocodage/search", "q" to "aire", "index" to "poi", "category" to "aire de repos ou de service", "lat" to around.lat, "lon" to around.lon, "limit" to 50),
            ).map { it.copy(kind = kind.key) }.sortedBy { distance(around, it.point) }.take(20)
        }
        val found = mutableListOf<Poi>()
        var answered = false
        // Farther while there are too few, up to about 6 km
        for (ring in 0..3) {
            for (square in squaresAround(around, ring)) {
                val places = quietly { places(square) } ?: continue
                answered = true
                found += places.filter { it.kind == kind.key }
            }
            if (found.size >= 15 && ring >= 1) break
        }
        if (!answered) throw IllegalStateException("offline")
        val near = found.sortedBy { distance(around, it.point) }.take(30)
        // Without a name, the street tells them apart
        return coroutineScope {
            near.mapIndexed { i, p ->
                async { if (i < 8 && p.name.isEmpty()) p.copy(detail = quietly { reverse(p.point) }?.let { it.name.ifEmpty { it.detail } }.orEmpty()) else p }
            }.awaitAll()
        }
    }

    private suspend fun chargers(around: LatLon, degrees: Double, fromKw: Int): List<Poi> = parseChargers(
        get(
            "https://tabular-api.data.gouv.fr/api/resources/eb76d20a-8501-400e-b336-d85724de5435/data/",
            *listOfNotNull(
                "consolidated_latitude__greater" to around.lat - degrees,
                "consolidated_latitude__less" to around.lat + degrees,
                "consolidated_longitude__greater" to around.lon - degrees * 1.4,
                "consolidated_longitude__less" to around.lon + degrees * 1.4,
                ("puissance_nominale__greater" to fromKw - 1).takeIf { fromKw > 0 },
                "page_size" to 50,
            ).toTypedArray(),
        ),
    )

    private val squares = LinkedHashMap<TileId, List<Poi>>()
    private val squaresGate = Mutex()

    private suspend fun places(square: TileId): List<Poi> {
        squaresGate.withLock { squares[square] }?.let { return it }
        val url = tileTemplate().replace("{z}", "${square.z}").replace("{x}", "${square.x}").replace("{y}", "${square.y}")
        val found = placesIn(tile(url) ?: throw IllegalStateException("no tile"), square)
        squaresGate.withLock {
            squares[square] = found
            while (squares.size > 60) squares.remove(squares.keys.first())
        }
        return found
    }

    override suspend fun details(place: Poi): Details? = quietly {
        val d = 0.001
        parseDetails(
            get(
                "https://nominatim.openstreetmap.org/search", "q" to place.name, "format" to "jsonv2", "extratags" to 1, "limit" to 1, "bounded" to 1,
                "viewbox" to "${place.point.lon - d},${place.point.lat + d},${place.point.lon + d},${place.point.lat - d}",
            ),
        )
    }

    private var roadNews: Pair<TimeSource.Monotonic.ValueTimeMark, List<RoadEvent>>? = null

    override suspend fun events(): List<RoadEvent> {
        roadNews?.let { if (it.first.elapsedNow().inWholeMinutes < 6) return it.second }
        return quietly {
            parseEvents(get("https://tipi.bison-fute.gouv.fr/bison-fute-ouvert/publicationsDIR/Evenementiel-DIR/grt/RRN/content.xml"), Clock.System.now())
        }?.also { roadNews = TimeSource.Monotonic.markNow() to it } ?: roadNews?.second.orEmpty()
    }

    override suspend fun traffic(key: String, ahead: List<LatLon>): List<RoadEvent>? = quietly {
        val box = trafficBox(ahead) ?: return@quietly null
        parseTomTom(
            get(
                "https://api.tomtom.com/traffic/services/5/incidentDetails", "key" to key, "bbox" to box, "language" to "fr-FR", "timeValidityFilter" to "present",
                "fields" to "{incidents{geometry{type,coordinates},properties{iconCategory,delay,roadNumbers,events{description}}}}",
            ),
        )
    }

    override suspend fun streetPhotos(point: LatLon): List<StreetPhoto> = quietly {
        val d = 0.0005
        val found = parsePhotos(get("https://api.panoramax.xyz/api/search", "bbox" to "${point.lon - d},${point.lat - d},${point.lon + d},${point.lat + d}", "limit" to 5))
        coroutineScope {
            found.map { f -> async { bytes(f[0])?.let { StreetPhoto(it, f[1], f[2], f[3]) } } }.awaitAll().filterNotNull()
        }
    }.orEmpty()

    override suspend fun streetPhoto(point: LatLon): StreetPhoto? = quietly {
        val d = 0.0004
        val found = parsePhoto(get("https://api.panoramax.xyz/api/search", "bbox" to "${point.lon - d},${point.lat - d},${point.lon + d},${point.lat + d}", "limit" to 1))
            ?: return@quietly null
        val bytes = client.get(found[0]) { header(HttpHeaders.UserAgent, agent()) }.takeIf { it.status.isSuccess() }?.readRawBytes()
            ?: return@quietly null
        StreetPhoto(bytes, found[1], found[2], found[3])
    }

    /** OpenStreetMap, asked through the public Overpass servers: the second answers when the first is busy. */
    override suspend fun calming(ahead: List<LatLon>): List<RoadEvent>? {
        if (ahead.size < 2) return emptyList()
        val line = sketch(ahead).joinToString(",") { "${(it.lat * 1e5).toInt() / 1e5},${(it.lon * 1e5).toInt() / 1e5}" }
        val query = "[out:json][timeout:20];(node[\"traffic_calming\"~\"^(bump|hump|table|cushion|mini_bumps)$\"](around:14,$line);node[\"railway\"=\"level_crossing\"](around:14,$line););out 200;"
        for (host in listOf("https://overpass.private.coffee/api/interpreter", "https://overpass-api.de/api/interpreter")) {
            val found = quietly {
                val answer = client.submitForm(host, parameters { append("data", query) }) { header(HttpHeaders.UserAgent, agent()) }
                if (answer.status.isSuccess()) parseCalming(answer.bodyAsText()) else null
            }
            if (found != null) return found
        }
        return null
    }

    private val thumbnails = HashMap<String, ByteArray?>()

    override suspend fun thumbnail(place: Poi, language: String): ByteArray? {
        val key = "${place.name}|${place.point.lat}|${place.point.lon}"
        if (key in thumbnails) return thumbnails[key]
        val lang = language.take(2).takeIf { it in listOf("fr", "en", "de", "es", "it", "pt", "ru", "ja", "zh", "ar") } ?: "en"
        val found = quietly {
            val json = get(
                "https://$lang.wikipedia.org/w/api.php", "action" to "query", "format" to "json", "generator" to "geosearch",
                "ggscoord" to "${place.point.lat}|${place.point.lon}", "ggsradius" to 400, "ggslimit" to 20,
                "prop" to "pageimages", "piprop" to "thumbnail", "pithumbsize" to 160, "pilimit" to 20,
            )
            parseThumbnail(json, place.name)?.let { bytes(it) }
        }
        if (thumbnails.size > 60) thumbnails.clear()
        thumbnails[key] = found
        return found
    }

    override suspend fun heights(points: List<LatLon>): List<Double> {
        if (points.size < 2) return emptyList()
        val step = maxOf(1, points.size / 150)
        val shape = points.filterIndexed { i, _ -> i % step == 0 || i == points.lastIndex }
        return quietly {
            val json = buildJsonObject {
                put("range", true)
                putJsonArray("shape") { for (p in shape) addJsonObject { put("lat", p.lat); put("lon", p.lon) } }
                put("resample_distance", 100)
            }.toString()
            parseHeights(valhalla("height", json))
        }.orEmpty()
    }

    private var networks: String? = null

    /** The bikes of the town, from CityBikes (300 requests an hour at most). */
    private suspend fun bikes(around: LatLon): List<Poi> {
        val all = networks ?: get("https://api.citybik.es/v2/networks", "fields" to "id,location").also { networks = it }
        val id = parseBikeNetwork(all, around) ?: return emptyList()
        return parseStations(get("https://api.citybik.es/v2/networks/$id"), around)
    }

    private val skies = HashMap<String, Pair<TimeSource.Monotonic.ValueTimeMark, List<Weather>>>()

    override suspend fun weather(point: LatLon): List<Weather> {
        // About a kilometre is precise enough for the sky, and tells less of where the person is
        fun round(v: Double) = kotlin.math.floor(v * 100 + 0.5) / 100
        val key = "${round(point.lat)},${round(point.lon)}"
        skies[key]?.let { if (it.first.elapsedNow().inWholeMinutes < 30) return it.second }
        return (quietly {
            parseWeather(get("https://api.met.no/weatherapi/locationforecast/2.0/compact", "lat" to round(point.lat), "lon" to round(point.lon)))
        } ?: quietly {
            parseOpenMeteo(
                get(
                    "https://api.open-meteo.com/v1/forecast", "latitude" to round(point.lat), "longitude" to round(point.lon),
                    "hourly" to "temperature_2m,weather_code,wind_speed_10m,precipitation", "forecast_days" to 2, "timezone" to "UTC",
                ),
                Clock.System.now().toString(),
            )
        }).orEmpty().also { if (it.isNotEmpty()) skies[key] = TimeSource.Monotonic.markNow() to it }
    }

    override suspend fun reviews(place: Poi): List<Review> = quietly {
        val d = 0.0008
        parseReviews(
            get(
                "https://api.mangrove.reviews/geo", "xmin" to place.point.lon - d, "ymin" to place.point.lat - d,
                "xmax" to place.point.lon + d, "ymax" to place.point.lat + d,
            ),
            place.name,
        )
    }.orEmpty()

    override suspend fun article(tag: String): Article? {
        val language = tag.substringBefore(':', "")
        val title = tag.substringAfter(':', "")
        if (language.length !in 2..3 || !language.all { it.isLetter() } || title.isEmpty()) return null
        return quietly {
            parseArticle(get("https://$language.wikipedia.org/api/rest_v1/page/summary/" + title.replace(' ', '_').encodeURLPathPart()))
        }
    }

    override suspend fun bytes(url: String): ByteArray? = quietly {
        client.get(url) { header(HttpHeaders.UserAgent, agent()) }.takeIf { it.status.isSuccess() }?.readRawBytes()
    }

    private suspend fun transit(r: RouteRequest): List<Route> {
        fun text(p: LatLon) = "${p.lat},${p.lon}"
        val routes = parseTransit(
            get("https://api.transitous.org/api/v5/plan", "fromPlace" to text(r.points.first()), "toPlace" to text(r.points.last()), "numItineraries" to 3),
        )
        if (routes.isEmpty()) throw NoRouteException()
        return routes
    }

    override suspend fun routes(request: RouteRequest): List<Route> {
        if (request.travel == Travel.Transit) return transit(request)
        try {
            return parseValhalla(valhalla("route", valhallaRequest(request)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A second server of FOSSGIS, with another engine (OSRM), then IGN
            quietly { osrm(request) }?.let { return it }
            // IGN knows France, by car and on foot
            if (request.travel != Travel.Bike) quietly { ign(request) }?.let { return listOf(it) }
            throw e
        }
    }

    private suspend fun osrm(r: RouteRequest): List<Route> {
        // This server cannot avoid anything: better no answer than a toll road not wanted
        if (r.avoidTolls || r.avoidHighways || r.avoidFerries) return emptyList<Route>().also { throw NoRouteException() }
        val server = when (r.travel) {
            Travel.Bike -> "routed-bike"
            Travel.Walk -> "routed-foot"
            else -> "routed-car"
        }
        val points = r.points.joinToString(";") { "${it.lon},${it.lat}" }
        return parseOsrm(
            get("https://routing.openstreetmap.de/$server/route/v1/driving/$points", "overview" to "false", "geometries" to "polyline6", "steps" to "true", "alternatives" to "true"),
        )
    }

    private suspend fun ign(r: RouteRequest): Route {
        fun text(p: LatLon) = "${p.lon},${p.lat}"
        val params = mutableListOf<Pair<String, Any>>(
            "resource" to "bdtopo-osrm", "start" to text(r.points.first()), "end" to text(r.points.last()),
            "profile" to if (r.travel == Travel.Car) "car" else "pedestrian",
            "getSteps" to "true", "geometryFormat" to "polyline", "timeUnit" to "second", "distanceUnit" to "meter",
        )
        if (r.points.size > 2) params += "intermediates" to r.points.drop(1).dropLast(1).joinToString("|", transform = ::text)
        if (r.avoidHighways) params += "constraints" to """{"constraintType":"banned","key":"wayType","operator":"=","value":"autoroute"}"""
        return parseIgnRoute(get("https://data.geopf.fr/navigation/itineraire", *params.toTypedArray()))
    }

    override suspend fun speeds(route: Route, travel: Travel): List<SpeedSpan> {
        // The service limits the length of a trace
        if (travel != Travel.Car || route.metres > 190_000 || route.points.size > 15_000) return emptyList()
        return quietly {
            val json = buildJsonObject {
                putJsonArray("shape") { for (p in route.points) addJsonObject { put("lat", p.lat); put("lon", p.lon) } }
                put("costing", "auto")
                put("shape_match", "map_snap")
                putJsonObject("filters") {
                    putJsonArray("attributes") {
                        for (a in listOf("edge.speed_limit", "matched.point", "matched.edge_index")) add(kotlinx.serialization.json.JsonPrimitive(a))
                    }
                    put("action", "include")
                }
            }.toString()
            parseSpeeds(valhalla("trace_attributes", json), route.points.size)
        }.orEmpty()
    }

    private var template: String? = null

    override suspend fun tileTemplate(): String = template ?: (
        parseJson(get("https://tiles.openfreemap.org/planet")).path("tiles").asArray()?.firstOrNull().text()
            .ifEmpty { throw IllegalStateException("no tiles") }
        ).also { template = it }

    override suspend fun tile(url: String): ByteArray? {
        val r = client.get(url) { header(HttpHeaders.UserAgent, agent()) }
        return when {
            r.status.isSuccess() -> r.readRawBytes()
            r.status.value == 404 -> ByteArray(0)
            else -> null
        }
    }
}

fun parseIgnPlaces(json: String): List<Poi> = parseJson(json).path("features").asArray().orEmpty().mapNotNull { f ->
    val at = f.path("geometry", "coordinates").asArray() ?: return@mapNotNull null
    val p = f["properties"]
    // Addresses give a text, points of interest a list
    fun first(key: String) = p[key].asArray()?.firstOrNull().text().ifEmpty { p[key].text() }
    val name = if (p["label"].text().isNotEmpty()) p["name"].text() else first("name")
    val city = first("city")
    val detail = listOf(p["postcode"].asArray()?.firstOrNull().text().ifEmpty { p["postcode"].text() }, city).filter { it.isNotEmpty() }.joinToString(" ")
    if (name.isEmpty()) null else Poi(name, detail, LatLon(at[1].double(), at[0].double()))
}

fun parseTowns(json: String): List<Poi> = parseJson(json).path("results").asArray().orEmpty().map { t ->
    Poi(t["name"].text(), listOf(t["admin1"].text(), t["country"].text()).filter { it.isNotEmpty() }.joinToString(", "), LatLon(t["latitude"].double(), t["longitude"].double()))
}

/** Valhalla has these languages among ours. It has no Arabic yet. */
private fun valhallaLanguage(code: String) = when (code) {
    "fr" -> "fr-FR"
    "de" -> "de-DE"
    "es" -> "es-ES"
    "it" -> "it-IT"
    "ja" -> "ja-JP"
    "pt" -> "pt-PT"
    "ru" -> "ru-RU"
    "zh" -> "zh-CN"
    else -> "en-US"
}

fun valhallaRequest(r: RouteRequest): String = buildJsonObject {
    putJsonArray("locations") {
        r.points.forEachIndexed { i, p ->
            if (i == r.points.lastIndex) for (t in r.through) addJsonObject {
                put("lat", t.lat)
                put("lon", t.lon)
                put("type", "through")
            }
            addJsonObject {
                put("lat", p.lat)
                put("lon", p.lon)
                if (i == 0 && r.heading != null) {
                    put("heading", r.heading.toInt())
                    put("heading_tolerance", 60)
                }
            }
        }
    }
    if (r.around.isNotEmpty()) putJsonArray("exclude_locations") {
        for (p in r.around) addJsonObject {
            put("lat", p.lat)
            put("lon", p.lon)
        }
    }
    put("costing", r.travel.valhalla)
    putJsonObject("costing_options") {
        putJsonObject(r.travel.valhalla) {
            if (r.travel == Travel.Car) {
                if (r.avoidTolls) put("use_tolls", 0)
                if (r.avoidHighways) put("use_highways", 0)
            }
            if (r.avoidFerries) put("use_ferry", 0)
            if (r.travel == Travel.Bike && r.calm) put("use_roads", 0.1)
            if (r.travel == Travel.Bike && r.flat) put("use_hills", 0.1)
            // Seconds added for each flight of stairs, so that a way round is preferred
            if (r.travel == Travel.Walk && r.noStairs) put("step_penalty", 900)
        }
    }
    put("language", valhallaLanguage(r.language))
    put("units", "kilometers")
    if (r.travel == Travel.Car) put("turn_lanes", true)
    if (r.points.size == 2 && r.through.isEmpty()) put("alternates", 2)
}.toString()

private fun valhallaTurn(type: Int) = when (type) {
    1, 2, 3 -> Turn.Depart
    4, 5, 6 -> Turn.Arrive
    9 -> Turn.SlightRight
    10 -> Turn.Right
    11 -> Turn.SharpRight
    12 -> Turn.UturnRight
    13 -> Turn.UturnLeft
    14 -> Turn.SharpLeft
    15 -> Turn.Left
    16 -> Turn.SlightLeft
    18, 20 -> Turn.ExitRight
    19, 21 -> Turn.ExitLeft
    23 -> Turn.KeepRight
    24 -> Turn.KeepLeft
    25, 37, 38 -> Turn.Merge
    26, 27 -> Turn.Roundabout
    28, 29 -> Turn.Ferry
    else -> Turn.Straight
}

private fun signTexts(maneuver: kotlinx.serialization.json.JsonElement?, key: String): List<String> =
    maneuver.path("sign", key).asArray().orEmpty().map { it["text"].text() }.filter { it.isNotEmpty() }.distinct()

fun parseValhalla(json: String): List<Route> {
    val root = parseJson(json)
    val trips = listOf(root.path("trip")) + root.path("alternates").asArray().orEmpty().map { it["trip"] }
    val routes = trips.mapNotNull { trip ->
        val legs = trip.path("legs").asArray() ?: return@mapNotNull null
        val points = ArrayList<LatLon>()
        val steps = mutableListOf<Step>()
        legs.forEachIndexed { index, leg ->
            val shape = decodePolyline(leg["shape"].text(), 6)
            // A leg starts on the last point of the one before
            val base = if (points.isEmpty()) 0 else points.size - 1
            points.addAll(if (points.isEmpty()) shape else shape.drop(1))
            val all = leg["maneuvers"].asArray().orEmpty()
            for (m in all) {
                val turn = valhallaTurn(m["type"].int())
                // Between two stops, "arrive" and "depart" of the middle are told once, by the arrival
                if (turn == Turn.Depart && index > 0) continue
                // The end of a roundabout is part of the roundabout itself: only where it is left is kept
                if (m["type"].int() == 27) {
                    val last = steps.lastOrNull()
                    if (last?.turn == Turn.Roundabout) steps[steps.lastIndex] = last.copy(until = base + m["begin_shape_index"].int())
                    continue
                }
                steps += Step(
                    turn,
                    m["instruction"].text(),
                    m["street_names"].asArray()?.firstOrNull().text(),
                    base + m["begin_shape_index"].int(),
                    m["verbal_pre_transition_instruction"].text().ifEmpty { m["instruction"].text() },
                    m["roundabout_exit_count"].int(),
                    lanes = m["lanes"].asArray().orEmpty().map { Lane(it["directions"].int(), it["active"].int()) },
                    exitNumber = signTexts(m, "exit_number_elements").firstOrNull().orEmpty(),
                    toward = signTexts(m, "exit_toward_elements").take(2).joinToString(", "),
                )
            }
        }
        if (points.size < 2) return@mapNotNull null
        val s = trip["summary"]
        Route(points, steps, s["length"].double() * 1000, s["time"].double(), s["has_toll"].bool(), s["has_highway"].bool(), s["has_ferry"].bool())
    }
    if (routes.isEmpty()) throw NoRouteException()
    return routes
}

/** IGN gives the kind of each turn, not a sentence: it is written here, in the language of the app. */
fun parseIgnRoute(json: String): Route {
    val root = parseJson(json)
    val points = ArrayList<LatLon>()
    val steps = mutableListOf<Step>()
    val portions = root.path("portions").asArray().orEmpty()
    portions.forEachIndexed { leg, portion ->
        for (s in portion["steps"].asArray().orEmpty()) {
            val shape = decodePolyline(s["geometry"].text(), 5)
            val at = if (points.isEmpty()) 0 else points.size - 1
            points.addAll(if (points.isEmpty()) shape else shape.drop(1))
            val kind = s.path("instruction", "type").text()
            val side = s.path("instruction", "modifier").text()
            val street = s.path("attributes", "name").text()
            val turn = when {
                kind == "depart" -> Turn.Depart
                kind == "arrive" -> Turn.Arrive
                kind.contains("round") || kind == "rotary" -> Turn.Roundabout
                kind == "fork" || kind == "off ramp" -> if (side.contains("left")) Turn.KeepLeft else Turn.KeepRight
                kind == "merge" -> Turn.Merge
                side == "left" -> Turn.Left
                side == "right" -> Turn.Right
                side == "slight left" -> Turn.SlightLeft
                side == "slight right" -> Turn.SlightRight
                side == "sharp left" -> Turn.SharpLeft
                side == "sharp right" -> Turn.SharpRight
                side == "uturn" -> Turn.UturnLeft
                else -> Turn.Straight
            }
            if ((turn == Turn.Depart && leg > 0) || (turn == Turn.Arrive && leg < portions.lastIndex)) continue
            steps += Step(turn, turnText(turn, street), street, at)
        }
    }
    if (points.size < 2) throw NoRouteException()
    if (steps.lastOrNull()?.turn != Turn.Arrive) steps += Step(Turn.Arrive, turnText(Turn.Arrive, ""), "", points.lastIndex)
    return Route(points, steps, root.path("distance").double(), root.path("duration").double())
}

fun turnText(turn: Turn, street: String): String {
    val verb = tx("maps_turn_${turn.name}")
    return if (street.isEmpty() || turn == Turn.Arrive) verb else "$verb, $street"
}

/** The limits of the matched roads, carried back onto the points of the route. */
fun parseSpeeds(json: String, size: Int): List<SpeedSpan> {
    val root = parseJson(json)
    val edges = root.path("edges").asArray().orEmpty()
    // matched_points follows the shape that was sent, one for each point
    val matched = root.path("matched_points").asArray().orEmpty()
    val out = mutableListOf<SpeedSpan>()
    for (i in 0 until minOf(size - 1, matched.size)) {
        val edge = matched[i]["edge_index"].int(-1)
        val kmh = edges.getOrNull(edge)?.get("speed_limit").int()
        // 255 is "unlimited" for the service
        if (kmh !in 5..200) continue
        val last = out.lastOrNull()
        if (last != null && last.kmh == kmh && last.to == i) out[out.lastIndex] = last.copy(to = i + 1) else out += SpeedSpan(i, i + 1, kmh)
    }
    return out
}

/** The answer of Photon (Komoot), on the data of OpenStreetMap. */
fun parsePhoton(json: String): List<Poi> = parseJson(json).path("features").asArray().orEmpty().mapNotNull { f ->
    val at = f.path("geometry", "coordinates").asArray() ?: return@mapNotNull null
    val p = f["properties"]
    val street = listOf(p["housenumber"].text(), p["street"].text()).filter { it.isNotEmpty() }.joinToString(" ")
    val name = p["name"].text().ifEmpty { street }
    if (name.isEmpty()) return@mapNotNull null
    val detail = listOf(street.takeIf { it != name }.orEmpty(), p["city"].text(), p["country"].text()).filter { it.isNotEmpty() }.joinToString(", ")
    Poi(name, detail, LatLon(at[1].double(), at[0].double()))
}

/** The answer of OSRM: the shape is that of the steps, one after the other. */
fun parseOsrm(json: String): List<Route> {
    val routes = parseJson(json).path("routes").asArray().orEmpty().mapNotNull { route ->
        val points = ArrayList<LatLon>()
        val steps = mutableListOf<Step>()
        val legs = route["legs"].asArray().orEmpty()
        legs.forEachIndexed { leg, l ->
            for (s in l["steps"].asArray().orEmpty()) {
                val shape = decodePolyline(s["geometry"].text(), 6)
                val at = if (points.isEmpty()) 0 else points.size - 1
                points.addAll(if (points.isEmpty()) shape else shape.drop(1))
                val kind = s.path("maneuver", "type").text()
                val side = s.path("maneuver", "modifier").text()
                val turn = when {
                    kind == "depart" -> Turn.Depart
                    kind == "arrive" -> Turn.Arrive
                    kind == "exit roundabout" || kind == "exit rotary" -> {
                        val last = steps.lastOrNull()
                        if (last?.turn == Turn.Roundabout) steps[steps.lastIndex] = last.copy(until = at)
                        continue
                    }
                    kind.contains("round") || kind == "rotary" -> Turn.Roundabout
                    kind == "fork" || kind == "off ramp" -> if (side.contains("left")) Turn.KeepLeft else Turn.KeepRight
                    kind == "merge" -> Turn.Merge
                    side == "left" -> Turn.Left
                    side == "right" -> Turn.Right
                    side == "slight left" -> Turn.SlightLeft
                    side == "slight right" -> Turn.SlightRight
                    side == "sharp left" -> Turn.SharpLeft
                    side == "sharp right" -> Turn.SharpRight
                    side == "uturn" -> Turn.UturnLeft
                    else -> Turn.Straight
                }
                if ((turn == Turn.Depart && leg > 0) || (turn == Turn.Arrive && leg < legs.lastIndex)) continue
                val street = s["name"].text()
                steps += Step(turn, turnText(turn, street), street, at, exit = s.path("maneuver", "exit").int())
            }
        }
        if (points.size < 2) return@mapNotNull null
        Route(points, steps, route["distance"].double(), route["duration"].double())
    }
    if (routes.isEmpty()) throw NoRouteException()
    return routes
}
