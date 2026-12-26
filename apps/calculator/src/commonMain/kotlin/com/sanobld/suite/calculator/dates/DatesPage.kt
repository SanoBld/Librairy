package com.sanobld.suite.calculator.dates

import com.sanobld.suite.calculator.ui.JournalType
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.KeyboardTab
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.calculator.ui.KeyRole
import com.sanobld.suite.calculator.ui.PadKey
import com.sanobld.suite.calculator.ui.Rows
import com.sanobld.suite.calculator.ui.labelSize
import com.sanobld.suite.calculator.ui.writeDate
import com.sanobld.suite.core.L
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3ButtonGroup
import com.sanobld.suite.ui.components.M3DatePickerDialog
import com.sanobld.suite.ui.components.PageScaffold
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number

private val FIELD_NAMES = listOf("calculator_years", "calculator_months", "calculator_weeks", "calculator_days")

/** "ven. 25 décembre 2026", in the order of the language. */
internal fun longDate(day: LocalDate): String {
    val week = L.weekdaysShort.getOrElse(day.dayOfWeek.isoDayNumber - 1) { "" }
    if (LocaleManager.code.value in listOf("zh", "ja")) return "${writeDate(day)} ($week)"
    val month = tx("yr_months_full").split(",").getOrElse(day.month.number - 1) { "${day.month.number}" }
    return "$week ${day.day} $month ${day.year}"
}

@Composable
fun DatesPage(nav: NavController) = JournalType { DatesPageScreen(nav) }

/** Time between two days, or the day reached by adding or taking away a duration. */
@Composable
private fun DatesPageScreen(nav: NavController) {
    val settings = SuiteContainer.instance.settings
    val state = remember(settings) { DatesState(settings) }
    val focus = remember { FocusRequester() }
    val active = LocalPageActive.current
    var held by remember { mutableStateOf(emptySet<String>()) }
    // Which day the calendar changes: 0 from, 1 to, 2 start
    var picking by remember { mutableIntStateOf(-1) }
    val typing = state.mode == MODE_SHIFT

    LaunchedEffect(active, picking) { if (active && picking < 0) focus.requestFocus() }

    PageScaffold(tx("calculator_dates"), onBack = { nav.pop() }) { pad ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyUp) held = emptySet()
                    if (event.type != KeyEventType.KeyDown || !typing) return@onKeyEvent false
                    val id = typed(state, event) ?: return@onKeyEvent false
                    held = setOf(id)
                    true
                }
                .focusRequester(focus)
                .focusable(),
        ) {
            val width = maxWidth
            val wide = width >= 600.dp && width > maxHeight
            val padHeight = min(maxHeight * (if (wide) 0.9f else if (maxHeight < 560.dp) 0.36f else 0.42f), 380.dp)
            val tabs: @Composable () -> Unit = {
                M3ButtonGroup(listOf(MODE_GAP to tx("calculator_date_gap"), MODE_SHIFT to tx("calculator_date_shift")), state.mode, state::choose)
            }
            val keys: @Composable (Modifier) -> Unit = { m ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Rows(dateKeys(state), held, labelSize((padHeight - 24.dp) / 4, 0.4f), 8.dp, m.height(padHeight))
                }
            }
            val content: @Composable ColumnScope.() -> Unit = {
                if (typing) ShiftContent(state, onPick = { picking = 2 }) else GapContent(state, onPick = { picking = it })
            }
            Column(Modifier.fillMaxSize().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                tabs()
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Column(
                        Modifier.weight(1f, fill = false).widthIn(max = 640.dp).fillMaxWidth()
                            .verticalScroll(rememberScrollState()).padding(16.dp),
                        Arrangement.spacedBy(8.dp),
                        content = content,
                    )
                    if (wide && typing) keys(Modifier.width(min(width * 0.45f, 440.dp)).align(Alignment.CenterVertically).padding(end = 16.dp))
                }
                if (!wide && typing) keys(Modifier.padding(bottom = 16.dp).width(min(width - 32.dp, 640.dp)))
            }
        }
    }

    if (picking >= 0) {
        val which = picking
        M3DatePickerDialog(
            initial = when (which) { 0 -> state.from; 1 -> state.to; else -> state.start },
            first = FIRST_DAY,
            last = LAST_DAY,
            onDismiss = { picking = -1 },
            onPick = { day ->
                when (which) { 0 -> state.from = day; 1 -> state.to = day; else -> state.start = day }
                picking = -1
            },
            title = tx(when (which) { 0 -> "calculator_date_from"; 1 -> "calculator_date_to"; else -> "calculator_date_start" }),
        )
    }
}

private fun dateKeys(state: DatesState): List<List<PadKey>> {
    fun digit(d: String) = PadKey(d, d, KeyRole.Digit) { state.type(d) }
    return listOf(
        listOf(digit("7"), digit("8"), digit("9"), PadKey("back", "", KeyRole.Operator, "calculator_k_back", repeats = true, icon = Icons.AutoMirrored.Outlined.Backspace) { state.backspace() }),
        listOf(digit("4"), digit("5"), digit("6"), PadKey("clear", "AC", KeyRole.Action, "calculator_k_clear") { state.clear() }),
        listOf(digit("1"), digit("2"), digit("3"), PadKey("next", "", KeyRole.Equals, "calculator_date_next", icon = Icons.Rounded.KeyboardTab) { state.next() }),
        listOf(digit("0"), digit("00")),
    )
}

private fun typed(state: DatesState, event: KeyEvent): String? {
    when (event.key) {
        Key.Backspace -> return "back".also { state.backspace() }
        Key.Delete -> return "clear".also { state.clear() }
        Key.Enter, Key.NumPadEnter -> return "next".also { state.next() }
    }
    val c = event.utf16CodePoint.takeIf { it in 33..127 }?.toChar()
    return if (c != null && c in '0'..'9') c.toString().also { state.type(it) } else null
}

@Composable
private fun GapContent(state: DatesState, onPick: (Int) -> Unit) {
    val gap = gap(state.from, state.to)
    DayCard(tx("calculator_date_from"), state.from, state.today) { onPick(0) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.m3Clickable(onClick = state::swap, shape = CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .heightIn(min = 40.dp).width(64.dp)
                .semantics { contentDescription = tx("calculator_swap") },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.SwapVert, null, tint = MaterialTheme.colorScheme.onSecondaryContainer) }
    }
    DayCard(tx("calculator_date_to"), state.to, state.today) { onPick(1) }
    Panel {
        Row(Modifier.fillMaxWidth()) {
            Figure(tx("calculator_years"), gap.years, Modifier.weight(1f))
            Figure(tx("calculator_months"), gap.months, Modifier.weight(1f))
            Figure(tx("calculator_days"), gap.days, Modifier.weight(1f))
        }
    }
    Panel {
        Line(tx("calculator_date_total"), "${gap.totalDays}")
        Line(tx("calculator_date_weeks_days"), "${gap.weeks} + ${gap.restDays}")
        Line(tx("calculator_date_workdays"), "${gap.workdays}")
    }
}

@Composable
private fun ColumnScope.ShiftContent(state: DatesState, onPick: () -> Unit) {
    DayCard(tx("calculator_date_start"), state.start, state.today, onPick)
    M3ButtonGroup(
        listOf(false to tx("calculator_date_add"), true to tx("calculator_date_subtract")),
        state.back, state::direction, padding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    )
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        for (i in 0 until FIELDS) Field(tx(FIELD_NAMES[i]), state.amounts[i], i == state.field, Modifier.weight(1f)) { state.select(i) }
    }
    val result = state.result
    Panel {
        Text(tx("calculator_date_result"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Rolling(result?.let(::longDate) ?: "\u2013") { text ->
            Text(text, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** A new value takes the place of the old one: it rises in Material You, it only fades in Nothing. */
@Composable
private fun <T> Rolling(value: T, content: @Composable (T) -> Unit) {
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val reduced = LocalReducedMotion.current
    val fade = M3Motion.effectsDefault<Float>()
    val move = M3Motion.spatialDefault<androidx.compose.ui.unit.IntOffset>()
    AnimatedContent(
        value,
        transitionSpec = {
            when {
                reduced -> EnterTransition.None togetherWith ExitTransition.None
                nothing -> fadeIn(fade) togetherWith fadeOut(fade)
                else -> (slideInVertically(move) { it / 2 } + fadeIn(fade)) togetherWith (slideOutVertically(move) { -it / 2 } + fadeOut(fade))
            }
        },
        label = "rolling",
    ) { content(it) }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        Modifier.fillMaxWidth()
            .background(if (nothing) scheme.surfaceContainer else scheme.surfaceContainerHigh, shape)
            .then(if (nothing) Modifier.border(1.dp, scheme.outlineVariant, shape) else Modifier)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun DayCard(title: String, day: LocalDate, today: LocalDate, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val shape = MaterialTheme.shapes.extraLarge
    val ink = if (nothing) scheme.onSurface else scheme.onPrimaryContainer
    Row(
        Modifier.fillMaxWidth()
            .m3Clickable(onClick = onClick, shape = shape)
            .background(if (nothing) scheme.surfaceContainer else scheme.primaryContainer)
            .then(if (nothing) Modifier.border(1.dp, scheme.outlineVariant, shape) else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (day == today) "$title · ${tx("calculator_today")}" else title, style = MaterialTheme.typography.labelLarge, color = ink.copy(alpha = 0.75f))
            Text(longDate(day), style = MaterialTheme.typography.titleLarge, color = ink)
        }
        Icon(Icons.Rounded.CalendarMonth, null, tint = ink)
    }
}

@Composable
private fun Figure(name: String, value: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Rolling(value) { Text("$it", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary) }
        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Line(name: String, value: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Field(name: String, value: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val spec = if (LocalReducedMotion.current) snap() else M3Motion.effectsDefault<androidx.compose.ui.graphics.Color>()
    val fill by animateColorAsState(if (on && !nothing) scheme.primaryContainer else scheme.surfaceContainer, spec, label = "fieldFill")
    val edge by animateColorAsState(if (!nothing) fill else if (on) scheme.onSurface else scheme.outlineVariant, spec, label = "fieldEdge")
    val shape = MaterialTheme.shapes.large
    Column(
        modifier
            .m3Clickable(onClick = onClick, shape = shape)
            .background(fill)
            .border(1.dp, edge, shape)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .semantics {
                selected = on
                contentDescription = "$name $value"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$value", style = MaterialTheme.typography.headlineSmall, color = if (on && !nothing) scheme.onPrimaryContainer else scheme.onSurface, maxLines = 1)
        Text(name, style = MaterialTheme.typography.labelSmall, color = if (on && !nothing) scheme.onPrimaryContainer else scheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
