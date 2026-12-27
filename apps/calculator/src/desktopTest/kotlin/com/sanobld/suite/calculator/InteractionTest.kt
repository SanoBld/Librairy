@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.calculator

import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.ui.theme.DesignStyle
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InteractionTest {
    private fun DesktopComposeUiTest.pixels() = screen().toPixelMap().buffer

    private fun DesktopComposeUiTest.keyboard(keys: List<Key>) = onAllNodes(isRoot())[0].performKeyInput { keys.forEach { pressKey(it) } }

    /** "=", clearing, an error and the scientific keys all move, in both designs, then everything is still. */
    @Test
    fun animationsMoveThenSettle() {
        for (style in DesignStyle.entries) calculatorTest(style, dark = true) { state ->
            press("1", "2", "3", "Plus", "4", "5", "6")
            waitForIdle()
            mainClock.autoAdvance = false
            fun moves(name: String, act: () -> Unit) {
                act()
                val frames = (0..11).map {
                    mainClock.advanceTimeBy(48)
                    shot("move-${style.key}-$name-${it.toString().padStart(2, '0')}")
                    pixels().contentHashCode()
                }
                assertTrue(frames.distinct().size >= 5, "${style.key} $name does not move")
                mainClock.advanceTimeBy(1500)
            }
            moves("equals") { press("Égal") }
            // The result has no cursor, so nothing at all may still change
            val end = pixels()
            mainClock.advanceTimeBy(700)
            assertContentEquals(end, pixels(), "${style.key}: still moving")
            moves("clear") { press("Tout effacer") }
            moves("error") {
                state.typeAll(listOf("1", "/", "0"))
                press("Égal")
            }
            moves("science") { press("Touches scientifiques") }
            moves("history") { press("Historique") }
        }
    }

    @Test
    fun noAnimationsMeansAtOnce() {
        for (style in DesignStyle.entries) calculatorTest(style, before = { it.put(Prefs.animLevel, 2) }) {
            press("8", "Multiplié par", "9")
            waitForIdle()
            // The display only: under the finger, the light of the key is the system's own
            fun display() = screen().toPixelMap(height = 320).buffer
            mainClock.autoAdvance = false
            press("Égal")
            mainClock.advanceTimeBy(100)
            val first = display()
            mainClock.advanceTimeBy(1000)
            assertContentEquals(first, display(), style.key)
        }
    }

    @Test
    fun physicalKeyboard() = calculatorTest(width = 1080, height = 720) { state ->
        keyboard(listOf(Key.One, Key.Two, Key.NumPadAdd, Key.Three))
        // On a computer a click on a key must not catch the next Enter
        press("0")
        keyboard(listOf(Key.Enter))
        waitForIdle()
        assertEquals("42/1", state.result.toString())
        keyboard(listOf(Key.Escape))
        assertTrue(state.tokens.isEmpty())
        keyboard(listOf(Key.Seven, Key.Eight, Key.DirectionLeft, Key.Backspace))
        assertEquals(listOf("8"), state.tokens.map { it.id })
        // Coming back from the settings, the keyboard works at once
        press("Paramètres")
        waitForIdle()
        keyboard(listOf(Key.Five))
        assertEquals(1, state.tokens.size)
        press("Retour")
        waitForIdle()
        keyboard(listOf(Key.Five))
        assertEquals(2, state.tokens.size)
    }

    @Test
    fun deleteRepeatsWhileHeld() = calculatorTest { state ->
        repeat(12) { press("7") }
        key("Supprimer").performTouchInput { longClick(durationMillis = 900) }
        waitForIdle()
        assertTrue(state.tokens.size in 1..9, "${state.tokens.size} left")
    }

    @Test
    fun historyFollowsTheFinger() {
        for (style in DesignStyle.entries) calculatorTest(style) { state ->
            press("6", "Multiplié par", "7", "Égal")
            onNodeWithContentDescription("6×7").performTouchInput { swipeDown(startY = 0f, endY = 500f, durationMillis = 200) }
            waitForIdle()
            onNodeWithText("Aujourd'hui").assertIsDisplayed()
            onNodeWithContentDescription("Fermer l'historique").performTouchInput { swipeUp(startY = 20f, endY = -500f, durationMillis = 200) }
            waitForIdle()
            onAllNodesWithText("Aujourd'hui").assertCountEquals(0)
            press("Historique")
            waitForIdle()
            onNode(hasText("6×7") and hasClickAction()).performClick()
            waitForIdle()
            assertEquals(3, state.tokens.size)
            onAllNodesWithText("Aujourd'hui").assertCountEquals(0)
        }
    }

    @Test
    fun aHistoryLineIsSwipedAwayAndComesBack() = calculatorTest { state ->
        press("6", "Multiplié par", "7", "Égal")
        press("Historique")
        waitForIdle()
        // The display shows 42 too: the history line is the last one
        onAllNodes(hasText("42") and hasClickAction()).onLast().performTouchInput { swipeLeft(startX = centerX, endX = centerX - 300f) }
        waitForIdle()
        assertTrue(state.history.isEmpty())
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Annuler")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Annuler").performClick()
        waitForIdle()
        assertEquals(1, state.history.size)
    }

    /** Changing the design in the settings keeps the calculation. */
    @Test
    fun designChangesOnTheFly() = calculatorTest(dark = true) { state ->
        press("4", "Plus", "4")
        press("Paramètres")
        onNodeWithText("Apparence").performClick()
        onNodeWithText("Nothing").performClick()
        press("Retour")
        waitForIdle()
        press("Retour")
        waitForIdle()
        press("Égal")
        assertEquals("8/1", state.result.toString())
        shot("switched-to-nothing")
    }

    /** Numbers and keys keep their place in Arabic, and every language fits on a small phone. */
    @Test
    fun languages() = calculatorTest(DesignStyle.Nothing, width = 360, height = 720) { state ->
        state.typeAll(listOf("1", "2", "3", "4", ".", "5", "+", "2"))
        for (code in listOf("en", "ar", "de", "ja", "fr")) {
            runOnIdle { LocaleManager.apply(code) }
            waitForIdle()
            shot("lang-$code")
        }
        val seven = onNodeWithContentDescription("7").fetchSemanticsNode().boundsInRoot
        val nine = onNodeWithContentDescription("9").fetchSemanticsNode().boundsInRoot
        assertTrue(seven.left < nine.left)
    }
}
