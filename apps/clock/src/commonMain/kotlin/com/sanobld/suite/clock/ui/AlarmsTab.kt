package com.sanobld.suite.clock.ui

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

@Composable
fun AlarmsTab() {
    FollowTabRequests()
    val nav = currentNav()
    val data by ClockEngine.data.collectAsState()
    var picking by rememberSaveable { mutableStateOf(false) }
    TabPage(tx("clock_tab_alarms")) {
        Box(Modifier.fillMaxSize()) {
            val list = data.alarms.sortedWith(compareBy({ it.hour * 60 + it.minute }, { it.id }))
            if (list.isEmpty()) {
                EmptyState(Icons.Rounded.Alarm, tx("clock_no_alarm"), tx("clock_no_alarm_text"), Modifier.padding(bottom = 80.dp))
            } else {
                LazyVerticalGrid(
                    GridCells.Adaptive(330.dp),
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, LocalBottomBarSpace.current + 116.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "next", span = { GridItemSpan(maxLineSpan) }) { NextAlarmLine() }
                    item(key = "access", span = { GridItemSpan(maxLineSpan) }) { AlarmNotices() }
                    items(list, key = { it.id }) { a ->
                        AlarmCard(a, Modifier.animateItem()) { nav.push("alarm:${a.id}") { AlarmPage(it, a.id) } }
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
            announce(ClockEngine.newAlarm(h, m))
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

@Composable
private fun AlarmCard(alarm: Alarm, modifier: Modifier, onOpen: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val dots = nothing
    val on = alarm.enabled || alarm.snoozedUntil > 0
    val color by animateColorAsState(if (on && !dots) s.primaryContainer else s.surfaceContainer, M3Motion.effectsDefault(), label = "card")
    val ink by animateColorAsState(if (!on) s.onSurfaceVariant else if (dots) s.onSurface else s.onPrimaryContainer, M3Motion.effectsDefault(), label = "ink")
    M3MorphSurface(
        // On: rounder, as if it stood out
        rest = M3Corners.all(if (dots) 24.dp else if (on) 36.dp else 20.dp),
        pressed = M3Corners.all(if (dots) 24.dp else 16.dp),
        color = color,
        pressedScale = 0.98f,
        padding = PaddingValues(start = 22.dp, top = 16.dp, end = 18.dp, bottom = 16.dp),
        contentAlignment = Alignment.CenterStart,
        modifier = modifier.fillMaxWidth().heightIn(min = 124.dp),
        onClick = onOpen,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val name = if (alarm.id == WAKE_ALARM_ID) alarm.label.ifEmpty { tx("clock_wake") } else alarm.label
                if (name.isNotEmpty()) Text(name, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TimeLabel(alarm.hour, alarm.minute, MaterialTheme.typography.displayMedium.copy(fontWeight = if (on || dots) MaterialTheme.typography.displayMedium.fontWeight else FontWeight.Normal), color = ink)
                Text(alarmDays(alarm), style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = if (on) 0.85f else 1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            ExpressiveSwitch(
                checked = on,
                onCheckedChange = { v -> ClockEngine.toggleAlarm(alarm.id, v)?.let { if (v) announce(it) } },
                modifier = Modifier.semantics { contentDescription = timeText(alarm.hour, alarm.minute) },
            )
        }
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
