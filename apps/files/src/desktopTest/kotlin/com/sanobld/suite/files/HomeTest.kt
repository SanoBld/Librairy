@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.files

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.sanobld.suite.ui.theme.DesignStyle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The settings of the suite, then the page of this app. */
fun DesktopComposeUiTest.openFilesSettings() {
    onNodeWithContentDescription(com.sanobld.suite.core.L.settingsTitle).performClick()
    settle()
    tap("Explorateur")
    settle()
}

class HomeTest {
    @Test
    fun aFolderIsMadeByALongPressOnTheEmptySpace() = filesTest { root, explorer ->
        explorer.open(File(root, "Documents").path, root.path)
        settle()
        assertTrue(onAllNodesWithText("Nouveau").fetchSemanticsNodes().isEmpty())
        onAllNodes(isRoot()).onFirst().performTouchInput { longClick(androidx.compose.ui.geometry.Offset(width / 2f, height * 0.7f)) }
        settle()
        shot("long-press-menu")
        tap("Nouveau dossier")
        onNodeWithText("Créer").assertIsDisplayed()
        // And from the menu of the folder, for whoever does not know the long press
        tap("Annuler")
        onNodeWithContentDescription("Menu du dossier").performClick()
        settle()
        shot("folder-menu")
        onNodeWithText("Nouveau dossier").assertIsDisplayed()
    }

    @Test
    fun theSectionsOfTheHomeScreenAreOrderedAndHidden() = filesTest { _, explorer ->
        shot("home-clean")
        tap("Personnaliser l'accueil")
        settle()
        shot("home-settings")
        onNodeWithContentDescription("Monter Catégories").performClick()
        settle()
        assertEquals("categories", explorer.settings.get(FilesPrefs.homeOrder).substringBefore(','))
    }

    @Test
    fun aWideScreenShowsTheChosenFileBesideTheList() {
        for (style in DesignStyle.entries) filesTest(style, style == DesignStyle.Nothing, width = 1280, height = 800) { root, explorer ->
            explorer.open(File(root, "Documents").path, root.path)
            settle()
            shot("pane-empty-${style.key}")
            tap("Notes.txt")
            await("Ouvrir")
            settle()
            shot("pane-text-${style.key}")
            onNodeWithText("Ouvrir").assertIsDisplayed()
            explorer.open(File(root, "Pictures").path, root.path)
            settle()
            tap("IMG_1.png")
            settle()
            shot("pane-picture-${style.key}")
            // A column name sorts
            onAllNodesWithText("Taille").onFirst().performClick()
            settle()
            assertEquals("size", explorer.settings.get(FilesPrefs.sort))
        }
    }
}
