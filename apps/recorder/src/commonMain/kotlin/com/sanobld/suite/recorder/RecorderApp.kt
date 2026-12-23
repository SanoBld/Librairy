package com.sanobld.suite.recorder

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.sanobld.suite.SuiteApp
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.recorder.resources.Res
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.TabPage

/** What this app gives to the common base (see SuiteApp). */
val RecorderApp = SuiteApp(
    id = "recorder",
    name = { tx("recorder_app") },
    version = SUITE_VERSION,
    tabs = listOf(
        SuiteTab("record", Icons.Outlined.Mic, Icons.Rounded.Mic, { tx("recorder_tab_record") }) { SoonTab("recorder_tab_record", Icons.Rounded.Mic) },
        SuiteTab("library", Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic, { tx("recorder_tab_library") }) { SoonTab("recorder_tab_library", Icons.Rounded.LibraryMusic) },
    ),
    strings = { code -> Res.readBytes("files/strings/$code.json") },
)

/** Takes the place of a screen that is not written yet. */
@Composable
private fun SoonTab(titleKey: String, icon: ImageVector) {
    TabPage(tx(titleKey)) { EmptyState(icon, tx(titleKey), tx("recorder_soon")) }
}
