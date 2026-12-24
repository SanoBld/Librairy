@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.clock

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.SuiteRoot
import com.sanobld.suite.clock.model.ClockData
import com.sanobld.suite.clock.model.Ringing
import com.sanobld.suite.clock.sound.SoundChoice
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.ui.theme.DesignStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/** A system that only takes notes. */
class FakePlatform(override val waitsItself: Boolean = false) : ClockPlatform {
    val notes = mutableListOf<String>()
    var planned = ClockData()
    var vibrating = false
    override val needsRunningApp = false
    override fun plan(data: ClockData) { planned = data }
    override fun ringing(list: List<Ringing>) {}
    override fun vibrate(on: Boolean) { vibrating = on }
    override fun notify(id: String, title: String, text: String): Boolean { notes += "$id: $title · $text"; return true }
    override fun sleeping(on: Boolean) {}
    override fun systemSounds(): List<SoundChoice> = emptyList()
    override fun uses24Hours() = true
    override fun firstDayOfWeek() = 1
}

/** Wednesday 23 December 2026, 10:08 in Paris. */
const val START = "2026-12-23T10:08:00"

/** The time of the tests: it only moves when they say so. */
var testNow = at(START)

/** Starts the app on empty settings, in French, with a silent system, and runs [test]. */
fun clockTest(
    platform: FakePlatform = FakePlatform(),
    before: (SettingsStore) -> Unit = {},
    test: (FakePlatform, SettingsStore) -> Unit,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val dir = Files.createTempDirectory("clock").toFile()
    val settings = runBlocking {
        SettingsStore.create(PreferenceDataStoreFactory.createWithPath(scope = scope) { File(dir, "s.preferences_pb").toOkioPath() }, scope)
    }
    testNow = at(START)
    ClockTime.source = { testNow }
    ClockTime.zoneSource = { TimeZone.of("Europe/Paris") }
    settings.put(Prefs.locale, "fr")
    settings.put(Prefs.accent, "blue")
    settings.put(Prefs.useDynamicColor, false)
    settings.put(Prefs.liteMode, "off")
    before(settings)
    SuiteBootstrap.start(ClockApp, settings, scope)
    ClockEngine.start(SuiteContainer.instance, platform)
    try {
        test(platform, settings)
    } finally {
        ClockEngine.stopAll()
        // Waits: a job of this test still running would leave its messages in the next one
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
    }
}

/** The whole app on screen, at the size of a phone unless told otherwise. */
fun clockUi(
    style: DesignStyle = DesignStyle.Material,
    dark: Boolean = false,
    width: Int = 411,
    height: Int = 891,
    fontScale: Float = 1f,
    before: (SettingsStore) -> Unit = {},
    test: DesktopComposeUiTest.(FakePlatform) -> Unit,
) = clockTest(before = {
    it.put(Prefs.designStyle, style.key)
    it.put(Prefs.theme, if (dark) "dark" else "light")
    before(it)
}) { platform, _ ->
    runDesktopComposeUiTest(width = width, height = height) {
        setContent { CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) { SuiteRoot() } }
        waitForIdle()
        test(platform)
    }
}

fun DesktopComposeUiTest.screen() = onAllNodes(isRoot())[0].captureToImage()

/** Saves what is on screen as [name].png when the build has -Pshots=<folder>. */
fun DesktopComposeUiTest.shot(name: String) {
    val folder = System.getProperty("suite.shots") ?: return
    if (mainClock.autoAdvance) waitForIdle()
    val file = File(folder, "$name.png").apply { parentFile.mkdirs() }
    ImageIO.write(screen().toAwtImage(), "png", file)
}
