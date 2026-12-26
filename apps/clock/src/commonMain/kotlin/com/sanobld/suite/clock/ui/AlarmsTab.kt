package com.sanobld.suite.clock.ui

import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.sanobld.suite.ui.theme.m3Clickable
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.LocalNoAnimations
import com.sanobld.suite.ui.components.M3ShapeMorph
import com.sanobld.suite.core.PlatformCaps
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockTime
import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.WAKE_ALARM_ID
import com.sanobld.suite.clock.model.localDate
import com.sanobld.suite.clock.model.nextAlarm
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.ExpressiveSwitch
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3MorphSurface
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.theme.M3Motion
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

/** Lines of the grid above the first alarm. */
private const val HEADERS = 2

@Composable
fun AlarmsTab() {
    FollowTabRequests()
    val nav = currentNav()
    val data by ClockEngine.data.collectAsState()
    var picking by rememberSaveable { mutableStateOf(false) }
    // One card open at a time, with what is changed most often; a new alarm opens by itself
    var open by rememberSaveable { mutableStateOf("") }
    TabPage(tx("clock_tab_alarms")) {
        Box(Modifier.fillMaxSize()) {
            val list = data.alarms.sortedWith(compareBy({ it.hour * 60 + it.minute }, { it.id }))
            if (list.isEmpty()) {
                EmptyState(Icons.Rounded.Alarm, tx("clock_no_alarm"), tx("clock_no_alarm_text"), Modifier.padding(bottom = 80.dp))
            } else {
                val grid = rememberLazyGridState()
                // The card that opens comes to the top: its last rows would be under the bar
                LaunchedEffect(open) {
                    val index = list.indexOfFirst { it.id == open }
                    if (index >= 0) {
                        delay(220)
                        grid.animateScrollToItem(index + HEADERS)
                    }
                }
                LazyVerticalGrid(
                    GridCells.Adaptive(330.dp),
                    Modifier.fillMaxSize(),
                    grid,
                    contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, LocalBottomBarSpace.current + if (open.isEmpty()) 116.dp else 400.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "next", span = { GridItemSpan(maxLineSpan) }) { NextAlarmLine() }
                    item(key = "access", span = { GridItemSpan(maxLineSpan) }) { AlarmNotices() }
                    items(list, key = { it.id }) { a ->
                        Box(Modifier.animateItem()) {
                            // Same corners as the card, which is rounder when on
                            val on = a.enabled || a.snoozedUntil > 0
                            Dismissible(RoundedCornerShape(if (nothing) 16.dp else if (on) 36.dp else 20.dp), { remove(a) }) {
                                AlarmCard(
                                    a, open == a.id,
                                    onToggle = { open = if (open == a.id) "" else a.id },
                                    onMore = { nav.push("alarm:${a.id}") { AlarmPage(it, a.id) } },
                                )
                            }
                        }
                    }
                }
            }
            ClockFab(Icons.Rounded.Add, tx("clock_add_alarm")) { picking = true }
        }
    }
    if (picking) {
        val soon = remember { Instant.fromEpochMilliseconds(ClockTime.now() + 3_600_000).toLocalDateTime(ClockTime.zone()) }
        ClockTimeDialog(tx("clock_add_alarm"), soon.hour, 0, { picking = false }) { h, m ->
            picking = false
            val added = ClockEngine.newAlarm(h, m)
            open = added.id
            announce(added)
        }
    }
}

/** "Sonnera dans 7 h 32 min": the person sees at once if the day is wrong. */
internal fun announce(alarm: Alarm) {
    if (alarm.ringsAt > 0) M3Overlay.toast(tx("clock_rings_in", mapOf("time" to durationText(alarm.ringsAt - ClockTime.now()))))
}

@Composable
private fun NextAlarmLine() {
    val data by ClockEngine.data.collectAsState()
    val now by rememberNow(60_000)
    val next = data.nextAlarm()
    val text = if (next == null) tx("clock_none_active") else tx("clock_next_in", mapOf("time" to durationText((next.ringsAt - now).coerceAtLeast(0))))
    Text(text, Modifier.padding(start = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun AlarmNotices() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AccessCard()
        if (ClockEngine.platform.needsRunningApp) NoticeCard(
            Icons.Rounded.Info, tx("clock_pc_title"), tx("clock_pc_text"),
        )
    }
}

/** Deletes with a way back: the wake-up alarm also belongs to the Bedtime tab. */
internal fun remove(alarm: Alarm) {
    val bed = ClockEngine.data.value.bedtime
    ClockEngine.deleteAlarm(alarm.id)
    undo(tx("clock_alarm_deleted")) { if (alarm.id == WAKE_ALARM_ID) ClockEngine.saveBedtime(bed, alarm) else ClockEngine.saveAlarm(alarm) }
}

@Composable
private fun AlarmCard(alarm: Alarm, expanded: Boolean, onToggle: () -> Unit, onMore: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val dots = nothing
    val nav = currentNav()
    val on = alarm.enabled || alarm.snoozedUntil > 0
    val color by animateColorAsState(if (on && !dots) s.primaryContainer else s.surfaceContainer, M3Motion.effectsDefault(), label = "card")
    val ink by animateColorAsState(if (!on) s.onSurfaceVariant else if (dots) s.onSurface else s.onPrimaryContainer, M3Motion.effectsDefault(), label = "ink")
    var dialog by rememberSaveable { mutableStateOf("") }
    val still = LocalReducedMotion.current || LocalNoAnimations.current
    val turn by animateFloatAsState(if (expanded) 180f else 0f, if (still) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(), label = "chevron")
    val name = if (alarm.id == WAKE_ALARM_ID) alarm.label.ifEmpty { tx("clock_wake") } else alarm.label
    M3ShapeMorph(
        // On: rounder, as if it stood out
        M3Corners.all(if (dots) 16.dp else if (on) 36.dp else 20.dp),
        color,
        Modifier.fillMaxWidth(),
        PaddingValues(0.dp),
    ) {
        Column(Modifier.fillMaxWidth().m3Clickable(onToggle, shape = MaterialTheme.shapes.large).padding(start = 22.dp, top = 12.dp, end = 14.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(
                    Icons.Rounded.ExpandMore, tx(if (expanded) "clock_collapse" else "clock_expand"),
                    Modifier.padding(6.dp).graphicsLayer { rotationZ = turn }, tint = ink,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    // A tap on the hour changes it, without opening anything first
                    Box(Modifier.m3Clickable({ dialog = "time" }, shape = MaterialTheme.shapes.medium)) {
                        TimeLabel(alarm.hour, alarm.minute, MaterialTheme.typography.displayMedium.copy(fontWeight = if (on || dots) MaterialTheme.typography.displayMedium.fontWeight else FontWeight.Normal), color = ink)
                    }
                }
                ExpressiveSwitch(
                    checked = on,
                    onCheckedChange = { v -> ClockEngine.toggleAlarm(alarm.id, v)?.let { if (v) announce(it) } },
                    modifier = Modifier.semantics { contentDescription = timeText(alarm.hour, alarm.minute) },
                )
            }
            Text(alarmDays(alarm), Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = if (on) 0.85f else 1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            AnimatedVisibility(
                expanded,
                enter = if (still) fadeIn(snap()) else expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(tween(220, delayMillis = 60)),
                exit = if (still) fadeOut(snap()) else shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(tween(120)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DayPicker(alarm.days, { ClockEngine.saveAlarm(alarm.copy(days = it, date = null, pauseFrom = null, pauseTo = null, skipUntil = 0)) }, Modifier.padding(end = 8.dp, bottom = 6.dp), off = if (dots) s.surfaceContainerHighest else s.surface)
                    CardRow(Icons.AutoMirrored.Rounded.Label, alarm.label.ifEmpty { tx("clock_name") }, ink) { dialog = "name" }
                    CardRow(Icons.Rounded.MusicNote, soundTitle(alarm.sound), ink) {
                        nav.push("sound") { n -> SoundPage(n, alarm.sound, allowDefault = true) { picked -> ClockEngine.data.value.alarms.firstOrNull { it.id == alarm.id }?.let { ClockEngine.saveAlarm(it.copy(sound = picked)) } } }
                    }
                    if (PlatformCaps.name != "desktop") CardRow(Icons.Rounded.Vibration, tx("clock_vibrate"), ink, checked = alarm.vibrate) { ClockEngine.saveAlarm(alarm.copy(vibrate = !alarm.vibrate)) }
                    CardRow(Icons.Rounded.Tune, tx("clock_more"), ink, onClick = onMore)
                    CardRow(Icons.Rounded.Delete, tx("clock_delete"), ink) { remove(alarm) }
                }
            }
        }
    }
    when (dialog) {
        "time" -> ClockTimeDialog(tx("clock_alarm_time"), alarm.hour, alarm.minute, { dialog = "" }) { h, m ->
            dialog = ""
            announce(ClockEngine.saveAlarm(alarm.copy(hour = h, minute = m, enabled = true, skipUntil = 0)))
        }
        "name" -> NameDialog(tx("clock_name"), alarm.label, { dialog = "" }) { dialog = ""; ClockEngine.saveAlarm(alarm.copy(label = it)) }
    }
}

/** One setting inside an open card, as tall as a finger. */
@Composable
private fun CardRow(icon: ImageVector, text: String, ink: Color, checked: Boolean? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .m3Clickable(onClick, shape = MaterialTheme.shapes.small, role = if (checked == null) Role.Button else Role.Checkbox)
            .semantics(mergeDescendants = true) { if (checked != null) toggleableState = ToggleableState(checked) }
            .padding(horizontal = 4.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = ink)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (checked != null) Icon(if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, Modifier.padding(end = 8.dp).size(22.dp), tint = ink)
    }
}

/** What follows the hour on a card: the snooze, the pause, the days, or the date. */
@Composable
internal fun alarmDays(a: Alarm): String {
    val order = useWeekOrder()
    val zone = ClockTime.zone()
    val today = localDate(ClockTime.now(), zone)
    return when {
        a.snoozedUntil > 0 -> tx("clock_snoozed_until", mapOf("time" to timeText(a.snoozedUntil)))
        a.days != 0 && a.pauseTo != null && a.pauseFrom != null && a.pauseTo >= today.toEpochDays() ->
            daysText(a.days, order) + " · " + tx("clock_paused_range", mapOf("from" to shortDate(a.pauseFrom), "to" to shortDate(a.pauseTo)))
        a.days != 0 && a.skipUntil > 0 -> daysText(a.days, order) + " · " + tx("clock_next_on", mapOf("date" to dateText(localDate(a.nextAt, zone), short = true)))
        a.days != 0 -> daysText(a.days, order)
        a.nextAt > 0 || a.date != null -> when (val d = if (a.nextAt > 0) localDate(a.nextAt, zone) else LocalDate.fromEpochDays(a.date!!.toInt())) {
            today -> tx("clock_today")
            LocalDate.fromEpochDays(today.toEpochDays().toInt() + 1) -> tx("clock_tomorrow")
            else -> dateText(d)
        }
        else -> tx("clock_once")
    }
}

internal fun shortDate(day: Long): String = dateText(LocalDate.fromEpochDays(day.toInt()), short = true)
