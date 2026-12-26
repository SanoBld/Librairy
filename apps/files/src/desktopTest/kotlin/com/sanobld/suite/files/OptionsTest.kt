package com.sanobld.suite.files

import com.sanobld.suite.files.data.analyze
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OptionsTest {
    private fun zip(file: File) = ZipOutputStream(file.outputStream()).use {
        it.putNextEntry(ZipEntry("a.txt"))
        it.write("a".toByteArray())
    }

    private fun androidx.compose.ui.test.DesktopComposeUiTest.until(done: () -> Boolean) {
        repeat(20) {
            if (done()) return
            settle(600)
        }
        assertTrue(done())
    }

    @Test
    fun anArchiveCanLeaveForTheTrashOnceUnpacked() = filesTest { root, explorer ->
        val kept = File(root, "Documents/kept.zip").also { zip(it) }
        val gone = File(root, "Documents/gone.zip").also { zip(it) }
        val broken = File(root, "Documents/broken.zip").apply { writeText("not an archive") }
        explorer.extract(listOf(kept.path), null, false)
        until { File(root, "Documents/kept/a.txt").exists() && !explorer.busy }
        assertTrue(kept.exists())
        explorer.extract(listOf(gone.path), "Named", true)
        until { !gone.exists() && !explorer.busy }
        assertEquals("a", File(root, "Documents/Named/a.txt").readText())
        // What could not be unpacked stays where it is
        explorer.extract(listOf(broken.path), null, true)
        until { !explorer.busy }
        assertTrue(broken.exists())
    }

    @Test
    fun filesAreDuplicatedAndRenamedTogether() = filesTest { root, explorer ->
        val folder = File(root, "Batch").apply { mkdirs() }
        val one = File(folder, "x.txt").apply { writeText("1") }
        val two = File(folder, "y.jpg").apply { writeText("2") }
        File(folder, "Trip (1).txt").writeText("taken")
        explorer.duplicate(listOf(one.path))
        until { folder.list()!!.size == 4 && !explorer.busy }
        explorer.renameAll(listOf(one.path, two.path), "Trip")
        until { !two.exists() && !explorer.busy }
        assertEquals("1", File(folder, "Trip (2).txt").readText())
        assertEquals("2", File(folder, "Trip (3).jpg").readText())
        assertEquals("taken", File(folder, "Trip (1).txt").readText())
    }

    @Test
    fun aSwipeTowardTheEndSelectsAndTheTipIsSaidOnce() = filesTest { root, explorer ->
        explorer.open(File(root, "Documents").path, root.path)
        settle()
        await("Compris")
        shot("tip")
        tap("Compris")
        assertTrue(onAllNodesWithText("Compris").fetchSemanticsNodes().isEmpty())
        onNodeWithText("Facture mars.pdf").performTouchInput { swipeRight(startX = 40f, endX = width * 0.8f, durationMillis = 500) }
        settle()
        assertTrue(onAllNodesWithText("1 sélectionné(s)").fetchSemanticsNodes().isNotEmpty())
        assertTrue(File(root, "Documents/Facture mars.pdf").exists())
    }

    @Test
    fun aSwipeAsksFirstWhenSaidSo() = filesTest(before = { it.put(FilesPrefs.confirmTrash, true) }) { root, explorer ->
        explorer.open(File(root, "Documents").path, root.path)
        settle()
        val file = File(root, "Documents/Facture mars.pdf")
        onNodeWithText("Facture mars.pdf").performTouchInput {
            down(centerRight.copy(x = right - 10f))
            moveBy(androidx.compose.ui.geometry.Offset(-width * 0.65f, 0f))
        }
        mainClock.advanceTimeBy(200)
        shot("swipe_left")
        onNodeWithText("Facture mars.pdf").performTouchInput { up() }
        settle()
        await("Mettre 1 élément(s) à la corbeille ?")
        assertTrue(file.exists())
    }

    @Test
    fun onlyOldDownloadsAreOffered() = filesTest { root, explorer ->
        val long = System.currentTimeMillis() - 200L * 24 * 3600 * 1000
        fun old(path: String) = File(root, path).apply { parentFile.mkdirs(); writeText(path); setLastModified(long) }
        old("Download/last year.iso")
        old("Documents/kept.txt")
        File(root, "Download/today.txt").writeText("new")
        val found = explorer.engine.analyze(root.path, { false }) {}
        val names = found.old.map { it.name }
        assertTrue("last year.iso" in names)
        assertFalse("kept.txt" in names)
        assertFalse("today.txt" in names)
    }

    @Test
    fun theSettingsAreShown() = filesTest(height = 2400) { _, _ ->
        onNodeWithContentDescription(com.sanobld.suite.core.L.settingsTitle).performClick()
        settle()
        tap("Explorateur")
        await("Gestes")
        shot("settings")
        assertFalse(onAllNodesWithText("Gestes").fetchSemanticsNodes().isEmpty())
    }
}
