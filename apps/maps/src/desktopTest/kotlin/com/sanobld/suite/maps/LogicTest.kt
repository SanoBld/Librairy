package com.sanobld.suite.maps

import com.sanobld.suite.maps.data.Poi
import kotlin.coroutines.EmptyCoroutineContext
import com.sanobld.suite.maps.data.EventKind
import com.sanobld.suite.maps.data.RoadEvent
import com.sanobld.suite.maps.data.parseEvents
import com.sanobld.suite.maps.data.eventsOn
import kotlin.time.Instant
import com.sanobld.suite.maps.data.DangerZones
import com.sanobld.suite.maps.data.Sky
import com.sanobld.suite.maps.data.Weather
import com.sanobld.suite.maps.data.parseArticle
import com.sanobld.suite.maps.data.parseReviews
import com.sanobld.suite.maps.data.parseWeather
import com.sanobld.suite.maps.data.slice
import com.sanobld.suite.maps.map.Lens
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.placesIn
import com.sanobld.suite.maps.data.TileId
import com.sanobld.suite.maps.data.parseFuel
import com.sanobld.suite.maps.data.Fuel
import com.sanobld.suite.maps.data.parseTransit
import com.sanobld.suite.maps.data.parseDetails
import com.sanobld.suite.maps.data.parsePhoto
import com.sanobld.suite.maps.data.Details
import kotlin.test.assertFalse
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.RouteRequest
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.data.Turn
import com.sanobld.suite.maps.data.decodePolyline
import com.sanobld.suite.maps.data.distance
import com.sanobld.suite.maps.data.latAt
import com.sanobld.suite.maps.data.parseIgnPlaces
import com.sanobld.suite.maps.data.parseIgnRoute
import com.sanobld.suite.maps.data.parseSpeeds
import com.sanobld.suite.maps.data.parseTowns
import com.sanobld.suite.maps.data.valhallaRequest
import com.sanobld.suite.maps.data.worldY
import com.sanobld.suite.maps.nav.Fix
import com.sanobld.suite.maps.nav.Navigator
import com.sanobld.suite.maps.nav.Problem
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.maps.nav.progress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogicTest {
    private lateinit var settings: SettingsStore

    @BeforeTest
    fun start() {
        settings = freshSettings()
        settings.put(Prefs.locale, "fr")
        SuiteBootstrap.start(MapsApp, settings, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        // The texts are read in the background
        val until = System.currentTimeMillis() + 5_000
        while (StringTable.getOrNull("tx_maps_start") == null && System.currentTimeMillis() < until) Thread.sleep(20)
    }

    private fun navigator(backend: FakeBackend, gps: FakePositioner, voice: FakeSpeaker) =
        Navigator(settings, backend, gps, voice, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), folder = null, heavy = EmptyCoroutineContext)

    @Test
    fun geography() {
        assertTrue(abs(distance(LatLon(48.8566, 2.3522), LatLon(45.7640, 4.8357)) - 391_500) < 2_000)
        assertTrue(abs(latAt(worldY(45.75)) - 45.75) < 1e-9)
        // The example of Google's documentation
        val line = decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@", 5)
        assertEquals(listOf(LatLon(38.5, -120.2), LatLon(40.7, -120.95), LatLon(43.252, -126.453)), line)
    }

    @Test
    fun realRouteAndSpeeds() {
        val routes = lyon()
        val r = routes.first()
        assertEquals(Turn.Depart, r.steps.first().turn)
        assertEquals(Turn.Arrive, r.steps.last().turn)
        assertEquals(r.points.lastIndex, r.steps.last().at)
        assertTrue(abs(r.length - r.metres) < r.metres * 0.02, "${r.length} ${r.metres}")
        val speeds = parseSpeeds(resource("speeds-lyon.json"), r.points.size)
        assertTrue(speeds.isNotEmpty() && speeds.all { it.kmh in 5..200 && it.from < it.to })
        assertNotNull(r.copy(speeds = speeds).speedAt(speeds.first().from))
    }

    @Test
    fun frenchFallbackAndPlaces() {
        val r = parseIgnRoute(resource("ign-lyon.json"))
        assertEquals(Turn.Depart, r.steps.first().turn)
        assertEquals(Turn.Arrive, r.steps.last().turn)
        assertTrue(r.steps.first().text.startsWith("Partez"), r.steps.first().text)
        assertTrue(r.metres > 1000 && r.points.size > 10)
        assertEquals("Tour Eiffel", parseIgnPlaces(resource("ign-search.json")).first().name)
        assertEquals("Berlin, Allemagne", parseTowns("""{"results":[{"name":"Berlin","latitude":52.5,"longitude":13.4,"admin1":"Berlin","country":"Allemagne"}]}""").first().let { "${it.name}, ${it.detail.substringAfter(", ")}" })
    }

    @Test
    fun routingRequestKeepsChoices() {
        val json = valhallaRequest(RouteRequest(listOf(Start.point, Goal.point), Travel.Car, avoidTolls = true, avoidFerries = true, language = "ar"))
        assertTrue("\"use_tolls\":0" in json && "\"use_ferry\":0" in json && "\"language\":\"en-US\"" in json && "\"alternates\":2" in json, json)
    }

    @Test
    fun progressAlongTheRoute() {
        val r = lyon().first()
        var last = 0.0
        var from = 0
        for (p in r.points) {
            val at = progress(r, p, from)
            assertTrue(at.done >= last - 30, "goes backwards: ${at.done} after $last")
            assertTrue(at.off < 5)
            last = at.done
            from = at.index
        }
        assertTrue(progress(r, r.points.last(), from).remaining < 5)
    }

    @Test
    fun planStartArrive() {
        val backend = FakeBackend()
        val gps = FakePositioner()
        val voice = FakeSpeaker()
        val nav = navigator(backend, gps, voice)
        nav.listen()
        gps.listener!!(Fix(Start.point))
        nav.plan(Goal)
        val plan = assertIs<Trip.Planning>(nav.trip.value)
        assertTrue(plan.routes.isNotEmpty())
        nav.start()
        val drive = assertIs<Trip.Driving>(nav.trip.value)
        assertTrue(!drive.simulated && drive.route.speeds.isNotEmpty())
        for (p in drive.route.points) gps.listener?.invoke(Fix(p, speed = 10.0, accuracy = 5f))
        assertIs<Trip.Arrived>(nav.trip.value)
        assertTrue(voice.said.size >= 3, voice.said.toString())
        assertTrue(voice.said.any { it.startsWith("Dans ") }, voice.said.toString())
        // Nothing is kept unless asked
        assertTrue(settings.get(MapsPrefs.recent).isEmpty())
    }

    @Test
    fun leavingTheRouteAsksAnother() {
        val backend = FakeBackend()
        val gps = FakePositioner()
        val nav = navigator(backend, gps, FakeSpeaker())
        nav.listen()
        gps.listener!!(Fix(Start.point))
        nav.plan(Goal)
        nav.start()
        assertEquals(1, backend.asked.size)
        repeat(3) { gps.listener!!(Fix(LatLon(45.79, 4.80), heading = 90.0, speed = 10.0, accuracy = 5f)) }
        assertEquals(2, backend.asked.size)
        assertEquals(90.0, backend.asked.last().heading)
        nav.stop()
        assertIs<Trip.None>(nav.trip.value)
    }

    @Test
    fun problemsAreTold() {
        val backend = FakeBackend()
        val nav = navigator(backend, FakePositioner(), FakeSpeaker())
        nav.plan(Goal)
        assertEquals(Problem.NoPosition, assertIs<Trip.Planning>(nav.trip.value).problem)
        backend.fail = IllegalStateException("offline")
        nav.plan(Goal, from = Start)
        assertEquals(Problem.Offline, assertIs<Trip.Planning>(nav.trip.value).problem)
    }

    @Test
    fun simulationMoves() = runBlocking {
        val nav = Navigator(settings, FakeBackend(), null, null, CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1)), folder = null)
        nav.plan(Goal, from = Start)
        delay(300)
        nav.start()
        nav.simulate()
        delay(2_500)
        val d = assertIs<Trip.Driving>(nav.trip.value)
        assertTrue(d.simulated && d.progress.done > 5, "${d.progress.done}")
        nav.stop()
        assertNull(nav.position.value)
    }

    @Test
    fun distancesAndLinks() {
        assertEquals("250 m", distanceText(262.0, "km"))
        assertEquals("1,5 km", distanceText(1510.0, "km"))
        assertEquals("1 km", distanceText(995.0, "km"))
        assertEquals("500 ft", distanceText(150.0, "mi"))
        assertEquals("1 h 05", durationText(3900.0))
        assertEquals(LatLon(48.85, 2.35), parseGeo("geo:48.85,2.35")?.point)
        assertEquals(LatLon(48.85, 2.35), parseGeo("geo:0,0?q=48.85,2.35(Chez%20moi)")?.point)
        assertEquals("10 rue de Rivoli", parseGeo("geo:0,0?q=10+rue+de+Rivoli")?.query)
        assertEquals("Gare é", parseGeo("google.navigation:q=Gare%20%C3%A9")?.query)
        assertNull(parseGeo("geo:0,0"))
        assertNull(parseGeo("https://example.org"))
    }

    @Test
    fun kindsOfPlaces() {
        assertEquals(PlaceKind.Bakery, PlaceKind.of("shop", "bakery"))
        assertEquals(PlaceKind.Shop, PlaceKind.of("shop", "unknown"))
        assertNull(PlaceKind.of("art_gallery", "artwork"))
        assertTrue(placesIn(bytes("tile-lyon.pbf"), TileId(14, 8411, 5844)).any { it.kind == "restaurant" })
    }

    @Test
    fun fuelPrices() {
        val stations = parseFuel(resource("fuel-lyon.json"), Fuel.Gazole)
        assertTrue(stations.isNotEmpty())
        val priced = stations.first { it.note.isNotEmpty() }
        assertTrue(priced.note.matches(Regex("\\d,\\d{3} €")), priced.note)
        assertFalse("Gazole" in priced.detail)
    }

    @Test
    fun publicTransportTrips() {
        val trips = parseTransit(resource("transit-lyon.json"))
        assertEquals(2, trips.size)
        val first = trips.first()
        assertEquals(listOf("WALK", "SUBWAY", "WALK", "SUBWAY", "WALK"), first.legs.map { it.mode })
        assertEquals("B", first.legs[1].line)
        assertEquals(0x0075bf, first.legs[1].color)
        assertTrue(first.legs[1].alerts.isNotEmpty())
        assertTrue(first.points.size > 20)
    }

    @Test
    fun detailsAndStreetPhoto() {
        val d = parseDetails("""[{"extratags":{"opening_hours":"Mo-Sa 09:00-19:00","contact:phone":"+33 4 00 00 00 00","website":"https://example.org"}}]""")
        assertEquals(Details("Mo-Sa 09:00-19:00", "+33 4 00 00 00 00", "https://example.org"), d)
        assertEquals(Details(), parseDetails("[]"))
        val photo = parsePhoto("""{"features":[{"id":"a","assets":{"thumb":{"href":"https://x/t.jpg"}},"properties":{"datetime":"2025-05-01T10:00:00Z"},"providers":[{"name":"Ann"}]}]}""")
        assertEquals(listOf("https://x/t.jpg", "2025-05-01", "Ann", "https://api.panoramax.xyz/?focus=pic&pic=a"), photo)
        assertNull(parsePhoto("""{"features":[]}"""))
    }

    /** The law: a zone says nothing of where its camera is, and is never shorter than agreed. */
    @Test
    fun dangerZones() {
        val route = lyon().first()
        val camera = route.points[route.points.size / 2]
        val zones = DangerZones("${camera.lat},${camera.lon},50\n${camera.lat},${camera.lon},50\n48.0,2.0,130").on(route)
        val zone = zones.single()
        val at = route.along[route.points.size / 2]
        assertTrue(at > zone.from && at < zone.to)
        assertTrue(zone.to - zone.from >= 300 || zone.to == route.length || zone.from == 0.0)
        assertEquals(2_000.0, DangerZones.lengthFor(80))
        assertEquals(4_000.0, DangerZones.lengthFor(130))
        assertTrue(route.copy(zones = zones).slice(zone).size >= 2)
    }

    @Test
    fun weatherAndReviews() {
        val sky = parseWeather("""{"properties":{"timeseries":[{"time":"2026-12-24T10:00:00Z","data":{"instant":{"details":{"air_temperature":6.9,"wind_speed":2.0}},"next_1_hours":{"summary":{"symbol_code":"lightrain_day"},"details":{"precipitation_amount":0.4}}}}]}}""").single()
        assertEquals(Weather(7, Sky.Rain, 7, 0.4, "2026-12-24T10:00:00Z"), sky)
        val json = """{"reviews":[{"payload":{"sub":"geo:45.7,4.8?q=Caf%C3%A9%20Bleu&u=30","rating":80,"opinion":"Bien","iat":10,"metadata":{"nickname":"A"}}},{"payload":{"sub":"geo:45.7,4.8?q=Autre&u=30","rating":20}}]}"""
        val review = parseReviews(json, "Le Café Bleu").single()
        assertEquals(4.0, review.rating)
        assertEquals("Bien", review.text)
        assertNull(parseArticle("{}"))
    }

    /** What is touched on the leaned map is what is seen there. */
    @Test
    fun leanedMap() {
        val lens = Lens(48f, Size(400f, 800f), 0.66f)
        for (p in listOf(Offset(0f, 0f), Offset(200f, 528f), Offset(399f, 799f), Offset(30f, 300f))) {
            val back = lens.project(lens.unproject(p))
            assertTrue((back - p).getDistance() < 0.1f, "$p $back")
        }
        assertTrue(lens.area.top < 0 && lens.area.width > 400)
        assertEquals("2:05 PM", hourText(14, 5, false))
        assertEquals("12:00 AM", hourText(0, 0, false))
    }

    /** A publication of Bison Futé: what goes on now is kept, what ended or is a standing rule is not. */
    @Test
    fun roadEvents() {
        fun record(type: String, start: String, end: String, lat: Double) = """<ns2:situationRecord xsi:type="ns2:$type"><ns2:overallStartTime>$start</ns2:overallStartTime>$end<ns2:comment><ns2:values><ns2:value lang="fr">Texte &apos;ici&apos;</ns2:value></ns2:values></ns2:comment><ns2:commentType>description</ns2:commentType><ns2:latitude>$lat</ns2:latitude><ns2:longitude>4.8</ns2:longitude><ns2:roadNumber>N0007</ns2:roadNumber></ns2:situationRecord>"""
        val xml = record("MaintenanceWorks", "2026-12-24T08:00:00+01:00", "<ns2:overallEndTime>2026-12-24T18:00:00+01:00</ns2:overallEndTime>", 45.1) +
            record("Accident", "2026-12-20T08:00:00+01:00", "<ns2:overallEndTime>2026-12-21T08:00:00+01:00</ns2:overallEndTime>", 45.2) +
            record("RoadOrCarriagewayOrLaneManagement", "2023-01-01T00:00:00+01:00", "", 45.3) +
            record("SpeedManagement", "2026-12-24T08:00:00+01:00", "", 45.4)
        val event = parseEvents(xml, Instant.parse("2026-12-24T12:00:00Z")).single()
        assertEquals(EventKind.Works, event.kind)
        assertEquals("N7", event.road)
        assertEquals("Texte 'ici'", event.text)
        val route = lyon().first()
        val on = RoadEvent(EventKind.Works, listOf(route.points[route.points.size / 2]), "", "")
        assertEquals(1, eventsOn(route, listOf(on, on, event)).size)
    }

    /** Far from a turn the camera stays behind; coming to it, it closes in, looks from above and shows its side. */
    @Test
    fun guidanceCamera() {
        fun at(metres: Double, smart: Boolean = true, turn: com.sanobld.suite.maps.data.Turn = com.sanobld.suite.maps.data.Turn.Right) =
            com.sanobld.suite.maps.map.guideView("tilted", smart, false, 14.0, metres, turn, 0.0, 90.0)
        val far = at(800.0)
        val near = at(40.0)
        assertTrue(near.zoom > far.zoom + 0.8 && near.tilt < far.tilt - 10)
        assertTrue(near.bearing in 30.0..40.0 && far.bearing == 0.0)
        assertTrue(near.anchorX < 0.4f && far.anchorX == 0.5f)
        val classic = at(40.0, smart = false)
        assertTrue(classic.bearing == 0.0 && classic.anchorX == 0.5f && classic.tilt == 52f)
        assertTrue(at(40.0, turn = com.sanobld.suite.maps.data.Turn.Straight).zoom == far.zoom)
    }

    /** Round a roundabout the camera keeps the direction it came with. */
    @Test
    fun roundaboutDoesNotSpin() {
        fun at(east: Double, north: Double) = LatLon(45.0 + north / 111_320.0, 4.0 + east / (111_320.0 * kotlin.math.cos(45.0 * kotlin.math.PI / 180)))
        // Northwards, then half a circle of 20 m by the right, then northwards again
        val points = (0..10).map { at(0.0, it * 10.0) } +
            (1..11).map { val a = kotlin.math.PI * it / 12; at(20 * kotlin.math.sin(a), 120 - 20 * kotlin.math.cos(a)) } +
            (0..10).map { at(0.0, 140 + it * 10.0) }
        val step = com.sanobld.suite.maps.data.Step(com.sanobld.suite.maps.data.Turn.Roundabout, "", "", 10, exit = 2, until = 21)
        val route = com.sanobld.suite.maps.data.Route(points, listOf(step), 0.0, 0.0)
        fun looks(metres: Double) = com.sanobld.suite.maps.map.roadBearing(route, metres).let { if (it > 180) it - 360 else it }
        for (metres in 60..160 step 5) assertTrue(kotlin.math.abs(looks(metres.toDouble())) < 8, "$metres: ${looks(metres.toDouble())}")
    }

    /** A long road has its fills before the tank is low, and a break every two hours that does not double them. */
    @Test
    fun longTripStops() {
        fun at(km: Int) = LatLon(45.0 + km / 111.32, 4.0)
        val road = com.sanobld.suite.maps.data.Route((0..900).map(::at), emptyList(), 900_000.0, 9 * 3600.0)
        val stops = com.sanobld.suite.maps.data.stopPoints(road, 600, electric = false)
        assertEquals(1, stops.count { it.kind == PlaceKind.Fuel })
        assertTrue(kotlin.math.abs(stops.first { it.kind == PlaceKind.Fuel }.metres - 450_000) < 1)
        assertEquals(3, stops.count { it.kind == PlaceKind.Rest })
        assertEquals(stops.sortedBy { it.metres }, stops)
        val electric = com.sanobld.suite.maps.data.stopPoints(road, 300, electric = true)
        assertTrue(electric.count { it.kind == PlaceKind.Charging } >= 3)
        val short = com.sanobld.suite.maps.data.Route((0..40).map(::at), emptyList(), 40_000.0, 1500.0)
        assertTrue(com.sanobld.suite.maps.data.stopPoints(short, 600, electric = false).isEmpty())
        val far = Poi("far", "", at(700), "fuel")
        val soon = Poi("soon", "", at(100), "fuel")
        assertEquals(listOf(soon, far), com.sanobld.suite.maps.data.orderedAlong(road, listOf(far), soon))
    }

    @Test
    fun chargersAreGatheredByStation() {
        fun plug(kw: Int) = """{"nom_station":"Gare","nom_enseigne":"Electra","puissance_nominale":$kw,"nbre_pdc":8,"consolidated_latitude":45.76,"consolidated_longitude":4.83}"""
        val found = com.sanobld.suite.maps.data.parseChargers("""{"data":[${plug(22)},${plug(300)}]}""")
        assertEquals(1, found.size)
        assertEquals("300 kW ×8", found.first().note)
        assertEquals(300, com.sanobld.suite.maps.data.power(found.first()))
    }

    /** What is written for the eye is said in words. */
    @Test
    fun ranksAreSaidInWords() {
        fun fr(text: String) = com.sanobld.suite.maps.nav.spokenText(text, "fr")
        assertEquals("Prenez la deuxième sortie", fr("Prenez la 2e sortie"))
        assertEquals("la première à droite, puis la troisième", fr("la 1re à droite, puis la 3ème"))
        assertEquals("Rue Saint-Jean, Avenue Foch", fr("Rue St-Jean, Av. Foch"))
        assertEquals("Dans 200 mètres", fr("Dans 200 mètres"))
        assertEquals("Take the second exit", com.sanobld.suite.maps.nav.spokenText("Take the 2nd exit", "en"))
        assertEquals("la segunda salida", com.sanobld.suite.maps.nav.spokenText("la 2.ª salida", "es"))
    }

    /** A motorway exit: its number, where it leads, and the side to be on. */
    @Test
    fun exitsAndLanes() {
        val step = com.sanobld.suite.maps.data.parseValhalla(
            """{"trip":{"summary":{"length":1,"time":60},"legs":[{"shape":"_izlhA~rlgdF_{geC~ywl@","maneuvers":[{"type":20,"instruction":"Prenez la sortie 6","begin_shape_index":1,
            "lanes":[{"directions":2},{"directions":2},{"directions":34,"active":32}],
            "sign":{"exit_number_elements":[{"text":"6"}],"exit_toward_elements":[{"text":"Roissy"},{"text":"Goussainville"},{"text":"Autre"}]}}]}]}}""",
        ).first().steps.first()
        assertEquals("6", step.exitNumber)
        assertEquals("Roissy, Goussainville", step.toward)
        assertEquals("right", step.side)
        assertEquals(com.sanobld.suite.maps.data.Turn.SlightRight, com.sanobld.suite.maps.data.laneArrow(step.lanes.last().active))
    }

    /** A strong accent is softened on the light map, its hue kept; a grey one is left alone. */
    @Test
    fun routeColourStaysSoft() {
        val soft = com.sanobld.suite.maps.map.soft(androidx.compose.ui.graphics.Color(0xFF0040FF))
        assertTrue(soft.blue > soft.red && soft.red > 0.25f && soft.blue < 0.86f)
        val grey = androidx.compose.ui.graphics.Color(0xFF777777)
        assertEquals(grey, com.sanobld.suite.maps.map.soft(grey))
    }

    /** A board is kept off the way: what crosses it is seen, what passes beside is not. */
    @Test
    fun signBoardsStayOffTheWay() {
        val board = androidx.compose.ui.geometry.Rect(10f, 10f, 50f, 30f)
        fun at(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x, y)
        assertTrue(com.sanobld.suite.maps.map.crosses(at(0f, 20f), at(100f, 20f), board))
        assertTrue(com.sanobld.suite.maps.map.crosses(at(20f, 15f), at(25f, 18f), board))
        assertTrue(!com.sanobld.suite.maps.map.crosses(at(0f, 40f), at(100f, 40f), board))
        assertTrue(!com.sanobld.suite.maps.map.crosses(at(60f, 0f), at(60f, 100f), board))
    }

    /** A kerb-side jog is flattened, a real corner is kept, and no point is lost. */
    @Test
    fun walkingLinesAreStraightened() {
        fun at(north: Double, east: Double) = com.sanobld.suite.maps.data.LatLon(48.0 + north / 111_200, 2.0 + east / 74_500)
        val jog = listOf(at(0.0, 0.0), at(20.0, 0.0), at(21.0, 2.0), at(40.0, 0.0), at(40.0, 40.0))
        val out = com.sanobld.suite.maps.data.straightened(jog)
        assertEquals(jog.size, out.size)
        assertTrue(kotlin.math.abs(out[2].lon - 2.0) < 1e-6)
        assertEquals(jog[3], out[3])
        assertEquals(jog[4], out[4])
    }

    @Test
    fun offlineAreas() {
        val area = com.sanobld.suite.maps.data.OfflineArea("Lyon | centre", 45.73, 4.80, 45.79, 4.88, 1234, 1_000_000)
        val read = com.sanobld.suite.maps.data.OfflineArea.read(area.write())!!
        assertEquals("Lyon   centre", read.name)
        assertEquals(area.north, read.north)
        assertTrue(read.old(now = 1_000_000 + 31 * 86_400) && !read.old(now = 1_000_000 + 86_400))
        val tiles = read.tiles()
        assertTrue(tiles.size in 20..100 && tiles.any { it.z == 14 } && tiles.any { it.z == 0 }, "${tiles.size}")
        // All of France is far more than one download may hold
        assertTrue(com.sanobld.suite.maps.data.tilesOf(42.0, -4.0, 51.0, 8.0).size > com.sanobld.suite.maps.data.OfflineMaps.MOST_TILES)
    }

    @Test
    fun otherServices() {
        val places = com.sanobld.suite.maps.data.parsePhoton(
            """{"features":[{"geometry":{"coordinates":[2.17,41.38]},"properties":{"name":"Plaça","city":"Barcelona","country":"España"}}]}""",
        )
        assertEquals("Barcelona, España", places.single().detail)
        val route = com.sanobld.suite.maps.data.parseOsrm(
            """{"routes":[{"distance":100,"duration":20,"legs":[{"steps":[
              {"geometry":"_izlhA~rlgdF_{geC~ywl@","name":"A","maneuver":{"type":"depart"}},
              {"geometry":"_kwzCn`{nI_seK_seK","name":"B","maneuver":{"type":"roundabout","modifier":"right","exit":2}},
              {"geometry":"_seK_seK_seK_seK","name":"C","maneuver":{"type":"exit roundabout","modifier":"right"}}
            ]}]}]}""",
        ).single()
        assertEquals(2, route.steps[1].exit)
        assertTrue(route.steps[1].until > route.steps[1].at)
        val sky = com.sanobld.suite.maps.data.parseOpenMeteo(
            """{"hourly":{"time":["2026-12-25T09:00","2026-12-25T10:00"],"temperature_2m":[3.4,5.6],"weather_code":[0,61],"wind_speed_10m":[10,20],"precipitation":[0,1.5]}}""",
            "2026-12-25T10:20:00Z",
        )
        assertEquals(6, sky.single().celsius)
        assertEquals(com.sanobld.suite.maps.data.Sky.Rain, sky.single().sky)
        val wav = com.sanobld.suite.maps.nav.Chime.wav()
        assertEquals("RIFF", wav.copyOfRange(0, 4).decodeToString())
        assertEquals(44 + com.sanobld.suite.maps.nav.Chime.samples.size * 2, wav.size)
    }

    private fun at(east: Double, north: Double) = LatLon(45.0 + north / 111_320.0, 4.0 + east / (111_320.0 * kotlin.math.cos(45.0 * kotlin.math.PI / 180)))

    @Test
    fun liveTraffic() {
        val events = com.sanobld.suite.maps.data.parseTomTom(
            """{"incidents":[
              {"type":"Feature","properties":{"iconCategory":6,"delay":420,"roadNumbers":["A6"],"events":[{"description":"Stationary traffic"}]},
               "geometry":{"type":"LineString","coordinates":[[4.0,45.001],[4.0,45.003]]}},
              {"type":"Feature","properties":{"iconCategory":1},"geometry":{"type":"Point","coordinates":[4.1,45.1]}},
              {"type":"Feature","properties":{"iconCategory":0},"geometry":{"type":"Point","coordinates":[4.1,45.1]}}
            ]}""",
        )
        assertEquals(2, events.size)
        assertEquals(420, events[0].delay)
        assertEquals("A6", events[0].road)
        // Northwards: the jam is ours; southwards, on the other side of the road, it is not
        val north = com.sanobld.suite.maps.data.Route((0..50).map { at(0.0, it * 10.0) }, emptyList(), 500.0, 60.0)
        val on = com.sanobld.suite.maps.data.eventsOn(north, events).single()
        assertTrue(on.until > on.at + 100, "${on.at} ${on.until}")
        assertEquals(480.0, north.copy(events = listOf(on)).expected)
        val south = com.sanobld.suite.maps.data.Route((50 downTo 0).map { at(0.0, it * 10.0) }, emptyList(), 500.0, 60.0)
        assertTrue(com.sanobld.suite.maps.data.eventsOn(south, events).isEmpty())
        assertEquals("3.99,44.99,4.01,45.01", com.sanobld.suite.maps.data.trafficBox(listOf(LatLon(45.0, 4.0)))!!.split(",").joinToString(",") { "${kotlin.math.round(it.toDouble() * 100) / 100}" })
    }

    @Test
    fun goesRoundAJam() {
        val request = com.sanobld.suite.maps.data.valhallaRequest(
            com.sanobld.suite.maps.data.RouteRequest(listOf(LatLon(45.0, 4.0), LatLon(45.1, 4.0)), com.sanobld.suite.maps.data.Travel.Car, around = listOf(LatLon(45.05, 4.0))),
        )
        assertTrue("exclude_locations" in request, request)
    }

    /** The arrow keeps up with the road between two positions, and goes on in a tunnel. */
    @Test
    fun motionFollowsTheRoad() {
        val route = com.sanobld.suite.maps.data.Route((0..200).map { at(0.0, it * 10.0) }, emptyList(), 2000.0, 100.0)
        val motion = com.sanobld.suite.maps.map.Motion()
        var t = 1_000_000_000L
        fun run(seconds: Double) = repeat((seconds * 60).toInt()) {
            t += 16_666_667
            motion.at(t)
        }
        fun metres() = (motion.at(t)!!.point.lat - 45.0) * 111_320.0
        fun told(done: Double, speed: Double) = motion.take(com.sanobld.suite.maps.map.Sample(at(0.0, done), 0.0, speed, route, done))
        // Positions every second at 20 m/s: the arrow is where the car is, not a second behind
        for (s in 0..5) {
            told(s * 20.0, 20.0)
            run(1.0)
        }
        assertTrue(kotlin.math.abs(metres() - 120) < 12, "${metres()}")
        // Nothing heard: a tunnel
        run(10.0)
        assertTrue(metres() in 290.0..330.0, "${metres()}")
        // Stopped: it settles and asks for no more frames
        told(330.0, 0.0)
        run(3.0)
        assertTrue(motion.still && kotlin.math.abs(metres() - 330) < 2, "${metres()} ${motion.still}")
    }

    @Test
    fun legsAndMonths() {
        val route = com.sanobld.suite.maps.data.Route((0..100).map { at(0.0, it * 10.0) }, emptyList(), 1000.0, 100.0)
        val ends = com.sanobld.suite.maps.map.legEnds(route, listOf(at(3.0, 400.0)))
        assertEquals(400.0, ends[0], 2.0)
        assertEquals(1000.0, ends[1], 2.0)
        val month = com.sanobld.suite.maps.data.MonthStat("2026-12", 1500.0, 90.0, 2, 1000.0)
        assertEquals(month, com.sanobld.suite.maps.data.MonthStat.read(month.write()))
    }
}
