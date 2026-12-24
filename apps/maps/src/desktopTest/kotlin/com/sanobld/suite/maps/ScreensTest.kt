@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.maps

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
import androidx.compose.ui.test.performClick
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

private class Ctx(val nav: Navigator, val backend: FakeBackend, val gps: FakePositioner)

private fun mapsTest(dark: Boolean = false, width: Int = 411, height: Int = 891, language: String = "fr", test: DesktopComposeUiTest.(Ctx) -> Unit) {
    val settings = freshSettings()
    settings.put(Prefs.locale, language)
    settings.put(Prefs.accent, "blue")
    settings.put(Prefs.useDynamicColor, false)
    settings.put(Prefs.liteMode, "off")
    settings.put(Prefs.theme, if (dark) "dark" else "light")
    settings.put(MapsPrefs.home, writePoi(Start))
    settings.put(MapsPrefs.lastPosition, "45.757,4.8425")
    SuiteBootstrap.start(MapsApp, settings, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    val backend = FakeBackend()
    val gps = FakePositioner()
    val nav = Navigator(settings, backend, gps, FakeSpeaker(), CoroutineScope(SupervisorJob() + Dispatchers.Swing), folder = null, cameras = {
        // One camera in the middle of the route of the tests
        lyon().first().points.let { it[it.size / 2] }.let { "${it.lat},${it.lon},50" }
    })
    Maps.install(nav)
    runDesktopComposeUiTest(width = width, height = height) {
        mainClock.autoAdvance = false
        setContent { CompositionLocalProvider(LocalDensity provides Density(1f)) { SuiteRoot() } }
        settle()
        test(Ctx(nav, backend, gps))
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
            onNodeWithText("Quitter").assertIsDisplayed()
            shot("driving-$suffix")
            onNodeWithText("Quitter").performClick()
            settle()
            onNodeWithText("Où allez-vous ?").assertIsDisplayed()
        }
    }

    /** Leaned, flat, north up, the whole route, and back. */
    @Test
    fun viewsWhileGuiding() = mapsTest { c ->
        ui { c.nav.plan(Goal, from = Start) }
        ui { c.nav.start(simulated = false) }
        val route = (c.nav.trip.value as Trip.Driving).route
        ui { c.gps.listener!!(Fix(route.points[route.points.size / 3], speed = 12.0, accuracy = 5f)) }
        onNodeWithContentDescription("Vue inclinée").performClick()
        settle()
        shot("driving-flat")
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
