@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.sanobld.suite.maps.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.L
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.maps.Reminder
import com.sanobld.suite.maps.canRemind
import com.sanobld.suite.maps.data.Backend
import com.sanobld.suite.maps.data.Fuel
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.StopPoint
import com.sanobld.suite.maps.data.TripPlan
import com.sanobld.suite.maps.data.distance
import com.sanobld.suite.maps.data.power
import com.sanobld.suite.maps.data.readPlans
import com.sanobld.suite.maps.data.savePlans
import com.sanobld.suite.maps.data.stopPoints
import com.sanobld.suite.maps.data.usualRange
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.map.icon
import com.sanobld.suite.maps.rememberNotifyAsk
import com.sanobld.suite.maps.setReminders
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3DatePickerDialog
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.theme.m3Clickable
import com.sanobld.suite.ui.settings.rememberIs24Hours
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** The reminders that go with the saved trips. */
internal fun remindersOf(plans: List<TripPlan>): List<Reminder> = plans.filter { it.remind }.mapNotNull { p ->
    val at = runCatching { LocalDateTime.parse("${p.date}T${p.time}").toInstant(TimeZone.currentSystemDefault()) }.getOrNull() ?: return@mapNotNull null
    Reminder(p.id, at.toEpochMilliseconds(), p.name, tx("maps_plan_due", mapOf("p" to p.to.name)))
}

private fun SettingsStore.keepPlans(plans: List<TripPlan>) {
    savePlans(plans)
    setReminders(remindersOf(plans))
}

/** Under a route shown: keep it for later, with its day and hour. */
@Composable
internal fun SavePlan(settings: SettingsStore, to: Poi, from: Poi?, via: List<Poi>, travel: String) {
    var open by remember { mutableStateOf(false) }
    var saved by remember(to, via) { mutableStateOf(false) }
    M3LabelButton(
        tx(if (saved) "maps_plan_saved" else "maps_plan_save"), { open = true }, Modifier.padding(top = 8.dp),
        icon = Icons.Rounded.BookmarkAdd, kind = M3ButtonKind.Tonal, expand = true,
    )
    if (!open) return
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    var name by remember { mutableStateOf(to.name) }
    var date by remember { mutableStateOf(today.plus(1, DateTimeUnit.DAY)) }
    val time = rememberTimePickerState(initialHour = 8, initialMinute = 0, is24Hour = rememberIs24Hours())
    var remind by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf("") }
    val ask = rememberNotifyAsk { remind = it }
    val hour = "${time.hour}".padStart(2, '0') + ":" + "${time.minute}".padStart(2, '0')
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(tx("maps_plan_save")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(tx("maps_plan_name")) }, singleLine = true)
                M3LabelButton(date.toString(), { picking = "date" }, icon = Icons.Rounded.Event, kind = M3ButtonKind.Tonal, expand = true)
                M3LabelButton(hour, { picking = "time" }, icon = Icons.Rounded.Schedule, kind = M3ButtonKind.Tonal, expand = true)
                if (canRemind()) FilterChip(remind, { if (remind) remind = false else ask() }, { Text(tx("maps_plan_remind")) })
            }
        },
        confirmButton = {
            M3LabelButton(tx("maps_plan_keep"), {
                val plan = TripPlan(Clock.System.now().toEpochMilliseconds(), name.ifBlank { to.name }, date.toString(), hour, to, from, via, travel, remind)
                settings.keepPlans(readPlans(settings.get(MapsPrefs.plans)) + plan)
                open = false
                saved = true
            })
        },
        dismissButton = { M3LabelButton(L.commonCancel, { open = false }, kind = M3ButtonKind.Tonal) },
    )
    if (picking == "date") M3DatePickerDialog(date, today, LocalDate(today.year + 3, 12, 31), { picking = "" }, { date = it; picking = "" })
    if (picking == "time") AlertDialog(
        onDismissRequest = { picking = "" },
        text = { TimePicker(time) },
        confirmButton = { M3LabelButton(tx("maps_plan_keep"), { picking = "" }) },
    )
}

/** The saved trips, on the first panel: touch one to see its way. */
@Composable
internal fun PlanList(settings: SettingsStore, onOpen: (TripPlan) -> Unit) {
    val on by settings.collectAsState(MapsPrefs.trips)
    val lines by settings.collectAsState(MapsPrefs.plans)
    if (!on) return
    val plans = remember(lines) { readPlans(lines) }
    // The alarms of the phone are set again from what is kept, after a restore or an update
    LaunchedEffect(lines) { setReminders(remindersOf(plans)) }
    if (plans.isEmpty()) return
    Heading(tx("maps_plans"))
    Group {
        for (p in plans) Row(
            Modifier.fillMaxWidth().m3Clickable({ onOpen(p) }, shape = RoundedCornerShape(14.dp), bounce = false).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Event, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${p.date} · ${p.time} · ${p.to.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RoundButton(Icons.Rounded.Close, tx("maps_plan_remove")) { settings.keepPlans(plans.filter { it.id != p.id }) }
        }
    }
}

/** On a long trip: where to fill up or charge and where to rest, each with places to add to the way. */
@Composable
internal fun LongStops(settings: SettingsStore, backend: Backend, route: Route, units: String, onAdd: (Poi) -> Unit) {
    val on by settings.collectAsState(MapsPrefs.longStops)
    if (!on) return
    val energy by settings.collectAsState(MapsPrefs.energy)
    val range by settings.collectAsState(MapsPrefs.range)
    val fuel by settings.collectAsState(MapsPrefs.fuel)
    val electric = energy == "electric"
    val points = remember(route, range, electric) { stopPoints(route, range.toIntOrNull() ?: usualRange(electric), electric) }
    if (points.isEmpty()) return
    var open by remember(route) { mutableStateOf(false) }
    M3LabelButton(tx("maps_stops_find", mapOf("n" to "${points.size}")), { open = !open }, Modifier.padding(top = 8.dp), icon = points.first().kind.icon(), kind = M3ButtonKind.Tonal, expand = true)
    if (!open) return
    for (point in points) StopChoices(backend, point, Fuel.of(fuel), units, onAdd)
}

@Composable
private fun StopChoices(backend: Backend, stop: StopPoint, fuel: Fuel, units: String, onAdd: (Poi) -> Unit) {
    var places by remember(stop) { mutableStateOf<List<Poi>?>(null) }
    LaunchedEffect(stop) {
        places = try {
            backend.nearby(stop.kind, stop.point, fuel)
                // On a long trip the fast chargers come first
                .sortedByDescending { power(it) >= 50 }.take(3)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }
    Heading(tx("maps_stops_at", mapOf("k" to tx("maps_kind_${stop.kind.key}"), "d" to distanceText(stop.metres, units))))
    val found = places
    when {
        found == null -> LoadingIndicator()
        found.isEmpty() -> Text(tx("maps_stops_none"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else -> Group {
            for (p in found) PlaceRow(p, stop.kind.icon(), distance(stop.point, p.point), units) { onAdd(p) }
        }
    }
}
