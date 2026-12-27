package com.sanobld.suite.calculator.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.min
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.calculator.CalculatorPrefs
import com.sanobld.suite.calculator.CalculatorState
import com.sanobld.suite.calculator.bill.BillPage
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import com.sanobld.suite.calculator.convert.ConverterPage
import com.sanobld.suite.calculator.dates.DatesPage
import com.sanobld.suite.calculator.math.MINUS
import com.sanobld.suite.calculator.math.NumberStyle
import com.sanobld.suite.calculator.math.format
import com.sanobld.suite.calculator.rememberCalculator
import com.sanobld.suite.calculator.rememberNumberStyle
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import com.sanobld.suite.ui.navigation.SettingsButton
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.theme.AppTooltip
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalNoAnimations
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val STRIP = 44.dp
private val TITLE_FROM = 448.dp
private val SCIENCE_ROW = 44.dp

/** Height of a scientific row next to a main one, when both have to give way. */
private const val SCIENCE_SHARE = 0.85f

/** Room the history needs to stay open at the side. */
private val SIDE_HISTORY_FROM = 960.dp

/** Opening of the history over the calculator: 0 closed, 1 open. A finger can hold it anywhere in between. */
private class Drawer(private val scope: kotlinx.coroutines.CoroutineScope, private val spec: () -> AnimationSpec<Float>) {
    val progress = Animatable(0f)
    var open by mutableStateOf(false)
        private set

    fun set(value: Boolean, velocity: Float = 0f) {
        open = value
        scope.launch { progress.animateTo(if (value) 1f else 0f, spec(), velocity) }
    }

    fun drag(by: Float) {
        scope.launch { progress.snapTo((progress.value + by).coerceIn(0f, 1f)) }
    }

    /** The finger is lifted: a quick move decides, else the closest side. [velocity] is in screens per second. */
    fun release(velocity: Float) = set(if (velocity > 1f) true else if (velocity < -1f) false else progress.value > 0.4f, velocity)
}

@Composable
fun CalculatorTab() = JournalType { CalculatorTabScreen() }

/** The one screen of the calculator. */
@Composable
private fun CalculatorTabScreen() {
    val state = rememberCalculator()
    val style = rememberNumberStyle()
    val nav = currentNav()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val focus = remember { FocusRequester() }
    var held by remember { mutableStateOf(emptySet<String>()) }
    val noAnims = LocalNoAnimations.current
    val spec by androidx.compose.runtime.rememberUpdatedState<AnimationSpec<Float>>(if (noAnims) snap() else M3Motion.spatialDefault())
    val drawer = remember { Drawer(scope) { spec } }
    val active = LocalPageActive.current

    // The physical keyboard goes to the calculation whenever this screen is in front
    LaunchedEffect(active) {
        if (active) focus.requestFocus() else held = emptySet()
    }
    PlatformBackHandler(active && drawer.open) { drawer.set(false) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .onKeyEvent { event ->
                if (!active) return@onKeyEvent false
                if (event.type == KeyEventType.KeyUp) {
                    // The character of a key up is not known everywhere: every light goes out
                    held = emptySet()
                    return@onKeyEvent false
                }
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val hit = keyboardAction(
                    state, event,
                    copy = { copyShown(state, style) },
                    paste = { pasteInto(state, clipboard.getText()?.text, style) },
                ) ?: return@onKeyEvent false
                if (drawer.open && hit.first == "clear") {
                    drawer.set(false)
                    return@onKeyEvent true
                }
                held = setOf(hit.first)
                hit.second()
                true
            }
            .focusRequester(focus)
            .onFocusChanged { if (!it.hasFocus) held = emptySet() }
            .focusable(),
    ) {
        val side = maxWidth >= SIDE_HISTORY_FROM && maxHeight >= 420.dp
        val short = maxHeight < 480.dp
        val actions: @Composable () -> Unit = {
            if (!side) HeaderButton(Icons.Rounded.History, tx("calculator_history")) {
                drawer.set(!drawer.open)
                focus.requestFocus()
            }
            HeaderButton(Icons.Rounded.Straighten, tx("calculator_converter")) { nav.push("converter") { ConverterPage(it) } }
            HeaderButton(Icons.Rounded.CalendarMonth, tx("calculator_dates")) { nav.push("dates") { DatesPage(it) } }
            HeaderButton(Icons.AutoMirrored.Rounded.ReceiptLong, tx("calculator_bill")) { nav.push("bill") { BillPage(it) } }
        }
        val body: @Composable () -> Unit = {
            Row(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                    val full = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val pull = Modifier.draggable(
                        rememberDraggableState { drawer.drag(it / full) },
                        Orientation.Vertical,
                        enabled = !side,
                        onDragStopped = { drawer.release(it / full) },
                    )
                    // Numbers and keys read from left to right in every language
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Calculator(state, style, held, maxWidth, maxHeight, pull, if (short) actions else null)
                    }
                    if (!side) HistoryDrawer(drawer, pull) {
                        HistoryPanel(state, style, {
                            drawer.set(false)
                            focus.requestFocus()
                        })
                    }
                }
                if (side) HistoryPanel(
                    state, style, { focus.requestFocus() },
                    Modifier
                        .padding(end = 16.dp, bottom = 16.dp)
                        .width(320.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
        }
        if (short) Box(Modifier.fillMaxSize().statusBarsPadding()) { body() }
        // The name gives its room to the buttons on a narrow phone
        else TabPage(if (maxWidth < TITLE_FROM) "" else tx("calculator_tab_calculator"), actions = { actions() }) { body() }
    }
}

private fun copyShown(state: CalculatorState, style: NumberStyle) {
    val digits = SuiteContainer.instance.settings.get(CalculatorPrefs.digits)
    val value = state.result ?: state.preview ?: return
    M3Overlay.copy(value.format(digits, style), tx("calculator_copied"))
}

@Composable
private fun HeaderButton(icon: ImageVector, text: String, onClick: () -> Unit) {
    AppTooltip(text) { IconButton(onClick = onClick) { Icon(icon, text) } }
}

/** The history slides down over the calculator, held by the finger or not. */
@Composable
private fun HistoryDrawer(drawer: Drawer, pull: Modifier, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    if (!drawer.open && drawer.progress.value == 0f) return
    val shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    Column(
        Modifier
            .fillMaxSize()
            // The spring may go past the end: the panel never leaves a gap at the top
            .graphicsLayer { translationY = -size.height * (1f - drawer.progress.value).coerceAtLeast(0f) }
            .clip(shape)
            .background(if (nothing) scheme.surfaceContainerLow else scheme.surfaceContainer)
            .then(if (nothing) Modifier.border(1.dp, scheme.outlineVariant, shape) else Modifier)
            // Nothing under the panel can be touched
            .pointerInput(Unit) {},
    ) {
        Box(Modifier.weight(1f)) { content() }
        Box(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(44.dp)
                .then(pull)
                .m3Clickable(onClick = { drawer.set(false) }, bounce = false)
                .semantics { contentDescription = tx("calculator_history_close") },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(scheme.onSurfaceVariant.copy(alpha = 0.5f)))
        }
    }
}

// ── Display and keys ─────────────────────────────────────────────────────────

@Composable
private fun Calculator(
    state: CalculatorState,
    style: NumberStyle,
    held: Set<String>,
    width: Dp,
    height: Dp,
    pull: Modifier,
    /** Set when there is no room for a title: the buttons go beside the display. */
    headerActions: (@Composable () -> Unit)?,
) {
    val settings = SuiteContainer.instance.settings
    val memoryKeys by settings.collectAsState(CalculatorPrefs.memoryKeys)
    val open by settings.collectAsState(CalculatorPrefs.scientificOpen)
    val wide = width >= 560.dp && width > height * 0.9f
    val short = headerActions != null
    val gap = if (short) 6.dp else 8.dp
    val main = mainKeys(state, style)

    if (wide) {
        val strip = memoryKeys && !short
        val padWidth = min(width - 32.dp, 1000.dp)
        val padHeight = min(height * (if (short) 0.68f else 0.66f), padWidth / 7 * 5)
        val keyHeight = (padHeight - gap * 4) / 5
        Column(Modifier.fillMaxSize().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                if (headerActions != null) Row(Modifier.padding(8.dp)) {
                    SettingsButton()
                    headerActions()
                }
                Display(state, style, Modifier.weight(1f).fillMaxHeight().then(pull))
            }
            if (strip) MemoryRow(state, style, Modifier.width(min(padWidth, 480.dp)).height(STRIP))
            val science = scienceKeys(state, wide = true)
            Row(Modifier.padding(top = 8.dp, bottom = if (short) 8.dp else 16.dp).width(padWidth).height(padHeight), Arrangement.spacedBy(gap)) {
                Rows(science, held, labelSize(keyHeight, 0.38f), gap, Modifier.weight(3f))
                Rows(main, held, labelSize(keyHeight, 0.42f), gap, Modifier.weight(4f))
            }
        }
        return
    }

    val padWidth = min(width - 32.dp, 640.dp)
    val shown by animateFloatAsState(if (open) 1f else 0f, if (LocalReducedMotion.current) snap() else M3Motion.spatialDefault(), label = "science")
    val visible by remember { derivedStateOf { shown > 0f } }
    // The keys are as high as they are wide while there is room. On a small screen the scientific ones take
    // some of the display, then every row gets lower.
    val best = (padWidth - gap * 3) / 4 * 0.92f * 5 + gap * 4
    val screen = min(height * 0.28f, 160.dp)
    val tightRow = (height - min(screen, height * 0.21f) - STRIP - 24.dp - gap * 7) / (5f + 3f * SCIENCE_SHARE)
    val scienceRow = min(SCIENCE_ROW, tightRow * SCIENCE_SHARE).coerceAtLeast(24.dp)
    val science = scienceRow * 3 + gap * 3
    val padClosed = min(best, height - screen - STRIP - 24.dp)
    val padOpen = min(padClosed, maxOf(height - screen - STRIP - 24.dp - science, tightRow * 5 + gap * 4))
    fun padHeight(part: Float): Dp = lerp(padClosed, padOpen, part)
    val keyHeight = (padHeight(if (open) 1f else 0f) - gap * 4) / 5
    Layout(
        content = {
            Display(state, style, pull)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScienceToggle(open, state.degrees) { settings.put(CalculatorPrefs.scientificOpen, !open) }
                if (memoryKeys) MemoryRow(state, style, Modifier.weight(1f))
            }
            Box(Modifier.graphicsLayer { alpha = shown.coerceIn(0f, 1f) }.clipToBounds()) {
                if (visible) Rows(scienceKeys(state, wide = false), held, min(17.dp, scienceRow * 0.45f), gap, Modifier.height(science - gap))
            }
            Rows(main, held, labelSize(keyHeight, 0.4f), gap, Modifier)
        },
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    ) { parts, box ->
        val w = padWidth.roundToPx()
        val x = (box.maxWidth - w) / 2
        val bottom = 16.dp.roundToPx()
        val pad = parts[3].measure(Constraints.fixed(w, padHeight(shown).roundToPx().coerceAtLeast(0)))
        val extraHeight = (science * shown).roundToPx().coerceAtLeast(0)
        val extra = parts[2].measure(Constraints.fixed(w, extraHeight))
        val strip = parts[1].measure(Constraints.fixed(w, STRIP.roundToPx()))
        val under = pad.height + extra.height + strip.height + bottom + 8.dp.roundToPx()
        val display = parts[0].measure(Constraints.fixed(box.maxWidth, (box.maxHeight - under).coerceAtLeast(0)))
        layout(box.maxWidth, box.maxHeight) {
            display.place(0, 0)
            var y = display.height
            strip.place(x, y)
            y += strip.height + 8.dp.roundToPx()
            extra.place(x, y)
            y += extra.height
            pad.place(x, y)
        }
    }
}

internal fun labelSize(keyHeight: Dp, share: Float): Dp = (keyHeight * share).coerceIn(14.dp, 34.dp)

@Composable
internal fun Rows(rows: List<List<PadKey>>, held: Set<String>, label: Dp, gap: Dp, modifier: Modifier) {
    Column(modifier, Arrangement.spacedBy(gap)) {
        for (r in rows) KeyRow(r, held, label, Modifier.weight(1f), gap)
    }
}

/** Opens the scientific keys. It also says which angle unit is in use, since the keys may be hidden. */
@Composable
private fun ScienceToggle(open: Boolean, degrees: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberHaptics()
    val turn by animateFloatAsState(if (open) 180f else 0f, if (LocalReducedMotion.current) snap() else M3Motion.spatialDefault(), label = "chevron")
    val unit = tx(if (degrees) "calculator_degrees" else "calculator_radians")
    Row(
        Modifier
            .m3Clickable(onClick = {
                buzz(M3Haptic.Light)
                onClick()
            }, shape = CircleShape)
            .background(if (open) scheme.primary else scheme.secondaryContainer)
            .height(40.dp)
            .padding(horizontal = 10.dp)
            .semantics {
                contentDescription = tx("calculator_scientific")
                stateDescription = unit
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val ink = if (open) scheme.onPrimary else scheme.onSecondaryContainer
        Text("f(x)", style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, softWrap = false)
        Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp).graphicsLayer { rotationZ = 180f + turn }, tint = ink)
        Text(if (degrees) "DEG" else "RAD", style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1, softWrap = false)
    }
}

/** MC, MR, M+, M−, MS. What is in memory shows on MR for a screen reader, and its colour tells it is there. */
@Composable
private fun MemoryRow(state: CalculatorState, style: NumberStyle, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberHaptics()
    val stored = state.memory
    Row(modifier, Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        for (id in listOf("MC", "MR", "M+", "M-", "MS")) {
            val enabled = stored != null || id !in listOf("MC", "MR")
            val color = if (!enabled) scheme.onSurface.copy(alpha = 0.38f) else if (id == "MR") scheme.primary else scheme.onSurfaceVariant
            val spoken = when (id) {
                "MC" -> tx("calculator_mc")
                "MR" -> tx("calculator_mr")
                "M+" -> tx("calculator_mplus")
                "M-" -> tx("calculator_mminus")
                else -> tx("calculator_ms")
            }
            Box(
                Modifier
                    .weight(1f)
                    .m3Clickable(onClick = {
                        buzz(M3Haptic.Light)
                        state.memoryKey(id)
                    }, shape = CircleShape, enabled = enabled)
                    .height(40.dp)
                    .semantics {
                        contentDescription = spoken
                        if (id == "MR" && stored != null) stateDescription = stored.format(12, style)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(id.replace('-', MINUS), style = MaterialTheme.typography.labelLarge, color = color)
            }
        }
    }
}
