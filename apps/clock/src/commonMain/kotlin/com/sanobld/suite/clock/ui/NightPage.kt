package com.sanobld.suite.clock.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockPrefs
import com.sanobld.suite.clock.ClockTime
import com.sanobld.suite.clock.FullScreenEffect
import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.nextAlarm
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.theme.LocalReducedMotion
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime

/** A dim clock on black, for the bedside table. It moves a little every minute, to spare the screen. */
@Composable
fun NightPage(nav: NavController) {
    FullScreenEffect()
    val data by ClockEngine.data.collectAsState()
    val now by rememberNow(60_000)
    val t = Instant.fromEpochMilliseconds(now).toLocalDateTime(ClockTime.zone())
    val face by SuiteContainer.instance.settings.collectAsState(ClockPrefs.face)
    // The accent is made pale first: the dark accent of the light theme would vanish on black
    val ink = lerp(Color.Black, if (nothing) Color.White else lerp(MaterialTheme.colorScheme.primary, Color.White, 0.5f), 0.6f)
    val step = (now / 60_000).toInt()
    val spec = if (LocalReducedMotion.current) snap<Float>() else tween<Float>(4000)
    val x by animateFloatAsState(((step * 7) % 11 - 5) * 6f, spec, label = "x")
    val y by animateFloatAsState(((step * 5) % 13 - 6) * 8f, spec, label = "y")
    val leave = tx("clock_night_leave")
    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { nav.pop() } }
            .semantics { onClick(leave) { nav.pop() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(48.dp).graphicsLayer { translationX = x * density; translationY = y * density }, Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            // The white dial would light the room: only the digits here, unless the person prefers hands
            if (face == "analog") Box(Modifier.widthIn(max = 280.dp).alpha(0.4f)) { AnalogClock(now, ClockTime.zone(), false) }
            else ClockDigits(digits(t.hour, t.minute, use24()), MaterialTheme.typography.displayLarge.copy(fontSize = 140.sp, lineHeight = 150.sp), color = ink, fit = true)
            Text(dateText(t.date), style = MaterialTheme.typography.titleMedium, color = ink)
            data.nextAlarm()?.let { a ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Alarm, tx("clock_alarm"), Modifier.size(16.dp), tint = ink)
                    Text(whenText(a.ringsAt, now), style = MaterialTheme.typography.bodyMedium, color = ink)
                }
            }
        }
    }
}
