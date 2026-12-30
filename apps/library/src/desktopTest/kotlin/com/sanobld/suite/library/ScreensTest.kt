@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.SuiteRoot
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.update.Release
import com.sanobld.suite.update.ReleaseAsset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

class ScreensTest {
    @Test
    fun showsWhatToInstallAndWhatToUpdate() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dir = Files.createTempDirectory("library").toFile()
        val settings = runBlocking {
            SettingsStore.create(PreferenceDataStoreFactory.createWithPath(scope = scope) { File(dir, "s.preferences_pb").toOkioPath() }, scope)
        }
        settings.put(Prefs.locale, "fr")
        settings.put(Prefs.theme, "light")
        settings.put(Prefs.liteMode, "off")
        val library = Library(
            releases = { source ->
                // One file of each system, so the list of versions is filled wherever the test runs
                val files = listOf("-android.apk", "-Setup.exe", "-linux.deb", "-linux.rpm", "-macos-arm64.dmg", "-macos-x64.dmg")
                    .map { ReleaseAsset("Horloge$it", "https://x", 1, null) }
                if (source.kind != SourceKind.Suite) emptyList()
                else listOf("1.2.0", "1.1.0", "1.0.0").map { Release(it, "https://x", "", false, files, "2026-12-24") }
            },
            versionOf = { mapOf("calculator" to "1.2.0", "clock" to "1.1.0")[it.id] },
            web = { """{"items":[{"full_name":"demo/notes","name":"notes","description":"A small notes app","stargazers_count":42}]}""" },
        )
        // The real app, its page fed with a made up release and device
        val app = SuiteApp(
            id = "library", name = { "Librairy" }, version = "1.2.0", strings = LibraryApp.strings,
            tabs = listOf(
                SuiteTab("apps", Icons.Outlined.Apps, Icons.Rounded.Apps, { "Apps" }) { LibraryPage(library) },
                SuiteTab("discover", Icons.Outlined.Apps, Icons.Rounded.Apps, { "Chercher" }) { DiscoverPage(library) },
                SuiteTab("storage", Icons.Outlined.Apps, Icons.Rounded.Apps, { "Place" }) { StoragePage(library) },
            ),
        )
        SuiteBootstrap.start(app, settings, scope)
        runDesktopComposeUiTest(width = 411, height = 891) {
            setContent { CompositionLocalProvider(LocalDensity provides Density(1f)) { SuiteRoot() } }
            waitUntil(timeoutMillis = 10_000) { library.data.value.answered && library.data.value.installed.size == 2 }
            waitForIdle()
            assertEquals(1, onAllNodesWithText("Mettre à jour").fetchSemanticsNodes().size)
            shot("library", this)
            runBlocking { library.search("notes", listOf(SourceKind.GitHub)) }
            onNodeWithText("Chercher").performClick()
            waitForIdle()
            shot("discover", this)
            onNodeWithText("Place").performClick()
            waitForIdle()
            shot("storage", this)
            onNodeWithText("Apps").performClick()
            waitForIdle()
            onNodeWithText("Horloge").performClick()
            waitForIdle()
            shot("details", this)
            onNodeWithText("Versions").performClick()
            waitForIdle()
            assertEquals(2, onAllNodesWithText("Télécharger").fetchSemanticsNodes().size)
            shot("versions", this)
        }
    }

    private fun shot(name: String, test: ComposeUiTest) {
        val folder = System.getProperty("suite.shots") ?: return
        File(folder).mkdirs()
        ImageIO.write(test.onAllNodes(isRoot())[0].captureToImage().toAwtImage(), "png", File(folder, "$name.png"))
    }
}
