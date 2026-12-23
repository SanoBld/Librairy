package com.sanobld.suite.clock.ui

import com.sanobld.suite.ui.theme.showApp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockPrefs
import com.sanobld.suite.clock.ClockTime
import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.WAKE_ALARM_ID
import com.sanobld.suite.clock.model.localDate
import com.sanobld.suite.clock.sound.Sounds
import com.sanobld.suite.core.PlatformCaps
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.ExpressiveSwitch
import com.sanobld.suite.ui.components.M3BarAction
import com.sanobld.suite.ui.components.M3DatePickerDialog
import com.sanobld.suite.ui.components.M3DateRangePickerDialog
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingActionRow
import com.sanobld.suite.ui.settings.SettingSwitchRow
import com.sanobld.suite.ui.settings.SettingsPageFrame
import com.sanobld.suite.ui.settings.SettingsSection
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The settings of one alarm. Each change is kept at once: leaving the page never loses anything. */
@Composable
fun AlarmPage(nav: NavController, id: String) {
    val data by ClockEngine.data.collectAsState()
    val alarm = data.alarms.firstOrNull { it.id == id }
    // Deleted: the last state stays on screen while the page leaves
    val last = remember { arrayOfNulls<Alarm>(1) }
    if (alarm != null) last[0] = alarm
    val a = last[0] ?: return
    var dialog by rememberSaveable { mutableStateOf("") }
    val wake = id == WAKE_ALARM_ID
    fun save(next: Alarm) = ClockEngine.saveAlarm(next)

    SettingsPageFrame(
        nav, if (wake) tx("clock_wake") else tx("clock_alarm"), actionCount = 1,
        actions = {
            M3BarAction(Icons.Rounded.Delete, tx("clock_delete"), {
                val old = a
                val bed = data.bedtime
                ClockEngine.deleteAlarm(id)
                nav.pop()
                undo(tx("clock_alarm_deleted")) { if (wake) ClockEngine.saveBedtime(bed, old) else ClockEngine.saveAlarm(old) }
            })
        },
    ) {
        val s = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).m3Clickable({ dialog = "time" }, shape = MaterialTheme.shapes.large).padding(12.dp)) {
                TimeLabel(a.hour, a.minute, MaterialTheme.typography.displayLarge, color = if (a.ringsAt > 0) s.onSurface else s.onSurfaceVariant)
            }
            ExpressiveSwitch(a.enabled || a.snoozedUntil > 0, { v -> ClockEngine.toggleAlarm(id, v)?.let { if (v) announce(it) } })
        }
        Text(alarmDays(a), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge, color = s.onSurfaceVariant)
        DayPicker(a.days, { save(a.copy(days = it, date = null, pauseFrom = null, pauseTo = null, skipUntil = 0)) }, Modifier.padding(horizontal = 4.dp))

        SettingsSection(tx("clock_when")) {
            if (a.days == 0) row {
                SettingActionRow(
                    Icons.Rounded.Event, tx("clock_date_row"), subtitle = a.date?.let { dateText(LocalDate.fromEpochDays(it.toInt())) } ?: tx("clock_date_none"),
                    onClick = { dialog = "date" },
                    trailing = a.date?.let { { ClearButton { save(a.copy(date = null)) } } },
                )
            } else {
                row {
                    SettingSwitchRow(
                        Icons.Rounded.SkipNext, tx("clock_skip"), a.skipUntil > 0,
                        if (a.enabled) ({ v -> if (v) ClockEngine.skipNext(id) else ClockEngine.unskip(id) }) else null,
                        subtitle = if (a.nextAt > 0) tx("clock_next_on", mapOf("date" to dateText(localDate(a.nextAt, ClockTime.zone())))) else null,
                    )
                }
                row {
                    SettingActionRow(
                        Icons.Rounded.BeachAccess, tx("clock_pause"),
                        subtitle = if (a.pauseFrom != null && a.pauseTo != null) tx("clock_paused_range", mapOf("from" to shortDate(a.pauseFrom), "to" to shortDate(a.pauseTo))) else tx("clock_pause_text"),
                        onClick = { dialog = "pause" },
                        trailing = if (a.pauseFrom == null) null else ({ ClearButton { save(a.copy(pauseFrom = null, pauseTo = null)) } }),
                    )
                }
            }
        }
        SettingsSection(tx("clock_how")) {
            row { SettingActionRow(Icons.AutoMirrored.Rounded.Label, tx("clock_name"), subtitle = a.label.ifEmpty { tx("clock_name_none") }, onClick = { dialog = "name" }) }
            row {
                SettingActionRow(Icons.Rounded.MusicNote, tx("clock_sound"), subtitle = soundTitle(a.sound), onClick = {
                    nav.push("sound") { n -> SoundPage(n, a.sound, allowDefault = true) { ClockEngine.data.value.alarms.firstOrNull { it.id == id }?.let { x -> save(x.copy(sound = it)) } } }
                })
            }
            if (PlatformCaps.name != "desktop") row { SettingSwitchRow(Icons.Rounded.Vibration, tx("clock_vibrate"), a.vibrate, { save(a.copy(vibrate = it)) }) }
        }
    }

    val today = localDate(ClockTime.now(), ClockTime.zone())
    val end = LocalDate(today.year + 2, 12, 31)
    when (dialog) {
        "time" -> ClockTimeDialog(tx("clock_alarm_time"), a.hour, a.minute, { dialog = "" }) { h, m ->
            dialog = ""
            announce(save(a.copy(hour = h, minute = m, enabled = true, skipUntil = 0)))
        }
        "date" -> M3DatePickerDialog(a.date?.let { LocalDate.fromEpochDays(it.toInt()) }?.takeIf { it >= today } ?: today, today, end, { dialog = "" }, {
            dialog = ""
            val dated = save(a.copy(date = it.toEpochDays().toLong(), enabled = true))
            if (dated.enabled) announce(dated) else M3Overlay.toast(tx("clock_time_passed"))
        })
        "pause" -> M3DateRangePickerDialog(today, end, { dialog = "" }, { from, to ->
            dialog = ""
            save(a.copy(pauseFrom = from.toEpochDays().toLong(), pauseTo = to.toEpochDays().toLong()))
        })
        "name" -> NameDialog(tx("clock_name"), a.label, { dialog = "" }) { dialog = ""; save(a.copy(label = it)) }
    }
}

@Composable
private fun ClearButton(onClick: () -> Unit) {
    IconButton(onClick) { Icon(Icons.Rounded.Close, tx("clock_clear"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** A message with a button that brings back what was just deleted. */
internal fun undo(message: String, restore: () -> Unit) {
    SuiteContainer.instance.appScope.launch {
        // showApp: the message replaces the one on screen instead of waiting behind it
        val answer = M3Overlay.snackbar.showApp(message, tx("clock_undo"))
        if (answer == androidx.compose.material3.SnackbarResult.ActionPerformed) restore()
    }
}

@Composable
internal fun soundTitle(id: String): String {
    val settings = SuiteContainer.instance.settings
    val imported by settings.collectAsState(ClockPrefs.sounds)
    // The list of the phone is only read for a sound of the phone
    val system = remember(id, imported) { if (id.startsWith("system:")) ClockEngine.platform.systemSounds() else emptyList() }
    return Sounds.title(id, settings, system)
}
