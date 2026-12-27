package com.sanobld.suite

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.sanobld.suite.data.BackupSpec
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.theme.DesignStyle
import kotlinx.coroutines.flow.StateFlow

/**
 * What an app of the suite gives to the common base. The base does the rest: theme, navigation bar or side
 * rail, page transitions, settings, languages, battery saver.
 *
 * With one tab only, no navigation bar is shown.
 */
class SuiteApp(
    /** Short stable id ("clock"). Names the settings folder on computers. */
    val id: String,
    /** Name shown to the person. Read again after a language change. */
    val name: () -> String,
    val version: String,
    val tabs: List<SuiteTab>,
    /** "Update" is a page of the settings. True would give it a tab of its own in the bar. */
    val updatesAsTab: Boolean = false,
    /** Designs the app offers. With Material only, the choice is not shown. */
    val styles: Set<DesignStyle> = setOf(DesignStyle.Material, DesignStyle.Nothing),
    /** Strings of the app: gets a language code, returns the JSON file. Null when it has none. */
    val strings: (suspend (String) -> ByteArray)? = null,
    /** The app's own settings pages, shown first in the settings. */
    val settingsPages: List<SuiteSettingsPage> = emptyList(),
    /** Where the data of the app comes from, shown on the About page (name to web address). */
    val credits: List<Pair<String, String>> = emptyList(),
    /** Something that can cover the whole app at any time (an alarm that rings). */
    val overlay: SuiteOverlay? = null,
    /**
     * Runs once per process, after the settings are read. On Android the process can start without any screen
     * (an alarm wakes it): work that must not wait for the interface goes here.
     */
    val onStart: (SuiteContainer) -> Unit = {},
    /**
     * Computers: while it is true, closing the window hides it next to the system clock instead of quitting,
     * and only one copy of the app runs. Null: closing always quits.
     */
    val keepsRunning: StateFlow<Boolean>? = null,
    /** What the backup of the app holds, on top of its settings. */
    val backup: BackupSpec = BackupSpec(),
)

/** Content drawn above the pages while [visible] is true. It is always composed, so it can play its exit. */
class SuiteOverlay(val visible: StateFlow<Boolean>, val content: @Composable () -> Unit)

/** One top level screen. */
class SuiteTab(
    val id: String,
    val outlined: ImageVector,
    val filled: ImageVector,
    val label: () -> String,
    val content: @Composable () -> Unit,
)

/** A settings page that belongs to one app. */
class SuiteSettingsPage(
    val id: String,
    val icon: ImageVector,
    val title: () -> String,
    val subtitle: () -> String,
    val content: @Composable (NavController) -> Unit,
)
