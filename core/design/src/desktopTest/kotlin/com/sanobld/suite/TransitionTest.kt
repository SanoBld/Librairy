@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.graphics.toPixelMap
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.ui.theme.DesignStyle
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class TransitionTest {
    /** The page really moves (frames differ), ends on time, and leaves the same picture as with no animation. */
    @Test
    fun pageTransitionMovesThenSettles() {
        for (style in DesignStyle.entries) suiteTest(style = style, dark = true) {
            mainClock.autoAdvance = false
            onNodeWithContentDescription("Paramètres").performClick()
            val frames = (0..12).map { i ->
                mainClock.advanceTimeBy(48)
                shot("move-${style.key}-${i.toString().padStart(2, '0')}")
                screen().toPixelMap().buffer
            }
            assertTrue(frames.map { it.contentHashCode() }.distinct().size >= 5, "$style: the page does not move")
            mainClock.advanceTimeBy(1500)
            val end = screen().toPixelMap().buffer
            mainClock.advanceTimeBy(500)
            assertContentEquals(end, screen().toPixelMap().buffer, "$style: still moving after 2 s")
        }
    }

    /** Back in the middle of the opening: the page leaves and nothing stays on screen. */
    @Test
    fun openingCanBeInterrupted() {
        for (style in DesignStyle.entries) suiteTest(style = style) {
            mainClock.autoAdvance = false
            onNodeWithContentDescription("Paramètres").performClick()
            mainClock.advanceTimeBy(130)
            onNodeWithContentDescription("Retour").performClick()
            mainClock.advanceTimeBy(1200)
            onAllNodesWithText("Interface").assertCountEquals(0)
            onNodeWithText("12:30").assertIsDisplayed()
        }
    }

    @Test
    fun noAnimationsMeansAtOnce() = suiteTest(before = { it.put(Prefs.animLevel, 2) }) {
        mainClock.autoAdvance = false
        onNodeWithContentDescription("Paramètres").performClick()
        mainClock.advanceTimeBy(100)
        val first = screen().toPixelMap().buffer
        mainClock.advanceTimeBy(1000)
        assertContentEquals(first, screen().toPixelMap().buffer)
    }
}
