package com.sanobld.suite.clock.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockPrefs
import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.Bedtime
import com.sanobld.suite.clock.model.WAKE_ALARM_ID
import com.sanobld.suite.clock.sound.SleepSound
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.ExpressiveSwitch
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3FilterGroup
import com.sanobld.suite.ui.components.M3MorphSurface
import com.sanobld.suite.ui.components.M3PressRow
import com.sanobld.suite.ui.components.M3ShapeMorph
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.settings.ChoiceOption
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingChoiceRow
import com.sanobld.suite.ui.settings.SettingsSection
import com.sanobld.suite.ui.theme.M3Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BedtimeTab() {
    FollowTabRequests()
    val nav = currentNav()
    val data by ClockEngine.data.collectAsState()
    val bed = data.bedtime
    // Monday to Friday at 7:00 until the person chooses
    val wake = data.alarms.firstOrNull { it.id == WAKE_ALARM_ID } ?: Alarm(WAKE_ALARM_ID, 7, 0, days = 0b0011111, enabled = false)
    var dialog by rememberSaveable { mutableStateOf("") }
    fun save(b: Bedtime = bed, w: Alarm = wake) = ClockEngine.saveBedtime(b, w)
    val s = MaterialTheme.colorScheme
    TabPage(tx("clock_tab_bedtime")) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(16.dp, 4.dp, 16.dp, LocalBottomBarSpace.current + 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                M3ShapeMorph(M3Corners.all(if (bed.enabled && !nothing) 36.dp else 24.dp), if (bed.enabled && !nothing) s.primaryContainer else s.surfaceContainer, Modifier.fillMaxWidth(), PaddingValues(18.dp)) {
                    val ink = if (bed.enabled && !nothing) s.onPrimaryContainer else s.onSurface
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tx("clock_bed_plan"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = ink)
                            ExpressiveSwitch(bed.enabled, { on ->
                                save(bed.copy(enabled = on))
                                if (on) ClockEngine.data.value.alarms.firstOrNull { it.id == WAKE_ALARM_ID }?.let(::announce)
                            }, Modifier.semantics { contentDescription = tx("clock_bed_plan") })
                        }
                        NightRing(bed.hour * 60 + bed.minute, wake.hour * 60 + wake.minute, bed.enabled, Modifier.widthIn(max = 230.dp).fillMaxWidth()) {
                            val length = ((wake.hour * 60 + wake.minute) - (bed.hour * 60 + bed.minute)).mod(1440)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.Bedtime, null, tint = ink)
                                Text(durationText(length * 60_000L), style = MaterialTheme.typography.headlineSmall, color = ink)
                                Text(tx("clock_bed_sleep"), style = MaterialTheme.typography.bodySmall, color = ink)
                            }
                        }
                        M3PressRow(Modifier.fillMaxWidth()) {
                            HourTile(tx("clock_bed_time"), bed.hour, bed.minute, Modifier.weight(1f)) { dialog = "bed" }
                            HourTile(tx("clock_wake"), wake.hour, wake.minute, Modifier.weight(1f)) { dialog = "wake" }
                        }
                        DayPicker(wake.days, { if (it != 0) save(w = wake.copy(days = it, date = null)) })
                    }
                }
                AccessCard()
                SettingsSection(tx("clock_bed_options")) {
                    row {
                        val choices = listOf(-1, 0, 5, 15, 30, 45, 60)
                        SettingChoiceRow(
                            Icons.Rounded.Notifications, tx("clock_bed_remind"),
                            choices.map { ChoiceOption(it.toString(), if (it < 0) tx("clock_never") else if (it == 0) tx("clock_bed_remind_now") else tx("clock_before", mapOf("time" to durationText(it * 60_000L)))) },
                            bed.remind.toString(), { save(bed.copy(remind = it.toInt())) },
                        )
                    }
                    row { SettingActionRow(Icons.Rounded.Alarm, tx("clock_wake_options"), subtitle = soundTitle(wake.sound), enabled = data.alarms.any { it.id == WAKE_ALARM_ID }, onClick = { nav.push("alarm:$WAKE_ALARM_ID") { AlarmPage(it, WAKE_ALARM_ID) } }) }
                }
                SleepSounds()
            }
        }
    }
    when (dialog) {
        "bed" -> ClockTimeDialog(tx("clock_bed_time"), bed.hour, bed.minute, { dialog = "" }) { h, m -> dialog = ""; save(bed.copy(hour = h, minute = m)) }
        "wake" -> ClockTimeDialog(tx("clock_wake"), wake.hour, wake.minute, { dialog = "" }) { h, m -> dialog = ""; save(w = wake.copy(hour = h, minute = m)) }
    }
}

@Composable
private fun HourTile(title: String, hour: Int, minute: Int, modifier: Modifier, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    M3MorphSurface(M3Corners.all(24.dp), M3Corners.all(14.dp), if (nothing) s.surfaceContainerHighest else s.surface, modifier, padding = PaddingValues(horizontal = 4.dp, vertical = 14.dp), onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TimeLabel(hour, minute, MaterialTheme.typography.headlineLarge)
        }
    }
}

/** A day of 24 hours, midnight at the top, with the night as an arc. */
@Composable
private fun NightRing(from: Int, to: Int, on: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val s = MaterialTheme.colorScheme
    val dots = nothing
    val start by animateFloatAsState(from / 4f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "from")
    val sweep by animateFloatAsState((to - from).mod(1440) / 4f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "sweep")
    val color by animateColorAsState(if (dots) (if (on) s.onSurface else s.onSurfaceVariant) else if (on) s.primary else s.outline, M3Motion.effectsDefault(), label = "night")
    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            if (dots) {
                // One dot every 24 minutes: sixty of them stay apart
                for (i in 0 until 60) {
                    val a = i * 6f
                    val asleep = (a - start).mod(360f) <= sweep
                    val p = (a - 90f) * PI.toFloat() / 180f
                    drawCircle(if (asleep) color else s.onSurface.copy(alpha = 0.16f), r * if (asleep) 0.032f else 0.02f, Offset(center.x + r * 0.94f * cos(p), center.y + r * 0.94f * sin(p)))
                }
            } else {
                val w = r * 0.15f
                val box = Size(size.minDimension - w, size.minDimension - w)
                val corner = Offset(center.x - box.width / 2, center.y - box.height / 2)
                drawArc(s.surface, 0f, 360f, false, corner, box, style = Stroke(w))
                drawArc(color, start - 90f, sweep.coerceAtLeast(1f), false, corner, box, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

@Composable
private fun SleepSounds() {
    val settings = SuiteContainer.instance.settings
    val sound by settings.collectAsState(ClockPrefs.sleepSound)
    val minutes by settings.collectAsState(ClockPrefs.sleepMinutes)
    val playing by ClockEngine.sleeping.collectAsState()
    val now by rememberNow(1000, playing != null)
    SettingsSection(tx("clock_sleep_sounds"), footer = tx("clock_sleep_note")) {
        row {
            Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                M3FilterGroup(SleepSound.entries, SleepSound.entries.firstOrNull { it.id == sound } ?: SleepSound.Rain, {
                    settings.put(ClockPrefs.sleepSound, it.id)
                    if (playing != null) ClockEngine.startSleep(it, minutes)
                }, { tx("clock_sleep_${it.id}") })
                Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    RoundAction(if (playing != null) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, tx(if (playing != null) "clock_stop" else "clock_start"), Modifier.width(88.dp), strong = true) {
                        if (playing != null) ClockEngine.stopSleep() else ClockEngine.startSleep(SleepSound.entries.firstOrNull { it.id == sound } ?: SleepSound.Rain, minutes)
                    }
                    Text(
                        playing?.let { tx("clock_sleep_left", mapOf("time" to durationText((it.until - now).coerceAtLeast(0)))) } ?: tx("clock_sleep_for", mapOf("time" to durationText(minutes * 60_000L))),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        row {
            SettingChoiceRow(Icons.Rounded.Timelapse, tx("clock_sleep_length"), listOf(15, 30, 45, 60, 90, 480).map { ChoiceOption(it.toString(), durationText(it * 60_000L)) }, minutes.toString(), { settings.put(ClockPrefs.sleepMinutes, it.toInt()) })
        }
    }
}
