@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sanobld.suite.files

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyncScreenTest {
    @Test
    fun aFolderIsKeptInTheCloudFromItsMenu() {
        val fake = FakeDrive()
        filesTest(online = fake.client) { root, explorer ->
            explorer.open(File(root, "Documents").path, root.path)
            settle()
            onNodeWithContentDescription("Menu du dossier").performClick()
            settle()
            tap("Garder aussi dans le cloud")
            settle()
            shot("sync-dialog")
            tap("Google Drive")
            await("Gardé aussi dans Google Drive")
            settle()
            settle()
            shot("sync-folder")
            onNodeWithText("Gardé aussi dans Google Drive").assertIsDisplayed()
            assertEquals("Documents", fake.items.first { it.folder }.name)
            assertTrue(fake.items.any { it.name == "Notes.txt" })
        }
    }
}
