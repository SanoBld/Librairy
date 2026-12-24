@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.recorder

import androidx.compose.ui.geometry.Offset
import com.sanobld.suite.SuiteContainer
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.longClick
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.SuiteRoot
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.recorder.audio.RecStatus
import com.sanobld.suite.recorder.audio.WavWriter
import com.sanobld.suite.recorder.data.Recording
import com.sanobld.suite.recorder.data.Segment
import com.sanobld.suite.recorder.data.Transcript
import com.sanobld.suite.ui.theme.DesignStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals

private fun RecorderServices.sample(title: String, seconds: Int, favorite: Boolean, age: Int, markers: List<Long> = emptyList(), transcript: Transcript? = null) {
    val id = library.newId()
    val format = Quality.Voice.format
    val w = WavWriter(FileSystem.SYSTEM, library.wav(id), format)
    repeat(seconds * 10) { i ->
        val loud = (sin(i * 0.37) * sin(i * 0.071)).let { it * it } * 0.8
        w.write(tone(format.sampleRate / 10, format.sampleRate, loud = if (i % 90 > 75) 0.0 else loud + 0.02))
    }
    w.close()
    library.add(
        Recording(id, title, System.currentTimeMillis() - age * 86_400_000L, seconds * 1000L, favorite, markers, transcript = transcript),
        library.levels(id),
    )
}

private fun recorderTest(
    style: DesignStyle,
    dark: Boolean,
    width: Int = 411,
    height: Int = 891,
    language: String = "fr",
    empty: Boolean = false,
    test: DesktopComposeUiTest.(RecorderServices) -> Unit,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val dir = tempDir()
    val settings = runBlocking { SettingsStore.create(PreferenceDataStoreFactory.createWithPath(scope = scope) { dir / "s.preferences_pb" }, scope) }
    settings.put(Prefs.locale, language)
    settings.put(Prefs.accent, "red")
    settings.put(Prefs.useDynamicColor, false)
    settings.put(Prefs.liteMode, "off")
    settings.put(Prefs.designStyle, style.key)
    settings.put(Prefs.theme, if (dark) "dark" else "light")
    SuiteBootstrap.start(RecorderApp, settings, scope)
    val services = RecorderServices(scope, dir, { FakeInput() }, { FakeOutput(1) }, { FakeSpeech(needsModel = true) })
    RecorderServices.use(services)
    Thread.sleep(300)
    if (!empty) {
        services.sample("Réunion d'équipe", 95, true, 0, listOf(12_000, 61_000), Transcript("fr", listOf(
            Segment(0, 6000, "Bonjour à tous, on commence par le budget de l'été."),
            Segment(7000, 15_000, "Il nous reste deux semaines pour tout préparer."),
            Segment(16_000, 22_000, "Qui peut appeler la salle demain matin ?"),
        )))
        services.sample("Idée de chanson", 34, false, 1)
        services.sample("Enregistrement 1", 248, false, 9)
    }
    try {
        runDesktopComposeUiTest(width = width, height = height) {
            // Some things move for as long as they are shown, so the screen is never idle: the clock is driven by hand
            mainClock.autoAdvance = false
            setContent { CompositionLocalProvider(LocalDensity provides Density(1f)) { SuiteRoot() } }
            settle()
            test(services)
        }
    } finally {
        runBlocking { services.engine.discard(); services.player.release() }
        RecorderServices.use(null)
        scope.cancel()
    }
}

private fun DesktopComposeUiTest.shot(name: String) {
    val folder = System.getProperty("suite.shots") ?: return
    val file = File(folder, "$name.png").apply { parentFile.mkdirs() }
    ImageIO.write(onAllNodes(isRoot())[0].captureToImage().toAwtImage(), "png", file)
}

/** Lets the animations and the work in the background go on for a while. */
private fun DesktopComposeUiTest.settle(ms: Int = 1500) {
    repeat(ms / 50) {
        mainClock.advanceTimeBy(50)
        Thread.sleep(10)
    }
}

private fun DesktopComposeUiTest.await(what: () -> Boolean) {
    val end = System.currentTimeMillis() + 10_000
    while (!what()) {
        check(System.currentTimeMillis() < end) { "Still waiting" }
        settle(100)
    }
}

/** Every screen, by hand and with the words of the screen, in both designs. */
class UiTest {
    @Test
    fun everyScreen() {
        for (style in DesignStyle.entries) for (dark in listOf(false, true)) {
            val n = "${style.key}-${if (dark) "dark" else "light"}"
            recorderTest(style, dark) { services ->
                settle()
                shot("$n-1-ready")
                onNodeWithContentDescription("Commencer l'enregistrement").performClick()
                await { services.engine.elapsedMs.value > 2500 }
                settle(600)
                shot("$n-2-recording")
                onNodeWithContentDescription("Ajouter un repère").performClick()
                onNodeWithContentDescription("Pause").performClick()
                await { services.engine.status.value == RecStatus.Paused }
                settle(600)
                shot("$n-3-paused")
                onNodeWithContentDescription("Arrêter").performClick()
                await { services.library.all.value.size == 4 }
                settle()
                shot("$n-4-list")
                assertEquals(1, services.library.all.value.first { it.title == "Enregistrement 2" }.markers.size)
                onNodeWithText("Réunion d'équipe").performClick()
                settle()
                shot("$n-5-player")
                onNodeWithContentDescription("Lire").performClick()
                await { services.player.positionMs.value > 800 }
                settle(400)
                shot("$n-6-playing")
                onNodeWithContentDescription("Pause").performClick()
                onNodeWithContentDescription("Plus").performClick()
                settle()
                onNodeWithText("Couper").performClick()
                settle()
                shot("$n-7-cut")
                onNodeWithText("Retirer ce passage").performClick()
                settle()
                shot("$n-8-cut-remove")
                onNodeWithText("Créer une copie").performClick()
                await { services.library.all.value.any { it.title == "Réunion d'équipe (copie)" } }
                settle()
                onNodeWithContentDescription("Retour").performClick()
                settle()
                onNodeWithContentDescription("Paramètres").performClick()
                settle()
                onAllNodesWithText("Qualité et transcription")[0].performClick()
                settle()
                shot("$n-9-settings")
            }
        }
    }

    @Test
    fun swipePickSortAndCountdown() {
        for (style in DesignStyle.entries) {
            val n = style.key
            recorderTest(style, dark = false) { services ->
                fun kept() = services.library.all.value.filter { it.deletedAt == null }.size
                settle()
                tab("Enregistrements")
                settle()
                // A short drag changes nothing
                onNodeWithText("Idée de chanson").performTouchInput { down(center); repeat(5) { moveBy(Offset(-12f, 0f), 100) }; up() }
                settle()
                assertEquals(3, kept())
                onNodeWithText("Idée de chanson").performTouchInput { swipeLeft() }
                settle(300)
                shot("$n-x0-closing")
                await { kept() == 2 }
                settle()
                shot("$n-x1-deleted")
                onNodeWithText("Annuler").performClick()
                await { kept() == 3 }
                settle()
                val before = services.library.all.value.first { it.title == "Idée de chanson" }.favorite
                onNodeWithText("Idée de chanson").performTouchInput { swipeRight() }
                await { services.library.all.value.first { it.title == "Idée de chanson" }.favorite != before }
                settle()
                onNodeWithContentDescription("Trier").performClick()
                settle()
                shot("$n-x2-sort")
                onNodeWithText("Nom").performClick()
                settle()
                onNodeWithText("Idée de chanson").performTouchInput { longClick() }
                settle()
                onNodeWithText("Réunion d'équipe").performClick()
                settle()
                shot("$n-x3-picked")
                onNodeWithContentDescription("Supprimer").performClick()
                await { kept() == 1 }
            }
            recorderTest(style, dark = true) { services ->
                SuiteContainer.instance.settings.put(RecorderPrefs.countdown, "3")
                settle()
                onNodeWithContentDescription("Commencer l'enregistrement").performClick()
                settle(1200)
                shot("$n-x4-countdown")
                assertEquals(RecStatus.Idle, services.engine.status.value)
                await { services.engine.status.value == RecStatus.Recording }
                settle(150)
                shot("$n-x5-start")
                settle(800)
                onNodeWithContentDescription("Pause").performClick()
                settle(120)
                shot("$n-x6-pausing")
                settle(600)
                shot("$n-x7-paused")
                SuiteContainer.instance.settings.put(RecorderPrefs.countdown, "0")
            }
        }
    }

    @Test
    fun wideWindowArabicAndEmpty() {
        for (style in DesignStyle.entries) {
            recorderTest(style, dark = true, width = 1080, height = 760) {
                settle()
                shot("${style.key}-wide-1-record")
                tab("Enregistrements")
                settle()
                onNodeWithText("Réunion d'équipe").performClick()
                settle()
                shot("${style.key}-wide-2-list")
            }
            recorderTest(style, dark = false, width = 891, height = 411) {
                settle()
                shot("${style.key}-landscape")
            }
            recorderTest(style, dark = false, language = "ar") {
                settle()
                shot("${style.key}-arabic-record")
                tab("التسجيلات")
                settle()
                shot("${style.key}-arabic-list")
                assertEquals(0, onAllNodesWithContentDescription("Lire").fetchSemanticsNodes().size)
            }
            recorderTest(style, dark = false, empty = true) {
                tab("Enregistrements")
                settle()
                shot("${style.key}-empty")
                onNodeWithText("Aucun enregistrement").assertExists()
            }
        }
    }
}

/** A tab of the bar. In the Nothing style only the chosen one shows its name. */
private fun DesktopComposeUiTest.tab(name: String) {
    if (onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty()) onAllNodesWithText(name)[0].performClick()
    else onNodeWithContentDescription(name).performClick()
}
