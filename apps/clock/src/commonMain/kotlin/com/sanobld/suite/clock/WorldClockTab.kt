package com.sanobld.suite.clock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.TabPage
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** First version: the time here. The cities come with the real app. */
@Composable
internal fun WorldClockTab() {
    val time by produceState("") {
        while (true) {
            AppVisibility.awaitVisible()
            val now = Clock.System.now()
            val t = now.toLocalDateTime(TimeZone.currentSystemDefault())
            value = t.hour.toString().padStart(2, '0') + ":" + t.minute.toString().padStart(2, '0')
            // Until the next minute, not every second
            delay(60_000L - now.toEpochMilliseconds() % 60_000L)
        }
    }
    TabPage(tx("clock_tab_world")) {
        Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(time, style = MaterialTheme.typography.displayLarge)
            Text(TimeZone.currentSystemDefault().id, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
