@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite

import com.sanobld.suite.ui.theme.NothingStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.ui.theme.DesignStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class NavigationTest {
    private val pages = listOf("Apparence" to "appearance", "Langue" to "language", "Animations" to "animations", "À propos" to "about")

    /** Every tab and every settings page opens, shows its title and closes, in both designs, light and dark. */
    @Test
    fun everyPageOpensInBothDesigns() {
        for (style in DesignStyle.entries) for (dark in listOf(false, true)) {
            val tag = "${style.key}-${if (dark) "dark" else "light"}"
            suiteTest(style = style, dark = dark) {
                shot("$tag-tab1")
                onNodeWithContentDescription("Deux").performClick()
                onNodeWithText("Rien ici").assertIsDisplayed()
                shot("$tag-tab2")
                onNodeWithContentDescription("Paramètres").performClick()
                onNodeWithText("Interface").assertIsDisplayed()
                shot("$tag-settings")
                for ((title, name) in pages) {
                    onAllNodesWithText(title).onFirst().performScrollTo().performClick()
                    waitForIdle()
                    shot("$tag-$name")
                    onNodeWithContentDescription("Retour").performClick()
                    waitForIdle()
                    onNodeWithText("Interface").assertIsDisplayed()
                }
            }
        }
    }

    @Test
    fun changingTheDesignAppliesAtOnce() = suiteTest(dark = true) { settings ->
        val before = pageColor()
        onNodeWithContentDescription("Paramètres").performClick()
        onNodeWithText("Apparence").performClick()
        onNodeWithText("Nothing").performClick()
        waitForIdle()
        assertEquals("nothing", settings.get(Prefs.designStyle))
        assertEquals(NothingStyle.Page, pageColor())
        assertNotEquals(NothingStyle.Page, before)
        onNodeWithText("Grands chiffres à points").performScrollTo().assertIsDisplayed()
        onNodeWithText("Material You").performScrollTo().performClick()
        waitForIdle()
        assertEquals(before, pageColor())
    }

    /** An app without Nothing: no choice in the settings, and a saved "nothing" is ignored. */
    @Test
    fun materialOnlyApp() = suiteTest(app = demoApp(setOf(DesignStyle.Material)), style = DesignStyle.Nothing, dark = true) {
        assertNotEquals(Color.Black, pageColor())
        onNodeWithContentDescription("Paramètres").performClick()
        onNodeWithText("Apparence").performClick()
        waitForIdle()
        onAllNodesWithText("Nothing").assertCountEquals(0)
    }

    @Test
    fun oneTabHasNoBar() = suiteTest(app = demoApp(tabs = 1)) {
        onAllNodesWithText("Un").assertCountEquals(1)
        shot("one-tab")
    }

    @Test
    fun wideWindowHasARail() {
        for (style in DesignStyle.entries) suiteTest(style = style, width = 1100, height = 760) {
            shot("wide-${style.key}")
            onNodeWithText("Trois").performClick()
            onNodeWithText("Vide").assertIsDisplayed()
            onNodeWithContentDescription("Paramètres").performClick()
            onNodeWithText("Interface").assertIsDisplayed()
            shot("wide-${style.key}-settings")
        }
    }

    @Test
    fun languageChangesEverywhere() = suiteTest {
        onNodeWithContentDescription("Paramètres").performClick()
        onNodeWithText("Langue").performClick()
        for (code in listOf("en", "ar", "ja", "fr")) {
            runOnIdle { LocaleManager.apply(code) }
            waitForIdle()
            shot("lang-$code")
        }
        onAllNodesWithText("Langue").onFirst().assertIsDisplayed()
    }
}
