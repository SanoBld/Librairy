package com.sanobld.suite.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.L
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.navigation.openSettings

/** Full page error: the message, "Retry", and a way to the settings, so nobody stays stuck on the page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun M3ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val nav = currentNav()
    Column(
        modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        M3EmptyState(icon = Icons.Rounded.ErrorOutline, message = message)
        Spacer(Modifier.height(8.dp))
        // Side by side, or one under the other when the labels are long (German, Russian...)
        FlowRow(
            Modifier.padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            M3LabelButton(label = L.commonRetry, onClick = onRetry, icon = Icons.Rounded.Refresh)
            M3LabelButton(label = L.navSettings, onClick = { nav.openSettings() }, kind = M3ButtonKind.Tonal, icon = Icons.Rounded.Settings)
        }
    }
}
