@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.files

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.SuiteRoot
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.files.data.FileEngine
import com.sanobld.suite.ui.theme.DesignStyle
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A storage made of real files, shown by the real screens. */
private fun sample(root: File) {
    fun file(path: String, size: Int = 100, age: Long = 3) = File(root, path).apply {
        parentFile.mkdirs()
        writeBytes(ByteArray(size) { (it % 7 + path.length).toByte() })
        setLastModified(1_766_000_000_000 - age * 86_400_000)
    }
    File(root, "Documents").mkdirs()
    file("Documents/Facture mars.pdf", 240_000)
    file("Documents/Notes.txt", 40)
    File(root, "Documents/Notes.txt").writeText("Liste\n- pain\n- lait\n")
    file("Documents/Budget 2026.xlsx", 52_000, 40)
    file("Download/application.apk", 3_400_000, 1)
    file("Download/musique.mp3", 2_100_000)
    file("Download/sauvegarde.zip")
    ZipOutputStream(File(root, "Download/sauvegarde.zip").outputStream()).use { z -> z.putNextEntry(ZipEntry("photos/plage.jpg")); z.write(ByteArray(5000)); z.closeEntry() }
    File(root, "Pictures").mkdirs()
    for ((i, c) in listOf(0x2E7DCC, 0xCC7A2E, 0x3AA55D).withIndex()) {
        val img = java.awt.image.BufferedImage(320, 240, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.paint = java.awt.GradientPaint(0f, 0f, java.awt.Color(c), 320f, 240f, java.awt.Color(c).darker().darker())
        g.fillRect(0, 0, 320, 240)
        g.dispose()
        ImageIO.write(img, "png", File(root, "Pictures/IMG_${i + 1}.png"))
    }
    File(root, "Videos").mkdirs()
}

fun filesTest(
    style: DesignStyle = DesignStyle.Material,
    dark: Boolean = false,
    width: Int = 411,
    height: Int = 891,
    before: (SettingsStore) -> Unit = {},
    /** An online account already signed in, answered by this client. */
    online: io.ktor.client.HttpClient? = null,
    test: DesktopComposeUiTest.(File, Explorer) -> Unit,
) {
    val temp = java.nio.file.Files.createTempDirectory("files-ui").toFile().canonicalFile
    val root = File(temp, "storage").also { it.mkdirs() }
    sample(root)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = runBlocking { SettingsStore.create(PreferenceDataStoreFactory.create(scope = scope) { File(temp, "s.preferences_pb") }, scope) }
    settings.put(Prefs.locale, "fr")
    settings.put(Prefs.accent, "blue")
    settings.put(Prefs.useDynamicColor, false)
    settings.put(Prefs.liteMode, "off")
    settings.put(Prefs.designStyle, style.key)
    settings.put(Prefs.theme, if (dark) "dark" else "light")
    before(settings)
    SuiteBootstrap.start(FilesApp, settings, scope)
    val explorer = Explorer(
        FileEngine(FileSystem.SYSTEM) { p, t -> File(p).setLastModified(t) }, settings, scope,
        volumeList = { listOf(Volume(root.path, VolumeKind.Internal, "", 128_000_000_000, 41_300_000_000)) },
        trashFallback = File(temp, "trash").path,
        dataDir = File(temp, "data").path,
        cloudHttp = { online ?: cloudHttpClient() },
    )
    if (online != null) com.sanobld.suite.files.data.CloudStore(FileSystem.SYSTEM, File(temp, "data/cloud.json").path)
        .put(com.sanobld.suite.files.data.CloudKind.Drive, mapOf("client" to "me", "secret" to "s", "refresh" to "r"))
    Files.install(explorer)
    try {
        runDesktopComposeUiTest(width = width, height = height) {
            mainClock.autoAdvance = false
            setContent { CompositionLocalProvider(LocalDensity provides Density(1f)) { SuiteRoot() } }
            settle()
            test(root, explorer)
        }
    } finally {
        temp.deleteRecursively()
    }
}

/** Files are read on other threads: time goes by steps, with a real pause between them. */
fun DesktopComposeUiTest.settle(ms: Long = 1800) {
    repeat(6) {
        mainClock.advanceTimeBy(ms / 6)
        Thread.sleep(80)
    }
    mainClock.advanceTimeBy(100)
}

fun DesktopComposeUiTest.shot(name: String) {
    val folder = System.getProperty("suite.shots") ?: return
    val file = File(folder, "files/$name.png").apply { parentFile.mkdirs() }
    ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", file)
}

/** Waits for a text that depends on the disk: a busy machine can be slow to answer. */
fun DesktopComposeUiTest.await(text: String) {
    repeat(20) {
        if (onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()) return
        settle(600)
    }
}

fun DesktopComposeUiTest.tap(text: String) {
    await(text)
    onAllNodesWithText(text).onFirst().performClick()
    settle()
}

private fun DesktopComposeUiTest.openDocuments(explorer: Explorer, root: File) {
    explorer.open(File(root, "Documents").path, root.path)
    settle()
}

class ScreensTest {
    @Test
    fun everyScreenInBothDesigns() {
        for (style in DesignStyle.entries) for (dark in listOf(false, true)) filesTest(style, dark) { root, explorer ->
            val tag = "${style.key}-${if (dark) "dark" else "light"}"
            await("Stockage interne")
            onNodeWithText("Stockage interne").assertIsDisplayed()
            shot("home-$tag")
            tap("Stockage interne")
            await("Documents")
            onNodeWithText("Documents").assertIsDisplayed()
            shot("folder-$tag")
            tap("Documents")
            await("Facture mars.pdf")
            onNodeWithText("Facture mars.pdf").assertIsDisplayed()
            onNodeWithText("Facture mars.pdf").performTouchInput { longClick() }
            settle()
            await("1 sélectionné(s)")
            onNodeWithText("1 sélectionné(s)").assertIsDisplayed()
            shot("selection-$tag")
            tap("Copier")
            await("Coller")
            onNodeWithText("Coller").assertIsDisplayed()
            shot("paste-$tag")
            explorer.clip = null
            explorer.open(File(root, "Pictures").path)
            explorer.settings.put(FilesPrefs.grid, true)
            settle()
            shot("grid-$tag")
            explorer.settings.put(FilesPrefs.grid, false)
            onNodeWithContentDescription("Espace").performClick()
            settle()
            tap("Analyser")
            settle()
            shot("space-$tag")
            onNodeWithContentDescription("Corbeille").performClick()
            settle()
            await("Corbeille vide")
            onNodeWithText("Corbeille vide").assertIsDisplayed()
        }
    }

    @Test
    fun swipeSendsToTheTrashAndUndoBringsBack() {
        for (style in DesignStyle.entries) filesTest(style) { root, explorer ->
            openDocuments(explorer, root)
            val file = File(root, "Documents/Facture mars.pdf")
            onNodeWithText("Facture mars.pdf").performTouchInput { swipeLeft(startX = right - 10f, endX = right - width * 0.3f, durationMillis = 600) }
            settle()
            assertTrue(file.exists(), "a short swipe deletes nothing")
            onNodeWithText("Facture mars.pdf").performTouchInput { down(centerRight.copy(x = right - 10f)); moveBy(androidx.compose.ui.geometry.Offset(-width * 0.65f, 0f)) }
            mainClock.advanceTimeBy(200)
            shot("swipe-${style.key}")
            onNodeWithText("Facture mars.pdf").performTouchInput { up() }
            settle()
            assertFalse(file.exists())
            onNodeWithText("Annuler").performClick()
            settle()
            assertTrue(file.exists(), "undo restores the file")
            await("Facture mars.pdf")
            onNodeWithText("Facture mars.pdf").assertIsDisplayed()
        }
    }

    @Test
    fun trashTabAndArchiveAndSearchAndText() {
        for (style in DesignStyle.entries) filesTest(style, dark = style == DesignStyle.Nothing) { root, explorer ->
            openDocuments(explorer, root)
            explorer.trash(listOf(File(root, "Documents/Budget 2026.xlsx").path))
            settle()
            onNodeWithContentDescription("Corbeille").performClick()
            settle()
            await("Budget 2026.xlsx")
            onNodeWithText("Budget 2026.xlsx").assertIsDisplayed()
            shot("trash-${style.key}")
            onNodeWithContentDescription("Fichiers").performClick()
            settle()
            tap("Notes.txt")
            settle()
            shot("text-${style.key}")
            onNodeWithContentDescription("Modifier").assertIsDisplayed()
        }
        filesTest { root, explorer ->
            explorer.open(File(root, "Download").path, root.path)
            settle()
            tap("sauvegarde.zip")
            await("photos/plage.jpg")
            onNodeWithText("photos/plage.jpg").assertIsDisplayed()
            shot("archive")
            tap("Extraire dans un dossier")
            // The folder name and what becomes of the archive are asked first
            await("Mettre l'archive à la corbeille après extraction")
            onAllNodesWithText("Extraire").onLast().performClick()
            settle()
            assertTrue(File(root, "Download/sauvegarde/photos/plage.jpg").exists())
            explorer.home()
            settle()
            tap("Images")
            settle()
            await("IMG_1.png")
            onNodeWithText("IMG_1.png").assertIsDisplayed()
            shot("category")
            tap("IMG_1.png")
            settle()
            shot("viewer")
        }
    }

    @Test
    fun wideWindow() {
        for (style in DesignStyle.entries) filesTest(style, dark = style == DesignStyle.Nothing, width = 1280, height = 800) { root, explorer ->
            shot("wide-home-${style.key}")
            openDocuments(explorer, root)
            shot("wide-folder-${style.key}")
        }
    }

    @Test
    fun arabicAndNoAnimations() {
        filesTest(before = { it.put(Prefs.locale, "ar"); it.put(Prefs.animLevel, 2) }) { root, explorer ->
            openDocuments(explorer, root)
            shot("arabic")
        }
    }
}
