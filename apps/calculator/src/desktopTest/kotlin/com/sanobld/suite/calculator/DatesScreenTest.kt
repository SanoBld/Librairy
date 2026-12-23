@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.calculator

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.sanobld.suite.ui.theme.DesignStyle
import kotlin.test.Test

class DatesScreenTest {
    @Test
    fun dates() {
        for (style in DesignStyle.entries) for (dark in listOf(false, true)) {
            val name = "${style.key}-${if (dark) "dark" else "light"}"
            calculatorTest(style, dark) {
                shot("$name-10-home")
                onNodeWithContentDescription("Calcul de dates").performClick()
                waitForIdle()
                shot("$name-11-gap")
                onNodeWithText("Du · Aujourd'hui").performClick()
                waitForIdle()
                shot("$name-13-calendar")
                onNodeWithText("OK").performClick()
                waitForIdle()
                onNodeWithText("Ajouter ou soustraire").performClick()
                waitForIdle()
                press("Champ suivant", "7", "Tout effacer")
                press("4", "5")
                waitForIdle()
                shot("$name-12-shift")
            }
        }
        for ((w, h) in listOf(320 to 568, 1080 to 720)) calculatorTest(width = w, height = h) {
            shot("size-$w-home")
            onNodeWithContentDescription("Calcul de dates").performClick()
            waitForIdle()
            shot("size-$w-gap")
            onNodeWithText("Ajouter ou soustraire").performClick()
            waitForIdle()
            shot("size-$w-shift")
        }
    }
}
