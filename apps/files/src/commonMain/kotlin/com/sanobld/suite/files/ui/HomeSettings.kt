package com.sanobld.suite.files.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.files.Files
import com.sanobld.suite.files.FilesPrefs
import com.sanobld.suite.files.places
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection

/** The parts of the home screen under the storages, in their first order. */
enum class HomeSection(val id: String, val label: String, val shown: BoolPref?) {
    Quick("quick", "files_quick", FilesPrefs.homePlaces),
    Categories("categories", "files_categories", FilesPrefs.homeCategories),
    Cloud("cloud", "files_cl_title", FilesPrefs.homeCloud),
    Favorites("favorites", "files_favorites", null),
    Recents("recents", "files_recent", FilesPrefs.homeRecents),
    Newest("newest", "files_newest", FilesPrefs.homeNewest),
}

/** The saved order, with any section it does not name yet at the end. */
fun homeSections(saved: String): List<HomeSection> {
    val named = saved.split(',').mapNotNull { id -> HomeSection.entries.firstOrNull { it.id == id } }.distinct()
    return named + HomeSection.entries.filter { it !in named }
}

private fun sectionIcon(section: HomeSection) = when (section) {
    HomeSection.Quick -> Icons.Rounded.Bookmark
    HomeSection.Categories -> Icons.Rounded.Category
    HomeSection.Cloud -> Icons.Rounded.Cloud
    HomeSection.Favorites -> Icons.Rounded.Star
    HomeSection.Recents -> Icons.Rounded.History
    HomeSection.Newest -> Icons.Rounded.NewReleases
}

fun openHomeSettings(nav: NavController) {
    nav.push("files_home") { HomeSettingsPage(it) }
}

/** What the home screen shows: its sections, their order, and the folders of the quick access. */
@Composable
private fun HomeSettingsPage(nav: NavController) {
    val settings = Files.explorer.settings
    val orderText by settings.collectAsState(FilesPrefs.homeOrder)
    val hiddenText by settings.collectAsState(FilesPrefs.homeHidden)
    val order = homeSections(orderText)
    val hidden = hiddenText.split(',').filter { it.isNotEmpty() }.toSet()
    val folders = remember { places() }
    SettingsPageFrame(nav, tx("files_customize")) {
        SettingsSection(tx("files_s_sections")) {
            order.forEachIndexed { i, section ->
                row {
                    val pref = section.shown
                    val on = if (pref == null) true else settings.collectAsState(pref).value
                    SettingActionRow(
                        sectionIcon(section), tx(section.label),
                        onClick = pref?.let { { settings.put(it, !on) } },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (i > 0) ActionIcon(Icons.Rounded.ArrowUpward, tx("files_move_up") + " " + tx(section.label)) {
                                    val next = order.toMutableList()
                                    next.add(i - 1, next.removeAt(i))
                                    settings.put(FilesPrefs.homeOrder, next.joinToString(",") { it.id })
                                }
                                if (pref != null) Switch(on, { settings.put(pref, it) })
                            }
                        },
                    )
                }
            }
        }
        if (folders.isNotEmpty()) SettingsSection(tx("files_quick")) {
            for (place in folders) row {
                SettingSwitchRow(Icons.Rounded.Folder, placeName(place.id), place.id !in hidden, { on ->
                    settings.put(FilesPrefs.homeHidden, (if (on) hidden - place.id else hidden + place.id).joinToString(","))
                })
            }
        }
    }
}
