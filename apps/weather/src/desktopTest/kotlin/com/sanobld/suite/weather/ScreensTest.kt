@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.weather

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.weather.data.QuotaException
import com.sanobld.suite.weather.data.WeatherPrefs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScreensTest {
    private fun source() = FakeSource { p ->
        when (p.id) {
            Tokyo.id -> demoForecast(61, night = true, zone = "Asia/Tokyo", offset = 32_400, warm = 12.0)
            NewYork.id -> demoForecast(73, zone = "America/New_York", offset = -18_000, warm = -4.0)
            else -> demoForecast(2, rain = List(16) { if (it in 2..6) 0.4 * (it - 1) else 0.0 })
        }
    }.apply { alerts = listOf(DemoAlert) }

    @Test
    fun forecastInBothDesigns() {
        for (style in DesignStyle.entries) for (dark in listOf(false, true)) weatherTest(source(), listOf(Paris, Tokyo, NewYork), style, dark, height = 3000) {
            onNodeWithText(if (style == DesignStyle.Nothing) "10°C" else "10°").assertIsDisplayed()
            onNodeWithText("Partiellement nuageux").assertIsDisplayed()
            onNodeWithText("Vent violent").assertIsDisplayed()
            onNodeWithText("Pluie dans 25 min").assertIsDisplayed()
            shot("forecast-${style.key}-${if (dark) "dark" else "light"}")
        }
    }

    @Test
    fun wideWindow() {
        for (style in DesignStyle.entries) weatherTest(source(), listOf(Paris, Tokyo, NewYork), style, dark = style == DesignStyle.Nothing, width = 1440, height = 900) {
            onNodeWithText("Partiellement nuageux").assertIsDisplayed()
            shot("wide-${style.key}")
            onNodeWithText("Tokyo").performClick()
            settle()
            onNodeWithText("Pluie faible").assertIsDisplayed()
        }
    }

    @Test
    fun everySky() {
        for (style in DesignStyle.entries) for ((code, night) in listOf(0 to false, 0 to true, 3 to false, 45 to false, 65 to false, 75 to true, 95 to false, 66 to false)) {
            weatherTest(FakeSource { demoForecast(code, night) }, style = style, dark = night, height = 420) { shot("sky-${style.key}-$code-${if (night) "night" else "day"}") }
        }
    }

    /** The sky moves, and stops when animations are turned down or the setting is off. */
    @Test
    fun skyMovesUnlessAskedNot() {
        for (style in DesignStyle.entries) {
            for ((moves, before) in listOf<Pair<Boolean, (com.sanobld.suite.data.SettingsStore) -> Unit>>(
                true to {}, false to { it.put(Prefs.animLevel, 1) }, false to { it.put(WeatherPrefs.animatedSky, false) },
            )) weatherTest(FakeSource { demoForecast(65) }, style = style, before = before) {
                val a = screen().toPixelMap().buffer
                mainClock.advanceTimeBy(300)
                val b = screen().toPixelMap().buffer
                assertEquals(moves, !a.contentEquals(b), "$style")
            }
        }
    }

    @Test
    fun dayPageOpensAndCloses() {
        for (style in DesignStyle.entries) weatherTest(source(), style = style, height = 2400) {
            onAllNodesWithText("Vendredi").onFirst().performScrollTo().performClick()
            for (i in 0..5) {
                mainClock.advanceTimeBy(64)
                shot("day-open-${style.key}-$i")
            }
            settle()
            onNodeWithText("Vendredi 25 décembre").assertIsDisplayed()
            shot("day-${style.key}")
            onNodeWithContentDescription("Retour").performClick()
            settle()
            onAllNodesWithText("Vendredi 25 décembre").assertCountEquals(0)
        }
    }

    @Test
    fun alertShowsTheWordsOfTheService() = weatherTest(source()) {
        onNodeWithText("Vent violent").performScrollTo().performClick()
        settle()
        shot("alert")
        onNodeWithText("METEO-FRANCE").assertExists()
        onNodeWithText("Vigilance jaune avalanches").assertExists()
    }

    @Test
    fun airPage() = weatherTest(source(), height = 3000) {
        onNodeWithText("Qualité de l'air").performClick()
        settle()
        onNodeWithText("Indice européen").assertIsDisplayed()
        shot("air")
    }

    @Test
    fun hourModes() {
        for (style in DesignStyle.entries) weatherTest(source(), style = style, height = 3000) {
            // In the Nothing design the choice is on the page the card opens
            if (style == DesignStyle.Nothing) {
                onNodeWithText("Heure par heure").performClick()
                settle()
            }
            onNodeWithText("Risque de pluie").performClick()
            settle()
            shot("hours-rain-${style.key}")
            onAllNodesWithText("Vent").onFirst().performClick()
            settle()
            shot("hours-wind-${style.key}")
        }
    }

    @Test
    fun searchAddsAPlace() {
        for (style in DesignStyle.entries) weatherTest(source(), listOf(Paris, Tokyo, NewYork), style) { repo ->
            onAllNodesWithContentDescription("Lieux").onFirst().performClick()
            settle()
            shot("places-${style.key}")
            onNode(hasSetTextAction()).performTextInput("Bordeaux")
            settle()
            shot("search-${style.key}")
            onAllNodes(hasText("Bordeaux") and !hasSetTextAction()).onFirst().performClick()
            settle()
            assertEquals("Bordeaux", repo.places.value.last().name)
            assertEquals(repo.places.value.last().id, repo.selected.value)
            onAllNodesWithText("Bordeaux").onFirst().assertIsDisplayed()
        }
    }

    @Test
    fun firstLaunch() = weatherTest(places = emptyList()) {
        onNodeWithText("Quel temps fait-il ?").assertIsDisplayed()
        shot("welcome")
        onNodeWithText("Chercher une ville").performClick()
        settle()
        onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun refusalKeepsTheForecast() {
        val s = source()
        var now = NOW
        weatherTest(s, clock = { now }) { repo ->
            s.fail = QuotaException("Daily API request limit exceeded. Please try again tomorrow.")
            now += 2 * 3_600_000
            onNodeWithContentDescription("Actualiser").performClick()
            settle()
            assertTrue(repo.states.value.getValue(Paris.id).forecast != null)
            onNodeWithText("Le service météo gratuit est très demandé. Nouvel essai plus tard.").assertExists()
            onNodeWithText("Mis à jour il y a 2 h").assertExists()
            val calls = s.calls
            onNodeWithContentDescription("Actualiser").performClick()
            settle()
            assertEquals(calls, s.calls, "asked again while the service refuses")
        }
    }

    @Test
    fun nothingSavedAndNoNetwork() = weatherTest(FakeSource().apply { fail = java.io.IOException("offline") }) {
        onNodeWithText("Pas de connexion à Internet.").assertIsDisplayed()
        shot("offline")
    }

    @Test
    fun mapTab() {
        for (style in DesignStyle.entries) weatherTest(source(), style = style, dark = style == DesignStyle.Nothing) {
            onNodeWithContentDescription("Carte").performClick()
            settle()
            settle()
            shot("map-${style.key}")
            val a = screen().toPixelMap().buffer
            onNodeWithContentDescription("Zoomer").performClick()
            settle()
            assertTrue(!a.contentEquals(screen().toPixelMap().buffer))
            onNodeWithContentDescription("Revenir à Paris").assertIsDisplayed()
        }
    }

    @Test
    fun unitsChangeTheScreen() = weatherTest(source(), before = { it.put(WeatherPrefs.temp, "f"); it.put(WeatherPrefs.wind, "mph"); it.put(WeatherPrefs.hour12, true) }, height = 3000) {
        onAllNodesWithText("51°").onFirst().assertIsDisplayed()
        shot("units")
    }

    @Test
    fun hiddenBlocksStayHidden() = weatherTest(source(), before = { it.put(WeatherPrefs.blocks, listOf("moon", "daily")) }, height = 2000) {
        onNodeWithText("Lune").assertIsDisplayed()
        onAllNodesWithText("Qualité de l'air").assertCountEquals(0)
    }

    @Test
    fun arabicAndBigText() = weatherTest(source(), listOf(Paris, Tokyo), before = { it.put(Prefs.locale, "ar"); it.put(Prefs.textScale, 1.5) }, height = 3000) {
        onNodeWithText("غائم جزئيًا").assertIsDisplayed()
        shot("arabic")
    }

    @Test
    fun settingsPages() = weatherTest(source()) {
        onNodeWithContentDescription("Paramètres").performClick()
        settle()
        onNodeWithText("Unités").performClick()
        settle()
        shot("settings-units")
        onNodeWithText("Horloge sur 12 heures").assertExists()
    }
}
