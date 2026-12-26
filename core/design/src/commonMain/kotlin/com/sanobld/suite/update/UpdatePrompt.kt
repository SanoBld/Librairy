package com.sanobld.suite.update

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.theme.showApp

/** Versions already announced on screen since the app started. */
private val announced = mutableSetOf<String>()

private fun NavController.openUpdates() {
    val app = SuiteContainer.instance.app
    // The last tab (update/UpdatesTab.kt), or a page of the settings
    if (app.updatesAsTab) selectTab(app.shownTabs.lastIndex) else openUpdatesPage()
}

/** Says once that a new version exists, and opens the updates page from the message or the notification. */
@Composable
internal fun UpdatePrompt(nav: NavController) {
    val asked by Updater.openRequests.collectAsState()
    LaunchedEffect(asked) {
        if (asked > 0) {
            Updater.openRequests.value = 0
            nav.openUpdates()
            Updater.check()
        }
    }
    val state by Updater.state.collectAsState()
    val version = state.release?.version ?: return
    LaunchedEffect(version) {
        if (!announced.add(version)) return@LaunchedEffect
        val answer = M3Overlay.snackbar.showApp(
            tx("upd_available", mapOf("v" to version)),
            actionLabel = tx("upd_see"),
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        if (answer == SnackbarResult.ActionPerformed) nav.openUpdates()
    }
}
