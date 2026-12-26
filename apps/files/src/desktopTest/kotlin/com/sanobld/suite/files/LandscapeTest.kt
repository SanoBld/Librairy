package com.sanobld.suite.files

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import java.io.File
import kotlin.test.Test

/** A phone lying on its side: little height, and everything has to stay in reach. */
@OptIn(ExperimentalTestApi::class)
class LandscapeTest {
    private fun sideways(test: DesktopComposeUiTest.(File, Explorer) -> Unit) = filesTest(width = 891, height = 411, test = test)

    @Test
    fun homeFolderSelectionAndDialogs() = sideways { root, explorer ->
        shot("land-home")
        explorer.open(File(root, "Documents").path, root.path)
        settle()
        shot("land-tip")
        tap("Compris")
        onNodeWithText("Facture mars.pdf").performTouchInput { longClick() }
        settle()
        shot("land-selection")
        tap("Copier")
        await("Coller")
        onNodeWithText("Coller").assertIsDisplayed()
        shot("land-paste")
        explorer.clip = null
        explorer.home()
        settle()
        onNodeWithContentDescription("Espace").performClick()
        settle()
        tap("Analyser")
        settle()
        shot("land-space")
        onNodeWithContentDescription("Corbeille").performClick()
        settle()
        shot("land-trash")
    }

    @Test
    fun viewers() = sideways { root, explorer ->
        explorer.open(File(root, "Pictures").path, root.path)
        settle()
        tap("IMG_1.png")
        shot("land-picture")
    }
}
