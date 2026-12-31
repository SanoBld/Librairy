@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.maps

import kotlin.coroutines.EmptyCoroutineContext
import com.sanobld.suite.maps.data.addTrip
import kotlin.time.Duration.Companion.minutes
import kotlin.test.assertEquals
import com.sanobld.suite.maps.data.EventKind
import com.sanobld.suite.maps.data.RoadEvent
import com.sanobld.suite.maps.data.Turn
import com.sanobld.suite.maps.data.Step
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.Travel
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performTouchInput
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.SuiteRoot
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.nav.Fix
import com.sanobld.suite.maps.nav.Navigator
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.maps.nav.writePoi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.swing.Swing
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue
import com.sanobld.suite.maps.data.decodeTile
import com.sanobld.suite.maps.map.readTile
import com.sanobld.suite.maps.nav.wayMessage
import com.sanobld.suite.maps.nav.carMessage
import com.sanobld.suite.maps.nav.Here

private class Ctx(val nav: Navigator, val backend: FakeBackend, val gps: FakePositioner, val compass: FakeCompass, val voice: FakeSpeaker, val live: FakeLink)

private class FakeLink : com.sanobld.suite.maps.nav.LiveLink {
    var id: String? = null
    var closed = false
    var watch: (Int) -> Unit = {}
    val routes = mutableListOf<String>()
    val positions = mutableListOf<String>()
    override fun open(id: String, onViewers: (Int) -> Unit) {
        this.id = id
        watch = onViewers
    }
    override fun route(json: String) { routes += json }
    override fun position(json: String) { positions += json }
    override fun close() { closed = true }
    var convoyId: String? = null
    var hear: (String) -> Unit = {}
    val told = mutableListOf<String>()
    override fun convoy(id: String, leading: Boolean, onMessage: (String) -> Unit) {
        convoyId = id
        hear = onMessage
    }
    override fun tell(json: String) { told += json }
}

private fun mapsTest(dark: Boolean = false, width: Int = 411, height: Int = 891, language: String = "fr", fontScale: Float = 1f, test: DesktopComposeUiTest.(Ctx) -> Unit) {
    val settings = freshSettings()
    settings.put(Prefs.locale, language)
    settings.put(Prefs.accent, "blue")
    settings.put(Prefs.useDynamicColor, false)
    settings.put(Prefs.liteMode, "off")
    settings.put(Prefs.theme, if (dark) "dark" else "light")
    settings.put(MapsPrefs.home, writePoi(Start))
    settings.put(MapsPrefs.lastPosition, "45.757,4.8425")
    // The words of an alert wait for its sound: left out, they are said at once
    settings.put(MapsPrefs.chime, false)
    SuiteBootstrap.start(MapsApp, settings, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    val backend = FakeBackend()
    val gps = FakePositioner()
    val compass = FakeCompass()
    val voice = FakeSpeaker()
    val live = FakeLink()
    val nav = Navigator(settings, backend, gps, voice, CoroutineScope(SupervisorJob() + Dispatchers.Swing), folder = null, compass = compass, live = live, newLink = { live }, heavy = EmptyCoroutineContext, cameras = {
        // One camera in the middle of the route of the tests
        lyon().first().points.let { it[it.size / 2] }.let { "${it.lat},${it.lon},50" }
    })
    Maps.install(nav)
    runDesktopComposeUiTest(width = width, height = height, testTimeout = 5.minutes) {
        mainClock.autoAdvance = false
        setContent { CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) { SuiteRoot() } }
        settle()
        test(Ctx(nav, backend, gps, compass, voice, live))
    }
}

private fun DesktopComposeUiTest.settle(ms: Long = 1500) {
    repeat(6) {
        mainClock.advanceTimeBy(ms / 6)
        Thread.sleep(80) // Tiles and requests run on other threads
    }
    mainClock.advanceTimeBy(100)
}

private fun DesktopComposeUiTest.shot(name: String) {
    val folder = System.getProperty("suite.shots") ?: return
    settle(600)
    val file = File(folder, "maps/$name.png").apply { parentFile.mkdirs() }
    ImageIO.write(onAllNodes(isRoot())[0].captureToImage().toAwtImage(), "png", file)
}

private fun DesktopComposeUiTest.ui(block: () -> Unit) {
    runOnUiThread(block)
    settle()
}

class ScreensTest {
    /** A real tile is read: its paths need the graphics of the system, hence here. */
    @Test
    fun realTile() = mapsTest { _ ->
        val layers = decodeTile(bytes("tile-lyon.pbf"), setOf("transportation"))
        assertTrue(layers.single().features.size > 50)
        assertTrue(readTile(bytes("tile-lyon.pbf")).names.isNotEmpty())
    }

    @Test
    fun searchThenRouteThenGuide() = guide(dark = false)

    @Test
    fun searchThenRouteThenGuideInTheDark() = guide(dark = true)

    private fun guide(dark: Boolean) {
        mapsTest(dark) { c ->
            // The leaned map is slow to draw without a graphics chip: it has its own test
            c.nav.settings.put(MapsPrefs.view, "flat")
            val suffix = if (dark) "dark" else "light"
            ui { c.gps.listener!!(Fix(Start.point, heading = 120.0, accuracy = 30f)) }
            onNodeWithText("Où allez-vous ?").assertIsDisplayed()
            shot("home-$suffix")
            onNodeWithText("Où allez-vous ?").performClick()
            settle()
            onNode(hasSetTextAction()).performTextInput("tour")
            settle()
            shot("search-$suffix")
            onNodeWithText("Tour Eiffel").performClick()
            settle()
            onNodeWithText("Itinéraire").assertIsDisplayed()
            shot("place-$suffix")
            onNodeWithText("Itinéraire").performClick()
            settle()
            onNodeWithText("Démarrer").assertIsDisplayed()
            shot("routes-$suffix")
            onNodeWithText("Démarrer").performClick()
            settle()
            // The reminder about driving, once
            onNodeWithText("J'ai compris").performClick()
            settle()
            assertIs<Trip.Driving>(c.nav.trip.value)
            val route = (c.nav.trip.value as Trip.Driving).route
            ui { for (p in route.points.take(route.points.size / 3)) c.gps.listener!!(Fix(p, speed = 12.0, accuracy = 5f)) }
            onNodeWithContentDescription("Quitter").assertIsDisplayed()
            shot("driving-$suffix")
            onNodeWithContentDescription("Quitter").performClick()
            settle()
            onNodeWithText("Où allez-vous ?").assertIsDisplayed()
        }
    }

    /** Leaned, flat, north up, the whole route, and back. */
    @Test
    fun viewsWhileGuiding() = mapsTest { c ->
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.start() }
        val route = (c.nav.trip.value as Trip.Driving).route
        ui { c.gps.listener!!(Fix(route.points[route.points.size / 3], speed = 12.0, accuracy = 5f)) }
        shot("driving-tilted")
        onNodeWithContentDescription("Vue inclinée").performClick()
        settle()
        shot("driving-flat")
    }

    /** A trial build drives the trip on screen; the published one has no such button. */
    @Test
    fun testDrive() = mapsTest { c ->
        ui { c.nav.plan(Goal, from = Start) }
        onNodeWithText("Simuler").assertDoesNotExist()
        Maps.testDrive = true
        try {
            ui { c.nav.plan(Goal, from = Start) }
            ui { c.nav.replan() }
            onNodeWithText("Simuler").performClick()
            settle(3000)
            assertEquals(true, (c.nav.trip.value as Trip.Driving).simulated)
            shot("test-drive")
            ui { c.nav.stop() }
        } finally {
            Maps.testDrive = false
        }
    }

    @Test
    fun savedTripsAndSettings() = mapsTest { c ->
        ui { c.nav.settings.put(MapsPrefs.trips, true) }
        ui { c.nav.plan(Goal, from = Start) }
        mainClock.autoAdvance = true
        onNodeWithText("Enregistrer ce trajet").performScrollTo().performClick()
        mainClock.autoAdvance = false
        settle()
        shot("plan-save")
        onNodeWithText("Valider").performClick()
        settle()
        assertEquals(1, c.nav.settings.get(MapsPrefs.plans).size)
        ui { c.nav.stop() }
        onNodeWithText("Trajets prévus").assertExists()
        onNodeWithContentDescription("Paramètres").performClick()
        settle()
        shot("settings")
        onNodeWithText("Trajets").performClick()
        settle()
        shot("settings-routes")
    }

    @Test
    fun nightNearATurn() = mapsTest(dark = true) { c ->
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.start() }
        val route = (c.nav.trip.value as Trip.Driving).route
        ui { c.gps.listener!!(Fix(route.points[route.points.size / 2], speed = 9.0, accuracy = 5f)) }
        settle()
        shot("driving-night")
    }

    @Test
    fun northUpAndOverview() = mapsTest { c ->
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.start() }
        ui { c.gps.listener!!(Fix(Start.point, speed = 12.0, accuracy = 5f)) }
        onNodeWithContentDescription("Vue inclinée").performClick()
        settle()
        onNodeWithContentDescription("Vue de dessus").performClick()
        settle()
        onNodeWithContentDescription("Nord en haut").performClick()
        settle()
        onNodeWithContentDescription("Voir tout le trajet").performClick()
        settle()
        onNodeWithText("Recentrer").assertIsDisplayed()
        shot("driving-overview")
        onNodeWithText("Recentrer").performClick()
        settle()
    }

    @Test
    fun liveSharing() = mapsTest { c ->
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.start() }
        val route = (c.nav.trip.value as Trip.Driving).route
        ui { c.gps.listener!!(Fix(route.points[2], speed = 10.0, accuracy = 5f)) }
        onNodeWithContentDescription("Quitter").performTouchInput { swipe(Offset(200f, center.y), Offset(200f, center.y - 400f), 200) }
        settle()
        onNodeWithText("Partager mon trajet en direct").performClick()
        settle()
        val link = c.nav.sharing.value!!.link
        assertTrue(Regex(".*/assets/live/#map-[0-9a-f]{32}").matches(link), link)
        assertTrue(link.endsWith(c.live.id!!))
        assertTrue(c.live.routes.single().startsWith("{\"t\":\"route\""))
        assertTrue(c.live.positions.first().contains("\"eta\""))
        ui { c.live.watch(2) }
        onNodeWithText("Personnes qui suivent : 2").assertExists()
        shot("driving-live")
        ui { c.nav.stop() }
        assertTrue(c.live.closed && c.nav.sharing.value == null)
    }

    /** Another car shows on the map, with its name and the way it takes. */
    @Test
    fun convoy() = mapsTest { c ->
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.start() }
        val route = (c.nav.trip.value as Trip.Driving).route
        ui { c.gps.listener!!(Fix(route.points[1], speed = 14.0, accuracy = 5f)) }
        ui { c.nav.convoy.start("Noham") }
        val ahead = route.points[3]
        ui { c.live.hear(wayMessage("b", route.points)) }
        ui { c.live.hear(carMessage("b", "Alex", Here(ahead, 20.0, "Gare", route.points))) }
        settle()
        shot("convoy-map")
        onNodeWithContentDescription("Quitter").performTouchInput { swipe(Offset(200f, center.y), Offset(200f, center.y - 500f), 200) }
        settle()
        onNodeWithText("Alex").assertExists()
        shot("convoy-panel")
        assertTrue(c.live.told.any { it.contains("\"t\":\"car\"") })
        ui { c.nav.convoy.leave() }
        assertTrue(c.live.closed && c.nav.convoy.state.value == null)
    }

    @Test
    fun speedWithOnlyTheSound() = mapsTest { c ->
        c.nav.settings.put(MapsPrefs.speedWarn, "sound")
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.start() }
        val route = (c.nav.trip.value as Trip.Driving).route
        ui { c.gps.listener!!(Fix(route.points[2], speed = 40.0, accuracy = 5f)) }
        assertEquals(1, c.voice.chimes)
        assertTrue("Attention, vitesse." !in c.voice.said, "${c.voice.said}")
    }

    @Test
    fun whatTheMapShows() = mapsTest { c ->
        ui { c.nav.settings.put(MapsPrefs.hidden, listOf("food", "shops", "streets")) }
        settle()
        shot("filtered")
        ui { c.nav.settings.put(MapsPrefs.buildings, "flat") }
        settle()
    }

    /** Pulled up while guiding: a stop searched by hand, the turns, what is avoided, the works ahead. */
    @Test
    fun drivingSheet() = mapsTest { c ->
        ui { c.nav.plan(Goal, from = Start) }
        onNodeWithText("× Travaux", substring = true).assertExists()
        ui { c.nav.start() }
        val route = (c.nav.trip.value as Trip.Driving).route
        ui { c.gps.listener!!(Fix(route.points[2], speed = 30.0, accuracy = 5f)) }
        assertTrue("Attention, vitesse." in c.voice.said, "${c.voice.said}")
        onNodeWithContentDescription("Quitter").performTouchInput { swipe(Offset(200f, center.y), Offset(200f, center.y - 400f), 200) }
        settle()
        onNodeWithText("Ajouter une étape").assertIsDisplayed()
        onNodeWithText("Partager l’arrivée").assertIsDisplayed()
        shot("driving-sheet")
        onNodeWithText("Ajouter une étape").performClick()
        settle()
        onNode(hasSetTextAction()).performTextInput("tour")
        settle()
        onNodeWithText("Tour Eiffel").performClick()
        settle()
        assertEquals("Tour Eiffel", (c.nav.trip.value as Trip.Driving).via.single().name)
        shot("driving-with-stop")
    }

    /** Typing, correcting, clearing; then the route: by bike, on foot, a stop added and removed. */
    @Test
    fun searchAndChange() = mapsTest { c ->
        ui { c.gps.listener!!(Fix(Start.point, accuracy = 20f)) }
        onNodeWithText("Où allez-vous ?").performClick()
        settle()
        onNode(hasSetTextAction()).performTextInput("zzzz")
        settle()
        onNodeWithText("Aucun résultat.").assertIsDisplayed()
        onNodeWithContentDescription("Effacer le texte").performClick()
        settle()
        onNode(hasSetTextAction()).performTextInput("tour")
        settle()
        onNodeWithText("Tour Eiffel").performClick()
        settle()
        onNodeWithText("Itinéraire").performClick()
        settle()
        onNodeWithContentDescription("À pied").performClick()
        settle()
        assertEquals(Travel.Walk, c.backend.asked.last().travel)
        onNodeWithText("Ajouter une étape").performClick()
        settle()
        onNode(hasSetTextAction()).performTextInput("tour")
        settle()
        onNodeWithText("Tour Eiffel").performClick()
        settle()
        assertEquals(1, (c.nav.trip.value as Trip.Planning).via.size)
        onNodeWithContentDescription("Retirer l'étape").performClick()
        settle()
        assertEquals(0, (c.nav.trip.value as Trip.Planning).via.size)
        onNodeWithContentDescription("Fermer").performClick()
        settle()
        onNodeWithText("Où allez-vous ?").assertIsDisplayed()
    }

    /** The fingers on the map: a long press names the point, two fingers going up lean it, then it turns with the phone. */
    @Test
    fun touchTheMap() = mapsTest { c ->
        ui { c.gps.listener!!(Fix(Start.point, accuracy = 20f)) }
        onNodeWithContentDescription("Carte").performTouchInput {
            down(0, Offset(130f, 420f))
            down(1, Offset(280f, 420f))
            for (i in 1..10) {
                updatePointerTo(0, Offset(130f, 420f - 12f * i))
                updatePointerTo(1, Offset(280f, 420f - 12f * i))
                move()
            }
            up(0)
            up(1)
        }
        settle()
        onNodeWithContentDescription("Vue à plat").assertExists()
        shot("leaned-by-hand")
        onNodeWithContentDescription("Carte").performTouchInput { longClick(Offset(200f, 300f)) }
        settle()
        onNodeWithText("12 Rue de la République").assertIsDisplayed()
        onNodeWithContentDescription("Fermer").performClick()
        settle()
        onNodeWithContentDescription("Vue à plat").performClick()
        settle()
        // Already where one is: the button turns the map with the phone
        onNodeWithContentDescription("Ma position").performClick()
        settle()
        ui { c.compass.listener!!(90.0) }
        onNodeWithContentDescription("Remettre le nord en haut").assertExists()
        shot("heading-up")
        onNodeWithContentDescription("Ma position").performClick()
        settle()
        onNodeWithContentDescription("Remettre le nord en haut").assertDoesNotExist()
    }

    @Test
    fun wideWindowAndArabic() {
        mapsTest(width = 1280, height = 800) { c ->
            ui { c.nav.plan(Goal, from = Start) }
            onNodeWithText("Démarrer").assertIsDisplayed()
            shot("wide-routes")
        }
        mapsTest(language = "ar") { c ->
            ui { c.nav.plan(Goal, from = Start) }
            onAllNodesWithText("انطلق").onFirst().assertIsDisplayed()
            shot("arabic-routes")
        }
    }

    @Test
    fun homeGoesAtOnce() = mapsTest { c ->
        onNodeWithText("Domicile").performClick()
        settle()
        assertIs<Trip.Planning>(c.nav.trip.value)
    }

    /** The new screens: around with fuel prices, a shop card, the map styles, public transport. */
    @Test
    fun aroundLayersAndTransit() = mapsTest { c ->
        ui { c.gps.listener!!(Fix(Start.point, accuracy = 20f)) }
        onNodeWithContentDescription("Type de carte").performClick()
        settle()
        onNodeWithText("Satellite").assertIsDisplayed()
        shot("layers")
        onNodeWithText("Transports").performClick()
        settle()
        onNodeWithText("Vélo").performClick()
        settle()
        shot("layers-transit")
    }

    @Test
    fun fuelAround() = mapsTest(height = 891) { c ->
        ui { c.gps.listener!!(Fix(Start.point, accuracy = 20f)) }
        onNodeWithText("Où allez-vous ?").performClick()
        settle()
        onNode(hasSetTextAction()).performTextInput("carbu")
        settle()
        onAllNodesWithText("Carburant").onFirst().performClick()
        settle()
        onNodeWithText("Les moins chères").assertIsDisplayed()
        shot("fuel")
    }

    @Test
    fun publicTransport() = mapsTest { c ->
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.travelBy(com.sanobld.suite.maps.data.Travel.Transit) }
        onNodeWithText("Transports : Transitous (transitous.org/sources)").assertExists()
        shot("transit")
    }

    @Test
    fun searchAndPlaceCard() = mapsTest(dark = true) { c ->
        ui { c.gps.listener!!(Fix(Start.point, accuracy = 20f)) }
        shot("home-new-dark")
        onNodeWithText("Où allez-vous ?").performClick()
        settle()
        onNode(hasSetTextAction()).performTextInput("tour")
        settle()
        onNodeWithText("Tour Eiffel").performClick()
        settle()
        onNodeWithContentDescription("Partager").assertIsDisplayed()
        shot("place-new-dark")
    }
}

class TurnTest {
    /** Coming to a turn, then pulling the sheet and picking another colour. */
    @Test
    fun comingToATurn() = mapsTest { c ->
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.start() }
        val route = (c.nav.trip.value as Trip.Driving).route
        val turn = route.steps.first { it.at > 0 && com.sanobld.suite.maps.map.notable(it.turn) && route.along[it.at] > 600 }
        for ((label, back) in listOf("far" to 500.0, "near" to 120.0, "at" to 40.0)) {
            val metres = (route.along[turn.at] - back).coerceAtLeast(1.0)
            val i = route.along.indexOfLast { it <= metres }
            ui { c.gps.listener!!(Fix(route.points[i], speed = 12.0, accuracy = 5f)) }
            settle()
            shot("turn-$label")
        }
    }

    @Test
    fun layersAndColours() = mapsTest { c ->
        ui { c.gps.listener!!(Fix(Start.point, heading = 120.0, accuracy = 30f)) }
        onNodeWithContentDescription("Type de carte").performClick()
        settle()
        shot("layers")
        onNodeWithText("Télécharger cette zone").assertIsDisplayed()
        onNodeWithText("Type de carte").performTouchInput { swipe(Offset(100f, center.y), Offset(100f, center.y - 400f), 200) }
        settle()
        shot("layers-full")
    }

    /** A phone lying on its side: the panel on the left, the position beside it. */
    @Test
    fun sideways() = mapsTest(width = 891, height = 411) { c ->
        ui { c.gps.listener!!(Fix(Start.point, heading = 120.0, accuracy = 30f)) }
        shot("side-home")
        ui { c.nav.plan(Goal, from = Start) }
        shot("side-routes")
        ui { c.nav.start() }
        val route = (c.nav.trip.value as Trip.Driving).route
        ui { c.gps.listener!!(Fix(route.points[route.points.size / 2], speed = 20.0, accuracy = 5f)) }
        settle()
        shot("side-driving")
    }

    /** Close to the end by car: the car parks are offered. */
    @Test
    fun arrivingOffersParking() = mapsTest { c ->
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.start() }
        val route = (c.nav.trip.value as Trip.Driving).route
        val i = route.along.indexOfFirst { it > route.length - 450 }
        ui { for (p in listOf(route.points[i / 2], route.points[i])) c.gps.listener!!(Fix(p, speed = 8.0, accuracy = 5f)) }
        settle()
        onNodeWithText("Se garer").assertIsDisplayed()
        shot("arriving")
        onNodeWithText("Se garer").performClick()
        settle()
        shot("arriving-parkings")
    }

    /** A long jam ahead and another way round it: offered, and taken at a touch. */
    @Test
    fun fasterRouteOffered() = mapsTest { c ->
        fun at(east: Double, north: Double) = LatLon(45.75 + north / 111_320.0, 4.83 + east / (111_320.0 * kotlin.math.cos(45.75 * kotlin.math.PI / 180)))
        fun way(points: List<LatLon>, seconds: Double) = Route(points, listOf(Step(Turn.Arrive, "Arrivée.", "", points.lastIndex)), points.size * 50.0, seconds)
        val straight = way((0..80).map { at(0.0, it * 50.0) }, 400.0)
        val round = way((0..20).map { at(0.0, it * 50.0) } + (1..8).map { at(it * 50.0, 1000.0) } + (21..80).map { at(400.0, it * 50.0) } + (7 downTo 0).map { at(it * 50.0, 4000.0) }, 480.0)
        c.backend.routed = { if (it.around.isEmpty()) listOf(straight) else listOf(round) }
        ui { c.nav.settings.put(MapsPrefs.trafficKey, "abc") }
        ui { c.nav.plan(Poi("Ailleurs", "", at(0.0, 4000.0)), from = Poi("Ici", "", at(0.0, 0.0))) }
        c.backend.jams = listOf(
            RoadEvent(EventKind.Jam, (40..56).map { at(0.0, it * 50.0) }, "D 1", "", delay = 600, live = true),
        )
        ui { c.nav.start() }
        ui { c.gps.listener!!(Fix(at(0.0, 100.0), speed = 10.0, accuracy = 5f)) }
        settle()
        assertTrue((c.nav.trip.value as Trip.Driving).faster != null)
        onNodeWithText("Prendre").assertIsDisplayed()
        shot("faster")
        onNodeWithText("Prendre").performClick()
        settle()
        assertEquals(round.points, (c.nav.trip.value as Trip.Driving).route.points)
    }

    /** From the settings: an area is framed on the map and downloaded. */
    @Test
    fun pickingAnArea() = mapsTest { c ->
        onNodeWithContentDescription("Paramètres").performClick()
        settle()
        onNodeWithText("Cartes hors ligne").performClick()
        settle()
        onNodeWithText("Ajouter une zone").performClick()
        settle()
        shot("area")
        onNodeWithText("Télécharger").assertIsDisplayed()
    }
}

/** The same screens on many shapes of screen: a small phone, large text, on its side, a tablet, a desktop. */
class SizesTest {
    private fun every(name: String, width: Int, height: Int, fontScale: Float = 1f, dark: Boolean = false, flat: Boolean = false) =
        mapsTest(dark = dark, width = width, height = height, fontScale = fontScale) { c ->
            if (flat) c.nav.settings.put(MapsPrefs.view, "north")
            ui { c.gps.listener!!(Fix(Start.point, heading = 120.0, accuracy = 30f)) }
            shot("size-$name-1home")
            ui { c.nav.plan(Goal, from = Start) }
            ui { c.nav.addStop(Poi("Parc de la Tête d’Or", "", LatLon(45.772, 4.852))) }
            shot("size-$name-2routes")
            ui { c.nav.start() }
            val route = (c.nav.trip.value as Trip.Driving).route
            val i = route.points.size / 2
            ui { c.gps.listener!!(Fix(route.points[i - 1], speed = 14.0, accuracy = 5f)) }
            ui { c.gps.listener!!(Fix(route.points[i], speed = 20.0, accuracy = 5f)) }
            settle()
            shot("size-$name-3driving")
            onNodeWithContentDescription("Quitter").assertIsDisplayed()
        }

    @Test fun smallPhone() = every("small", 320, 568)
    @Test fun largeText() = every("text", 360, 740, fontScale = 1.5f)
    @Test fun sideways() = every("side", 740, 360)
    @Test fun square() = every("square", 700, 700)
    @Test fun tablet() = every("tablet", 800, 1280, flat = true)
    // Drawn without a graphics chip here: the large screens are checked from straight above
    @Test fun desktop() = every("desktop", 1440, 900, dark = true, flat = true)

    @Test
    fun statistics() = mapsTest { c ->
        ui { c.nav.settings.addTrip("2026-11", 812_000.0, 36_000.0) }
        ui { c.nav.settings.addTrip("2026-12", 214_500.0, 9_000.0) }
        onNodeWithContentDescription("Paramètres").performClick()
        settle()
        onNodeWithText("Statistiques").performClick()
        settle()
        onNodeWithText("parcourus en voiture").assertIsDisplayed()
        shot("stats")
    }

    /** Rolling without a route: followed from behind; the filters are buttons; a kind held down comes first. */
    @Test
    fun rollingFiltersAndPins() = mapsTest { c ->
        ui { c.gps.listener!!(Fix(Start.point, heading = 40.0, accuracy = 80f)) }
        shot("home-doubt")
        onNodeWithText("Restos").performClick()
        settle()
        assertTrue("food" in c.nav.settings.get(MapsPrefs.hidden))
        for (puck in listOf("arrow", "chevron", "dot")) {
            ui { c.nav.settings.put(MapsPrefs.puck, puck) }
            ui { c.gps.listener!!(Fix(Start.point, heading = 40.0, speed = 12.0, accuracy = 5f)) }
            settle()
            shot("cruise-$puck")
        }
        ui { c.gps.listener!!(Fix(Start.point, heading = 40.0, speed = 0.0, accuracy = 5f)) }
    }

    /** A button of the home panel held and slid takes another place, the four of the top row too. */
    @Test
    fun holdAndSlideToArrange() = mapsTest { c ->
        settle()
        val home = onNodeWithText("Domicile").fetchSemanticsNode().boundsInRoot
        val parking = onNodeWithText("Me garer ici").fetchSemanticsNode().boundsInRoot
        onNodeWithText("Domicile").performTouchInput { down(center) }
        mainClock.advanceTimeBy(900)
        onRoot().performTouchInput {
            val way = parking.center - home.center
            for (i in 1..8) moveBy(way / 8f)
            up()
        }
        settle()
        shot("home-arranged")
        assertEquals(listOf("work", "park", "home", "favorite"), c.nav.settings.get(MapsPrefs.order).take(4))
        // A press afterwards is still a press: it leads home
        onNodeWithText("Domicile").performClick()
        settle()
        assertTrue(c.nav.trip.value is Trip.Planning)
    }

    /** While guiding: the suggestions, the music, a speed bump ahead. */
    @Test
    fun suggestionsAndBumps() = mapsTest { c ->
        val points = lyon().first().points
        c.backend.bumps = listOf(RoadEvent(EventKind.Bump, listOf(points[points.size / 3 + 2]), "", ""))
        ui { c.nav.settings.put(MapsPrefs.music, true) }
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.start() }
        ui { c.gps.listener!!(Fix(points[points.size / 3], speed = 12.0, accuracy = 5f)) }
        settle()
        assertTrue((c.nav.trip.value as Trip.Driving).route.events.any { it.event.kind == EventKind.Bump })
        shot("driving-suggestions")
    }

    /** On a bike: what the way may avoid, its relief and the effort. */
    @Test
    fun bikeRouteWithItsRelief() = mapsTest { c ->
        ui { c.nav.settings.put(MapsPrefs.travel, "bike") }
        ui { c.nav.plan(Goal, from = Start) }
        onNodeWithText("Routes calmes").performClick()
        settle()
        assertTrue(c.backend.asked.last().calm)
        onNodeWithText("kcal", substring = true).assertExists()
        shot("bike-route")
    }
}
