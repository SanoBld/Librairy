@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.calculator

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.SuiteRoot
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.ui.theme.DesignStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

fun newSettings(): SettingsStore {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val dir = Files.createTempDirectory("calculator").toFile()
    return runBlocking {
        SettingsStore.create(PreferenceDataStoreFactory.createWithPath(scope = scope) { File(dir, "s.preferences_pb").toOkioPath() }, scope)
    }
}

/** Runs [test] on the whole calculator, at the size of a phone unless told otherwise, with fresh settings. */
fun calculatorTest(
    style: DesignStyle = DesignStyle.Material,
    dark: Boolean = false,
    width: Int = 411,
    height: Int = 891,
    language: String = "fr",
    density: Float = 1f,
    before: (SettingsStore) -> Unit = {},
    test: DesktopComposeUiTest.(CalculatorState) -> Unit,
) {
    // The country of the device decides how numbers and dates are written
    val country = mapOf("fr" to "FR", "en" to "US", "es" to "ES", "de" to "DE", "it" to "IT", "pt" to "PT", "ru" to "RU", "ja" to "JP", "zh" to "CN", "ar" to "EG")
    java.util.Locale.setDefault(java.util.Locale.forLanguageTag("$language-${country.getValue(language)}"))
    val settings = newSettings()
    settings.put(Prefs.locale, language)
    settings.put(Prefs.accent, "purple")
    settings.put(Prefs.useDynamicColor, false)
    settings.put(Prefs.liteMode, "off")
    settings.put(Prefs.designStyle, style.key)
    settings.put(Prefs.theme, if (dark) "dark" else "light")
    before(settings)
    SuiteBootstrap.start(CalculatorApp, settings, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    runDesktopComposeUiTest(width = (width * density).toInt(), height = (height * density).toInt()) {
        setContent { CompositionLocalProvider(LocalDensity provides Density(density)) { SuiteRoot() } }
        waitForIdle()
        test(CalculatorState.of(settings))
    }
}

/** Presses keys by what a screen reader calls them. */
fun DesktopComposeUiTest.press(vararg names: String) = names.forEach { key(it).performClick() }

/** A button by its name, and not the display when it shows the same thing. */
fun DesktopComposeUiTest.key(name: String) = onNode(hasContentDescription(name) and hasClickAction())

fun DesktopComposeUiTest.screen() = onAllNodes(isRoot())[0].captureToImage()

/** Saves what is on screen as [name].png when the build has -Pshots=<folder>. */
fun DesktopComposeUiTest.shot(name: String) {
    val folder = System.getProperty("suite.shots") ?: return
    val file = File(folder, "calculator-$name.png").apply { parentFile.mkdirs() }
    ImageIO.write(screen().toAwtImage(), "png", file)
}
