package com.sanobld.suite.calculator.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.SnackbarResult
import com.sanobld.suite.ui.components.SwipeAction
import com.sanobld.suite.ui.components.SwipeRow
import com.sanobld.suite.ui.theme.showApp
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.calculator.CalculatorPrefs
import com.sanobld.suite.calculator.CalculatorState
import com.sanobld.suite.calculator.HistoryEntry
import com.sanobld.suite.calculator.math.Num
import com.sanobld.suite.calculator.math.NumberStyle
import com.sanobld.suite.calculator.math.format
import com.sanobld.suite.calculator.math.render
import com.sanobld.suite.calculator.math.restoreTokens
import com.sanobld.suite.core.L
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.M3BubbleMenu
import com.sanobld.suite.ui.components.M3DialogButtons
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.theme.AppTooltip
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalNothingFonts
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import com.sanobld.suite.calculator.region.deviceRegion
import com.sanobld.suite.calculator.region.writeShortDate
import kotlin.time.Instant

private fun dayOf(time: Long): LocalDate = Instant.fromEpochMilliseconds(time).toLocalDateTime(TimeZone.currentSystemDefault()).date

/** "Today", "Yesterday", then the date the way the language writes it. */
private fun dayName(day: LocalDate): String {
    val days = dayOf(Clock.System.now().toEpochMilliseconds()).toEpochDays() - day.toEpochDays()
    if (days == 0L) return tx("calculator_today")
    if (days == 1L) return tx("calculator_yesterday")
    return writeDate(day)
}

fun writeDate(day: LocalDate): String = writeShortDate(deviceRegion().datePattern, day.year, day.month.number, day.day)

/**
 * The old calculations, newest at the bottom next to the keys. A tap on the calculation opens it again, a tap
 * on the result adds it to the current one.
 */
@Composable
fun HistoryPanel(state: CalculatorState, style: NumberStyle, onPicked: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var asking by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 24.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tx("calculator_history"), Modifier.weight(1f).semantics { heading() }, style = type.titleLarge, color = scheme.onSurface)
            if (state.history.isNotEmpty()) AppTooltip(tx("calculator_history_clear")) {
                IconButton(onClick = { asking = true }) { Icon(Icons.Rounded.DeleteSweep, tx("calculator_history_clear")) }
            }
        }
        if (state.history.isEmpty()) {
            Box(Modifier.weight(1f)) { EmptyState(Icons.Rounded.History, tx("calculator_history_empty"), tx("calculator_history_empty_s")) }
        } else {
            val days = remember(state.history) { state.history.groupBy { dayOf(it.time) }.toList() }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true, contentPadding = PaddingValues(vertical = 8.dp)) {
                for ((day, entries) in days) {
                    items(entries, key = { "${it.time} ${it.sum}" }) { entry ->
                        // Swiped to either side, a line goes away, with a way back
                        val delete = SwipeAction(Icons.Rounded.Delete, scheme.errorContainer, scheme.onErrorContainer, leaves = true) { delete(state, entry) }
                        SwipeRow(delete, delete, Modifier.animateItem()) { Entry(entry, state, style, onPicked) }
                    }
                    item(key = day.toString()) {
                        Text(
                            dayName(day),
                            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
                            style = type.labelMedium, color = scheme.primary,
                        )
                    }
                }
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(tx("calculator_history_clear")) },
        text = { Text(tx("calculator_history_clear_s")) },
        confirmButton = {
            M3DialogButtons(
                L.commonCancel, { asking = false }, tx("calculator_delete"),
                {
                    asking = false
                    state.clearHistory()
                },
                destructive = true,
            )
        },
    )
}

private fun delete(state: CalculatorState, entry: HistoryEntry) {
    val restore = state.deleteEntry(entry)
    val text = tx("calculator_history_deleted")
    val undo = tx("calculator_undo")
    SuiteContainer.instanceOrNull?.appScope?.launch {
        if (M3Overlay.snackbar.showApp(text, undo) == SnackbarResult.ActionPerformed) restore()
    }
}

@Composable
private fun Entry(entry: HistoryEntry, state: CalculatorState, style: NumberStyle, onPicked: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val digits by SuiteContainer.instance.settings.collectAsState(CalculatorPrefs.digits)
    val mono = LocalNothingFonts.current.mono
    val sum = remember(entry, style) { render(restoreTokens(entry.sum), style).text }
    val result = remember(entry, style, digits) { Num.restore(entry.result)?.format(digits, style).orEmpty() }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), horizontalAlignment = Alignment.End) {
        Text(
            sum,
            Modifier
                .m3Clickable(onClick = {
                    state.reopen(entry)
                    onPicked()
                }, onLongClick = { menu = true })
                .padding(horizontal = 12.dp, vertical = 6.dp),
            style = if (nothing) type.bodyLarge.copy(fontFamily = mono) else type.bodyLarge,
            color = scheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
        Box {
            Text(
                result,
                Modifier
                    .m3Clickable(onClick = {
                        state.useResult(entry)
                        onPicked()
                    }, onLongClick = { menu = true })
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = if (nothing) type.titleLarge.copy(fontFamily = mono) else type.headlineSmall,
                color = scheme.onSurface, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            M3BubbleMenu(
                expanded = menu,
                onDismiss = { menu = false },
                options = listOf("copy", "delete"),
                selected = null,
                onSelect = { if (it == "copy") M3Overlay.copy(result, tx("calculator_copied")) else delete(state, entry) },
                label = { tx("calculator_$it") },
            )
        }
    }
}
