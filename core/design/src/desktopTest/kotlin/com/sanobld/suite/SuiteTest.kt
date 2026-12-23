@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.theme.DesignStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/** A small app with three tabs, only for the tests. */
fun demoApp(styles: Set<DesignStyle> = DesignStyle.entries.toSet(), tabs: Int = 3) = SuiteApp(
    id = "demo",
    name = { "Démo" },
    version = "1.2.3",
    styles = styles,
    tabs = listOf(
        SuiteTab("one", Icons.Outlined.Alarm, Icons.Rounded.Alarm, { "Un" }) {
            TabPage("Un") { Text("12:30", style = MaterialTheme.typography.displayLarge) }
        },
        SuiteTab("two", Icons.Outlined.Timer, Icons.Rounded.Timer, { "Deux" }) {
            TabPage("Deux") { EmptyState(Icons.Rounded.Timer, "Rien ici", "Ajoutez un élément.") }
        },
        SuiteTab("three", Icons.Outlined.Place, Icons.Rounded.Place, { "Trois" }) {
            TabPage("Trois") { EmptyState(Icons.Rounded.Place, "Vide", "Ajoutez un lieu.") }
        },
    ).take(tabs),
)

/** Runs [test] on the whole app, at the size of a phone unless told otherwise, with fresh settings. */
fun suiteTest(
    app: SuiteApp = demoApp(),
    style: DesignStyle = DesignStyle.Material,
    dark: Boolean = false,
    width: Int = 411,
    height: Int = 891,
    before: (SettingsStore) -> Unit = {},
    test: DesktopComposeUiTest.(SettingsStore) -> Unit,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val dir = Files.createTempDirectory("suite").toFile()
    val settings = runBlocking {
        SettingsStore.create(PreferenceDataStoreFactory.createWithPath(scope = scope) { File(dir, "s.preferences_pb").toOkioPath() }, scope)
    }
    settings.put(Prefs.locale, "fr")
    settings.put(Prefs.accent, "blue")
    settings.put(Prefs.useDynamicColor, false)
    settings.put(Prefs.liteMode, "off")
    settings.put(Prefs.designStyle, style.key)
    settings.put(Prefs.theme, if (dark) "dark" else "light")
    before(settings)
    SuiteBootstrap.start(app, settings, scope)
    runDesktopComposeUiTest(width = width, height = height) {
        setContent { CompositionLocalProvider(LocalDensity provides Density(1f)) { SuiteRoot() } }
        waitForIdle()
        test(settings)
    }
}

/** The app window, without the tooltips, which are windows of their own. */
fun DesktopComposeUiTest.screen() = onAllNodes(isRoot())[0].captureToImage()

/** Saves what is on screen as [name].png when the build has -Pshots=<folder>. */
fun DesktopComposeUiTest.shot(name: String) {
    val folder = System.getProperty("suite.shots") ?: return
    val file = File(folder, "$name.png").apply { parentFile.mkdirs() }
    ImageIO.write(screen().toAwtImage(), "png", file)
}

/** Colour of the page near its top left corner. */
fun DesktopComposeUiTest.pageColor() = screen().toPixelMap()[3, 3]
