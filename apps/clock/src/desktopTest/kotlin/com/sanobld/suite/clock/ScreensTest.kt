@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.clock

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.performTouchInput
import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.Bedtime
import com.sanobld.suite.clock.model.SavedCity
import com.sanobld.suite.clock.model.WAKE_ALARM_ID
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.ui.theme.DesignStyle
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val TOKYO = "1850147"
private const val NEW_YORK = "5128581"
private const val DELHI = "1273294"

/** A clock somebody uses. */
fun fill() {
    ClockEngine.saveAlarm(Alarm("a", 7, 0, "Travail", days = 0b0011111))
    ClockEngine.saveAlarm(Alarm("b", 9, 30, days = 0b1100000, enabled = false))
    ClockEngine.saveAlarm(Alarm("c", 18, 45, "Judo"))
    for ((id, zone) in listOf(TOKYO to "Asia/Tokyo", NEW_YORK to "America/New_York", DELHI to "Asia/Kolkata")) ClockEngine.addCity(SavedCity(id, zone))
    ClockEngine.saveBedtime(Bedtime(true, 23, 0, 15), Alarm(WAKE_ALARM_ID, 7, 0, days = 0b0011111))
    ClockEngine.toggleStopwatch()
    for (s in listOf(21_430, 19_870, 23_110)) { testNow += s; ClockEngine.lap() }
    testNow += 8_250
    ClockEngine.addTimer(10 * 60_000)
    ClockEngine.addTimer(90_000, "Œufs")
    testNow += 34_000
}

class ScreensTest {
    private fun DesktopComposeUiTest.open(tab: String) {
        onAllNodes((hasText(tab) or hasContentDescription(tab)) and hasClickAction()).onFirst().performClick()
        waitForIdle()
    }

    /** The ring screen keeps moving, so the test clock is turned by hand while it shows. */
    private fun DesktopComposeUiTest.ring() {
        mainClock.autoAdvance = false
        ClockEngine.check()
        mainClock.advanceTimeBy(1_500)
    }

    private fun DesktopComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_500)
        mainClock.autoAdvance = true
        waitForIdle()
    }

    private val looks = listOf(DesignStyle.Material to false, DesignStyle.Material to true, DesignStyle.Nothing to true, DesignStyle.Nothing to false)

    @Test
    fun everyTab() {
        for ((style, dark) in looks) clockUi(style, dark) {
            fill()
            tour("${style.key}-${if (dark) "dark" else "light"}")
        }
    }

    private fun DesktopComposeUiTest.tour(name: String) {
        waitForIdle()
        shot("$name-1-alarms")
        onAllNodesWithText("Travail").onFirst().assertIsDisplayed()
        open("Horloge")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Tokyo", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        shot("$name-2-world")
        open("Minuteur")
        shot("$name-3-timers")
        open("Chrono")
        shot("$name-4-stopwatch")
        open("Coucher")
        shot("$name-5-bedtime")
    }

    @Test
    fun emptyTabs() {
        for (style in DesignStyle.entries) clockUi(style) {
            shot("empty-${style.key}-1")
            onNodeWithText("Aucune alarme").assertIsDisplayed()
            open("Horloge"); shot("empty-${style.key}-2")
            open("Minuteur"); shot("empty-${style.key}-3")
            open("Chrono"); shot("empty-${style.key}-4")
            open("Coucher"); shot("empty-${style.key}-5")
        }
    }

    @Test
    fun computers() {
        for (style in DesignStyle.entries) clockUi(style, dark = style == DesignStyle.Nothing, width = 1100, height = 720) { fill(); tour("wide-${style.key}") }
        clockUi(width = 1100, height = 720) { open("Minuteur"); shot("wide-setup") }
        clockUi(width = 891, height = 411) { fill(); tour("landscape") }
        clockUi(width = 360, height = 520) { fill(); tour("small") }
    }

    @Test
    fun largeTextAndArabic() {
        clockUi(width = 360, height = 740, fontScale = 1.8f) { fill(); tour("large") }
        clockUi(before = { it.put(Prefs.locale, "ar") }) {
            fill()
            waitForIdle(); shot("arabic-1")
            for ((i, t) in listOf("الساعة", "مؤقت", "ساعة الإيقاف", "النوم").withIndex()) { open(t); shot("arabic-${i + 2}") }
        }
        clockUi(before = { it.put(Prefs.hourFormat, "12"); it.put(ClockPrefs.face, "analog"); it.put(ClockPrefs.seconds, true) }) { fill(); tour("analog-material") }
        clockUi(DesignStyle.Nothing, true, before = { it.put(Prefs.hourFormat, "12"); it.put(ClockPrefs.face, "analog"); it.put(ClockPrefs.seconds, true) }) { fill(); tour("analog-nothing") }
        clockUi(DesignStyle.Nothing, true, before = { it.put(Prefs.hourFormat, "12"); it.put(ClockPrefs.seconds, true) }) { open("Horloge"); shot("seconds-nothing") }
    }

    @Test
    fun addAnAlarmAndChangeIt() {
        for (style in DesignStyle.entries) clockUi(style) {
            onNodeWithContentDescription("Ajouter une alarme").performClick()
            waitForIdle(); shot("dialog-${style.key}-time")
            onNodeWithText("Enregistrer").performClick()
            waitForIdle()
            val a = ClockEngine.data.value.alarms.single()
            assertEquals(11 to 0, a.hour to a.minute)
            onNodeWithText("Sonnera dans 52 min").assertIsDisplayed()
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            shot("card-${style.key}-open")
            onNodeWithText("Plus d'options").performClick()
            waitForIdle()
            onNodeWithContentDescription("lundi").performClick()
            waitForIdle()
            assertEquals(1, ClockEngine.data.value.alarms.single().days)
            shot("page-${style.key}-alarm")
            onNodeWithText("Sauter la prochaine").performClick()
            waitForIdle()
            assertEquals(at("2027-01-04T11:00"), ClockEngine.data.value.alarms.single().nextAt)
            onNodeWithText("Pause sur des dates").performClick()
            waitForIdle(); shot("dialog-${style.key}-pause")
            onNodeWithText("Annuler").performClick()
            onAllNodesWithText("Son").onFirst().performClick()
            waitForIdle(); shot("page-${style.key}-sound")
            onNodeWithText("Cristal").performClick()
            waitForIdle()
            assertEquals("tone:crystal", ClockEngine.data.value.alarms.single().sound)
            onAllNodesWithContentDescription("Retour").onLast().performClick()
            waitForIdle()
            onNodeWithContentDescription("Supprimer").performClick()
            waitForIdle()
            assertTrue(ClockEngine.data.value.alarms.isEmpty())
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Annuler")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Annuler").performClick()
            waitForIdle()
            assertEquals("tone:crystal", ClockEngine.data.value.alarms.single().sound, "undo brings it back")
        }
    }

    @Test
    fun alarmCardOpensInPlace() {
        for (style in DesignStyle.entries) clockUi(style, style == DesignStyle.Nothing) {
            fill()
            waitForIdle()
            onNodeWithText("Judo").performClick()
            waitForIdle()
            onNodeWithContentDescription("lundi").performClick()
            waitForIdle()
            assertEquals(1, ClockEngine.data.value.alarms.first { it.id == "c" }.days)
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            shot("card-${style.key}-expanded")
            onNodeWithText("Supprimer").performClick()
            waitForIdle()
            assertTrue(ClockEngine.data.value.alarms.none { it.id == "c" })
        }
    }

    /** A real finger: slow drag or short flick, both ways. Undo must bring the card back where it can be seen. */
    @Test
    fun swipeDeletesAndUndoBringsBack() {
        for (style in DesignStyle.entries) clockUi(style) {
            fill()
            waitForIdle()
            onNodeWithText("Judo").performTouchInput { swipeLeft() }
            waitForIdle()
            assertTrue(ClockEngine.data.value.alarms.none { it.id == "c" }, "slow swipe")
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Annuler")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Annuler").performClick()
            waitForIdle()
            onNodeWithText("Judo").assertIsDisplayed()
            onNodeWithText("Judo").performTouchInput { swipeRight(startX = centerX, endX = centerX + 90f, durationMillis = 40) }
            waitForIdle()
            assertTrue(ClockEngine.data.value.alarms.none { it.id == "c" }, "quick flick")
            open("Horloge")
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Tokyo", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            // A short slow move, as when a finger wanders while scrolling, deletes nothing
            onNodeWithText("Tokyo").performTouchInput { swipeLeft(startX = right, endX = right - 70f, durationMillis = 600) }
            waitForIdle()
            assertTrue(ClockEngine.data.value.cities.any { it.id == TOKYO }, "short move")
            onNodeWithText("Tokyo").performTouchInput { swipeLeft(startX = right, endX = right - 260f) }
            waitForIdle()
            assertTrue(ClockEngine.data.value.cities.none { it.id == TOKYO }, "city")
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Annuler")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Annuler").performClick()
            waitForIdle()
            onNodeWithText("Tokyo").assertIsDisplayed()
        }
    }

    @Test
    fun stopwatchOnTheKeyboard() = clockUi {
        open("Chrono")
        onAllNodes(androidx.compose.ui.test.isFocused()).onFirst().performKeyInput { pressKey(Key.Spacebar) }
        testNow += 2_000
        onAllNodes(androidx.compose.ui.test.isFocused()).onFirst().performKeyInput { pressKey(Key.L); pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(listOf(2_000L), ClockEngine.data.value.stopwatch.laps)
        assertFalse(ClockEngine.data.value.stopwatch.running)
    }

    @Test
    fun addACity() = clockUi {
        open("Horloge")
        onNodeWithContentDescription("Ajouter une ville").performClick()
        waitForIdle()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Shanghai", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        shot("page-cities")
        onNode(hasSetTextAction()).performTextInput("tokyo")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Shanghai", substring = true)).fetchSemanticsNodes().isEmpty() }
        shot("page-cities-search")
        onAllNodes(hasText("Tokyo", substring = true) and hasClickAction() and !hasSetTextAction()).onFirst().performClick()
        waitForIdle()
        assertEquals(TOKYO, ClockEngine.data.value.cities.single().id)
        onAllNodes(hasText("Demain", substring = true)).assertCountEquals(0)
        onNode(hasText("+8 h", substring = true)).assertIsDisplayed()
    }

    @Test
    fun timerOnTheKeyboard() = clockUi {
        open("Minuteur")
        onAllNodes(androidx.compose.ui.test.isFocused()).onFirst().performKeyInput {
            pressKey(Key.One); pressKey(Key.NumPad3); pressKey(Key.Zero); pressKey(Key.Zero); pressKey(Key.Backspace)
        }
        waitForIdle(); shot("setup-typed")
        onNodeWithContentDescription("Démarrer").performClick()
        waitForIdle()
        assertEquals(90_000, ClockEngine.data.value.timers.single().total)
        onNodeWithContentDescription("Pause").performClick()
        waitForIdle()
        assertFalse(ClockEngine.data.value.timers.single().running)
        onNodeWithContentDescription("Supprimer").performClick()
        waitForIdle()
        assertTrue(ClockEngine.data.value.timers.isEmpty())
    }

    @Test
    fun stopwatchButtons() = clockUi(DesignStyle.Nothing) {
        open("Chrono")
        onNodeWithContentDescription("Démarrer").performClick()
        testNow += 12_340
        onNodeWithContentDescription("Tour").performClick()
        onNodeWithContentDescription("Pause").performClick()
        waitForIdle()
        assertEquals(listOf(12_340L), ClockEngine.data.value.stopwatch.laps)
        onAllNodesWithText("00:12,34").onFirst().assertIsDisplayed()
        onNodeWithContentDescription("Réinitialiser").performClick()
        waitForIdle()
        assertEquals(0, ClockEngine.data.value.stopwatch.elapsed(testNow))
    }

    /** Whatever is open, what rings comes above, hides the rest from readers, and gives the page back. */
    @Test
    fun ringing() {
        for ((style, dark) in looks) clockUi(style, dark) {
            ClockEngine.saveAlarm(Alarm("a", 10, 9, "Partir à la gare"))
            onNodeWithContentDescription("Paramètres").performClick()
            waitForIdle()
            testNow = at("2026-12-23T10:09")
            ring()
            onNodeWithText("Partir à la gare").assertIsDisplayed()
            shot("ring-${style.key}-${if (dark) "dark" else "light"}")
            onAllNodesWithText("Interface").assertCountEquals(0)
            onNodeWithText("Répéter dans 10 min").performClick()
            settle()
            onAllNodesWithText("Partir à la gare").assertCountEquals(0)
            onNodeWithText("Interface").assertIsDisplayed()
            assertEquals(testNow + 600_000, ClockEngine.data.value.alarms.single().snoozedUntil)
        }
    }

    @Test
    fun ringingTimerWithTheKeyboard() = clockUi(width = 800, height = 420) {
        ClockEngine.addTimer(1_000)
        testNow += 4_000
        ring()
        shot("ring-timer-wide")
        onAllNodes(androidx.compose.ui.test.isFocused()).onFirst().performKeyInput { pressKey(Key.Escape) }
        settle()
        assertTrue(ClockEngine.ringing.value.isEmpty())
    }

    @Test
    fun settingsAndNightClock() {
        for (style in DesignStyle.entries) clockUi(style, dark = style == DesignStyle.Nothing) {
            onNodeWithContentDescription("Paramètres").performClick()
            waitForIdle(); shot("settings-${style.key}-0")
            onNodeWithText("Alarmes et minuteurs").performClick()
            waitForIdle(); shot("settings-${style.key}-ring")
            onAllNodesWithContentDescription("Retour").onLast().performClick()
            waitForIdle()
            onNodeWithText("Affichage de l'heure").performClick()
            waitForIdle(); shot("settings-${style.key}-clock")
            onAllNodesWithContentDescription("Retour").onLast().performClick()
            waitForIdle()
            onAllNodesWithContentDescription("Retour").onLast().performClick()
            waitForIdle()
            open("Horloge")
            onNodeWithContentDescription("Horloge de nuit").performClick()
            waitForIdle(); shot("night-${style.key}")
        }
    }

    /** The ring screen moves in, then rests: a picture taken later is the same. */
    @Test
    fun ringTransition() {
        for (style in DesignStyle.entries) clockUi(style) {
            ClockEngine.newAlarm(10, 9)
            mainClock.autoAdvance = false
            testNow = at("2026-12-23T10:09")
            ClockEngine.check()
            val frames = (0..11).map { mainClock.advanceTimeBy(32); screen().toPixelMap().buffer.contentHashCode() }
            assertTrue(frames.distinct().size >= 4, "$style: it does not move (${frames.distinct().size})")
            ClockEngine.stopAll()
            mainClock.advanceTimeBy(1_500)
            val end = screen().toPixelMap().buffer
            mainClock.advanceTimeBy(500)
            assertContentEquals(end, screen().toPixelMap().buffer, "$style: still moving")
        }
    }

    @Test
    fun noAnimations() = clockUi(before = { it.put(Prefs.animLevel, 2) }) {
        ClockEngine.newAlarm(10, 9)
        testNow = at("2026-12-23T10:09")
        ring()
        val first = screen().toPixelMap().buffer
        mainClock.advanceTimeBy(700)
        assertContentEquals(first, screen().toPixelMap().buffer)
    }
}
