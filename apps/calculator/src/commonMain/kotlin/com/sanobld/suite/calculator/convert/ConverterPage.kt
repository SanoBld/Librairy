package com.sanobld.suite.calculator.convert

import com.sanobld.suite.calculator.ui.JournalType
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.calculator.CalculatorPrefs
import com.sanobld.suite.calculator.math.MINUS
import com.sanobld.suite.calculator.math.NumberStyle
import com.sanobld.suite.calculator.math.format
import com.sanobld.suite.calculator.rememberNumberStyle
import com.sanobld.suite.calculator.ui.KeyRole
import com.sanobld.suite.calculator.ui.PadKey
import com.sanobld.suite.calculator.ui.Rows
import com.sanobld.suite.calculator.ui.labelSize
import com.sanobld.suite.calculator.ui.writeDate
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.M3ButtonGroup
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.M3SearchField
import com.sanobld.suite.ui.components.M3SegmentTile
import com.sanobld.suite.ui.components.PageScaffold
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalNothingFonts
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

private fun unitName(unit: MeasureUnit, category: UnitCategory): String =
    if (category.id == CURRENCY) (currencyName(unit.id, LocaleManager.code.value) ?: unit.id).replaceFirstChar { it.uppercaseChar() } else tx("calculator_u_${unit.id}")

@Composable
fun ConverterPage(nav: NavController) = JournalType { ConverterPageScreen(nav) }

/** Units and currencies: two amounts, each with its unit. Typing on one side changes the other. */
@Composable
private fun ConverterPageScreen(nav: NavController) {
    val settings = SuiteContainer.instance.settings
    val state = remember(settings) { ConverterState(settings) }
    val style = rememberNumberStyle()
    val digits by settings.collectAsState(CalculatorPrefs.digits)
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val active = LocalPageActive.current
    var held by remember { mutableStateOf(emptySet<String>()) }
    var picking by remember { mutableIntStateOf(-1) }
    val currency = state.category.id == CURRENCY

    LaunchedEffect(currency) { if (currency) state.loadRates() }
    LaunchedEffect(active, picking) { if (active && picking < 0) focus.requestFocus() }

    PageScaffold(tx("calculator_converter"), onBack = { nav.pop() }) { pad ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyUp) held = emptySet()
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val id = typed(state, event) ?: return@onKeyEvent false
                    held = setOf(id)
                    true
                }
                .focusRequester(focus)
                .focusable(),
        ) {
            val wide = maxWidth >= 600.dp
            val short = maxHeight < 420.dp
            val padWidth = min(maxWidth - 32.dp, 640.dp)
            val padHeight = min(maxHeight * (if (short) 0.55f else 0.48f), (padWidth - 24.dp) / 4 * 0.92f * 4 + 24.dp)
            Column(Modifier.fillMaxSize().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                M3ButtonGroup(state.categories.map { it to tx("calculator_c_$it") }, state.category.id, state::choose)
                Cards(state, style, digits, side = wide, modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 12.dp)) { picking = it }
                if (currency) RatesLine(state) { scope.launch { state.loadRates(force = true) } }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Rows(
                        converterKeys(state, style), held, labelSize((padHeight - 24.dp) / 4, 0.4f), 8.dp,
                        Modifier.padding(bottom = 16.dp).width(padWidth).height(padHeight),
                    )
                }
            }
        }
    }
    if (picking >= 0) UnitSheet(state, picking) { picking = -1 }
}

private fun converterKeys(state: ConverterState, style: NumberStyle): List<List<PadKey>> {
    fun digit(d: String) = PadKey(d, d, KeyRole.Digit) { state.type(d) }
    return listOf(
        listOf(digit("7"), digit("8"), digit("9"), PadKey("back", "", KeyRole.Operator, "calculator_k_back", repeats = true, icon = Icons.AutoMirrored.Outlined.Backspace) { state.backspace() }),
        listOf(digit("4"), digit("5"), digit("6"), PadKey("clear", "AC", KeyRole.Action, "calculator_k_clear") { state.clear() }),
        listOf(
            digit("1"), digit("2"), digit("3"),
            if (state.canBeNegative) PadKey("-", "+/$MINUS", KeyRole.Operator, "calculator_k_negate") { state.negate() }
            else PadKey("000", "000", KeyRole.Operator) { state.type("000") },
        ),
        listOf(
            digit("0"), digit("00"),
            PadKey(".", style.decimal.toString(), KeyRole.Digit, "calculator_k_decimal") { state.type(".") },
            PadKey("swap", "", KeyRole.Equals, "calculator_swap", icon = Icons.Rounded.SwapVert) { state.swap() },
        ),
    )
}

/** Does what a key of the keyboard means, and gives the pad key to light up. */
private fun typed(state: ConverterState, event: KeyEvent): String? {
    when (event.key) {
        Key.Backspace -> return "back".also { state.backspace() }
        Key.Delete -> return "clear".also { state.clear() }
        Key.Tab -> return null
    }
    return when (val c = event.utf16CodePoint.takeIf { it in 33..127 }?.toChar()) {
        in '0'..'9' -> c.toString().also { state.type(it) }
        '.', ',' -> ".".also { state.type(".") }
        '-' -> if (state.canBeNegative) "-".also { state.negate() } else null
        else -> null
    }
}

@Composable
private fun Cards(state: ConverterState, style: NumberStyle, digits: Int, side: Boolean, modifier: Modifier, onPick: (Int) -> Unit) {
    val texts = List(2) { i ->
        if (i == state.active) typedText(state.amount, style) else state.converted?.format(digits, style) ?: "\u2013"
    }
    // The amount of the side that is not typed, ready to be typed on: no separators, a plain point
    val raw = state.converted?.format(digits, NumberStyle('_', '.'))?.replace("_", "")?.replace(MINUS, '-').orEmpty()
    val card: @Composable (Int, Modifier) -> Unit = { i, m ->
        AmountCard(state.units[i], state.category, texts[i], i == state.active, m, onPick = { onPick(i) }, onActivate = { state.activate(i, raw) })
    }
    if (side) Row(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        card(0, Modifier.weight(1f).fillMaxHeight())
        card(1, Modifier.weight(1f).fillMaxHeight())
    } else Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        card(0, Modifier.weight(1f).fillMaxWidth())
        card(1, Modifier.weight(1f).fillMaxWidth())
    }
}

/** What is typed, with its groups of three but every digit kept: "1 234,50". */
private fun typedText(amount: String, style: NumberStyle): String {
    val whole = amount.removePrefix("-").substringBefore('.')
    val s = buildString {
        if (amount.startsWith('-')) append(MINUS)
        whole.forEachIndexed { i, c ->
            if (i > 0 && style.startsGroup(whole.length - i)) append(style.group)
            append(c)
        }
        if ('.' in amount) append(style.decimal).append(amount.substringAfter('.'))
    }
    return s
}

@Composable
private fun AmountCard(unit: MeasureUnit, category: UnitCategory, text: String, active: Boolean, modifier: Modifier, onPick: () -> Unit, onActivate: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val reduced = LocalReducedMotion.current
    val shape = MaterialTheme.shapes.extraLarge
    val fill by animateColorAsState(
        if (nothing) scheme.surfaceContainer else if (active) scheme.primaryContainer else scheme.surfaceContainerHigh,
        if (reduced) snap() else M3Motion.effectsDefault(), label = "cardFill",
    )
    val ink by animateColorAsState(
        if (nothing) scheme.onSurface else if (active) scheme.onPrimaryContainer else scheme.onSurface,
        if (reduced) snap() else M3Motion.effectsDefault(), label = "cardInk",
    )
    val edge by animateColorAsState(
        if (!nothing) androidx.compose.ui.graphics.Color.Transparent else if (active) scheme.onSurface else scheme.outlineVariant,
        if (reduced) snap() else M3Motion.effectsDefault(), label = "cardEdge",
    )
    Column(
        modifier
            .m3Clickable(onClick = onActivate, onLongClick = { M3Overlay.copy(text, tx("calculator_copied")) }, shape = shape, bounce = !active)
            .background(fill)
            .border(1.dp, edge, shape)
            .semantics { selected = active }
            .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Row(
            Modifier.m3Clickable(onClick = onPick, shape = CircleShape).heightIn(min = 40.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(unitName(unit, category), Modifier.weight(1f, fill = false), color = ink, style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Rounded.UnfoldMore, null, Modifier.size(18.dp), tint = ink)
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                val symbol = unit.symbolIn(LocaleManager.code.value)
                val room = maxWidth - fitSize(symbol, type.titleMedium, 20.dp)
                val top = min(maxHeight * 0.7f, 52.dp)
                val mono = type.headlineLarge.copy(fontFamily = LocalNothingFonts.current.mono, letterSpacing = 0.sp)
                val large = fitSize(text, type.displayMedium, room, top)
                // Nothing: one block of dots on the screen, the result, and only while the dots are big enough to read
                val plain = nothing && (active || large < 32.dp)
                val look = if (plain) mono else type.displayMedium
                val size = if (plain) fitSize(text, mono, room, top) else large
                val sp = with(LocalDensity.current) { size.toSp() }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text, Modifier.alignByBaseline(), color = ink, style = look.copy(fontSize = sp, lineHeight = sp * 1.15f), maxLines = 1, softWrap = false)
                    Text(symbol, Modifier.alignByBaseline(), color = ink.copy(alpha = 0.7f), style = type.titleMedium, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Width of [text] at [size]. */
@Composable
private fun fitSize(text: String, look: androidx.compose.ui.text.TextStyle, extra: Dp): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val density = LocalDensity.current
    return remember(text, look, density) { with(density) { measurer.measure(text, look, maxLines = 1, softWrap = false).size.width.toDp() } } + extra
}

/** The biggest size up to [max] at which [text] holds in [width]. */
@Composable
private fun fitSize(text: String, look: androidx.compose.ui.text.TextStyle, width: Dp, max: Dp): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val density = LocalDensity.current
    val at100 = remember(text, look, density) {
        with(density) { measurer.measure(text, look.copy(fontSize = 100.dp.toSp()), maxLines = 1, softWrap = false).size.width.toDp() }
    }
    return if (at100.value <= 0f) max else (100.dp * (width / at100)).coerceIn(12.dp, max.coerceAtLeast(12.dp))
}

/** The day of the rates, where they come from, and a button to ask for new ones. */
@Composable
private fun RatesLine(state: ConverterState, onRefresh: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val date = state.rates.date(state.units[0].id, state.units[1].id)?.let { d -> LocalDate.parse(d).let(::writeDate) }
    val turn by animateFloatAsState(if (state.loading) 360f else 0f, if (LocalReducedMotion.current) snap() else M3Motion.spatialSlow(), label = "refresh")
    val text = when {
        state.loading -> tx("calculator_rates_loading")
        state.failed && date != null -> tx("calculator_rates_old", mapOf("date" to date))
        state.failed || date == null -> tx("calculator_rates_none")
        else -> tx("calculator_rates_date", mapOf("date" to date, "source" to RatesSource.NAME))
    }
    val buzz = rememberHaptics()
    Row(
        Modifier
            .m3Clickable(onClick = {
                buzz(M3Haptic.Light)
                onRefresh()
            }, shape = CircleShape, enabled = !state.loading)
            .heightIn(min = 40.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Refresh, tx("calculator_rates_refresh"), Modifier.size(18.dp).graphicsLayer { rotationZ = turn }, tint = scheme.onSurfaceVariant)
        Text(text, color = if (state.failed) scheme.error else scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    Spacer(Modifier.height(8.dp))
}

/** Every unit of the category. Currencies are many: they get a search field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitSheet(state: ConverterState, side: Int, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val category = state.category
    val language = LocaleManager.code.value
    var query by remember { mutableStateOf("") }
    val named = remember(category, language) { category.units.map { it to unitName(it, category) } }
    val shown = named.filter { (u, name) -> query.isBlank() || name.contains(query.trim(), ignoreCase = true) || u.symbol.contains(query.trim(), ignoreCase = true) }
    val current = state.units[side].id
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = scheme.surfaceContainerLow) {
        Text(tx("calculator_c_${category.id}"), Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), style = type.titleLarge)
        if (category.units.size > 20) M3SearchField(tx("calculator_search"), { query = it })
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            itemsIndexed(shown, key = { _, it -> it.first.id }) { i, (unit, name) ->
                val on = unit.id == current
                M3SegmentTile(i, shown.size, selected = on) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .m3Clickable(onClick = {
                                state.pick(side, unit.id)
                                onDismiss()
                            }, bounce = false)
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .semantics { selected = on },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(name, Modifier.weight(1f), style = type.bodyLarge)
                        Text(unit.symbolIn(language), style = type.bodyMedium, color = scheme.onSurfaceVariant)
                        if (on) Icon(Icons.Rounded.Check, null, tint = scheme.primary)
                    }
                }
            }
        }
    }
}
