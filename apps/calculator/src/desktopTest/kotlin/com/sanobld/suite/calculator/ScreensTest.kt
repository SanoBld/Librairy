@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.calculator

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sanobld.suite.calculator.convert.Rate
import com.sanobld.suite.calculator.convert.Rates
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.ui.theme.DesignStyle
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.time.Clock

/** Rates already on the device, so no test needs the network. */
fun savedRates(settings: SettingsStore) = settings.put(
    CalculatorPrefs.rates,
    Json.encodeToString(Rates(Clock.System.now().toEpochMilliseconds(), mapOf("USD" to Rate("1.25", "2026-12-23"), "GBP" to Rate("0.8", "2026-12-22")))),
)

/** Every screen in both designs, light and dark, at the sizes of a phone, a phone on its side and a computer. */
class ScreensTest {
    private fun each(run: (DesignStyle, Boolean, String) -> Unit) {
        for (style in DesignStyle.entries) for (dark in listOf(false, true)) run(style, dark, "${style.key}-${if (dark) "dark" else "light"}")
    }

    @Test
    fun phone() = each { style, dark, tag ->
        calculatorTest(style, dark, before = ::savedRates) {
            shot("$tag-0-empty")
            press("1", "2", "3", "4", "Multiplié par", "5", "Plus", "7", "Séparateur décimal", "5")
            shot("$tag-1-typing")
            press("Égal")
            waitForIdle()
            onNodeWithText("6\u00A0177,5").assertIsDisplayed()
            shot("$tag-2-result")
            press("Tout effacer", "Touches scientifiques")
            press("Racine carrée", "2", "Moins", "Sinus", "3", "0")
            waitForIdle()
            shot("$tag-3-scientific")
            press("Égal", "Tout effacer", "1", "Divisé par", "3", "Égal")
            waitForIdle()
            onNodeWithText("= 1/3").assertIsDisplayed()
            shot("$tag-4-fraction")
            press("Tout effacer", "1", "Divisé par", "0", "Égal")
            onNodeWithText("Division par 0 impossible").assertIsDisplayed()
            shot("$tag-5-error")
            press("Historique")
            waitForIdle()
            onNodeWithText("Aujourd'hui").assertIsDisplayed()
            shot("$tag-6-history")
            press("Fermer l'historique")
            waitForIdle()
            onAllNodesWithText("Aujourd'hui").assertCountEquals(0)
            press("Convertisseur")
            waitForIdle()
            onNodeWithText("Kilomètres").assertIsDisplayed()
            shot("$tag-7-converter")
            onNodeWithText("Devises").performClick()
            press("4", "2")
            waitForIdle()
            onNodeWithText("52,5").assertIsDisplayed()
            shot("$tag-8-currency")
            press("Retour")
            waitForIdle()
            press("Paramètres")
            onNodeWithText("Calcul").performClick()
            waitForIdle()
            onNodeWithText("Format des nombres").assertIsDisplayed()
            shot("$tag-9-settings")
        }
    }

    @Test
    fun computer() = each { style, dark, tag ->
        calculatorTest(style, dark, width = 1080, height = 720, before = ::savedRates) {
            press("Racine carrée", "2", "Plus", "8", "Égal")
            waitForIdle()
            shot("wide-$tag-1")
            press("Convertisseur")
            waitForIdle()
            shot("wide-$tag-2-converter")
        }
    }

    @Test
    fun otherSizes() {
        for (style in DesignStyle.entries) for ((name, w, h) in listOf(Triple("landscape", 891, 411), Triple("small", 320, 568), Triple("tablet", 800, 1200), Triple("window", 360, 560))) {
            calculatorTest(style, dark = true, width = w, height = h) {
                press("7", "Plus", "8", "Égal")
                waitForIdle()
                onAllNodesWithText("15").onFirst().assertIsDisplayed()
                if (name != "landscape") {
                    press("Touches scientifiques")
                    waitForIdle()
                }
                onNodeWithContentDescription("Sinus").assertIsDisplayed()
                onNodeWithContentDescription("0").assertIsDisplayed()
                shot("$name-${style.key}")
                press("Convertisseur")
                waitForIdle()
                shot("$name-${style.key}-converter")
            }
        }
    }
}
