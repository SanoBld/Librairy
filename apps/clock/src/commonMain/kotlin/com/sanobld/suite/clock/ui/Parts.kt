package com.sanobld.suite.clock.ui

import androidx.compose.ui.unit.Density
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sanobld.suite.clock.ClockApp
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockTime
import com.sanobld.suite.clock.rememberAlarmAccess
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.core.L
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3DialogButtons
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3MorphSurface
import com.sanobld.suite.ui.components.M3ShapeMorph
import com.sanobld.suite.ui.components.animateM3Shape
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.LocalStyleMotion
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.coroutines.delay

val nothing: Boolean @Composable get() = LocalDesignStyle.current == DesignStyle.Nothing

/**
 * The time, read again every [every] ms, right when the second or the minute changes.
 * It stops while the page is hidden or [running] is false.
 */
@Composable
fun rememberNow(every: Long, running: Boolean = true): State<Long> {
    val now = remember { mutableLongStateOf(ClockTime.now()) }
    val visible by AppVisibility.visible.collectAsState()
    val active = running && visible && LocalPageActive.current
    LaunchedEffect(active, every) {
        now.longValue = ClockTime.now()
        while (active) {
            delay(every - ClockTime.now() % every)
            now.longValue = ClockTime.now()
        }
    }
    return now
}

/** Opens the tab that a notification asked for. In every tab: only the visited ones are alive. */
@Composable
fun FollowTabRequests() {
    val nav = currentNav()
    val wanted by ClockEngine.tabRequest.collectAsState()
    LaunchedEffect(wanted) {
        val id = wanted ?: return@LaunchedEffect
        if (ClockEngine.tabRequest.compareAndSet(id, null)) nav.selectTab(ClockApp.tabs.indexOfFirst { it.id == id }.coerceAtLeast(0))
    }
}

/**
 * Digits that never push each other: each one has the same room, whatever the font.
 * A digit that changes rolls (Material You) or is swapped in place, like a dot display (Nothing).
 * [fit] makes the text smaller when it is wider than its place.
 */
@Composable
fun ClockDigits(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    animate: Boolean = true,
    fit: Boolean = false,
) {
    if (!fit) return DigitRow(text, style, modifier, color, animate)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val room = constraints.maxWidth
        val density = LocalDensity.current
        val shape = text.map { if (it.isDigit()) '0' else it }.joinToString("")
        val sized = remember(shape, style, room, density) {
            val cell = "0123456789".maxOf { measurer.measure(it.toString(), style).size.width }
            val wide = shape.sumOf { if (it == '0') cell else measurer.measure(it.toString(), style).size.width }
            if (wide <= room) style else (room * 0.98f / wide).let { style.copy(fontSize = style.fontSize * it, lineHeight = style.lineHeight * it) }
        }
        DigitRow(text, sized, Modifier, color, animate)
    }
}

@Composable
private fun DigitRow(text: String, style: TextStyle, modifier: Modifier, color: Color, animate: Boolean) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val cell = remember(style, density) { with(density) { "0123456789".maxOf { measurer.measure(it.toString(), style).size.width }.toDp() } }
    val dots = nothing
    val matrix = dots && !ownDotFont()
    val plain = LocalStyleMotion.current.plain
    val still = !animate || LocalReducedMotion.current
    // Times read from left to right in every language
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
            text.forEachIndexed { i, ch ->
                // Counted from the end: when "9:59" becomes "10:00" each digit keeps its place
                key(text.length - i) {
                    // The colon of the dot font reads like a cross: two plain dots instead
                    if (ch == ':' && dots) DotColon(style, color)
                    else if (!ch.isDigit()) Text(ch.toString(), style = style, color = color, maxLines = 1, softWrap = false)
                    else Box(Modifier.width(cell), contentAlignment = Alignment.Center) {
                        if (matrix) DotDigit(ch, style, color)
                        else if (still) Digit(ch, style, color)
                        else AnimatedContent(
                            ch,
                            Modifier.width(cell).clipToBounds(),
                            contentAlignment = Alignment.Center,
                            transitionSpec = {
                                val change: Pair<EnterTransition, ExitTransition> = if (plain) {
                                    fadeIn(tween(160)) to fadeOut(tween(90))
                                } else {
                                    slideInVertically(spring(0.7f, 380f)) { it / 2 } + fadeIn(tween(180)) to
                                        slideOutVertically(tween(220)) { -it / 2 } + fadeOut(tween(140))
                                }
                                change.first togetherWith change.second using SizeTransform(clip = false)
                            },
                            label = "digit",
                        ) { Digit(it, style, color) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DotColon(style: TextStyle, color: Color) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val size = remember(style, density) { measurer.measure(":", style).size }
    Box(
        Modifier.size(with(density) { size.width.toDp() * 0.7f }, with(density) { size.height.toDp() }).drawBehind {
            val radius = style.fontSize.toPx() * 0.055f
            for (y in floatArrayOf(0.4f, 0.66f)) drawCircle(color, radius, Offset(center.x, this.size.height * y))
        },
    )
}

@Composable
private fun Digit(ch: Char, style: TextStyle, color: Color) =
    Text(ch.toString(), style = style, color = color, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.fillMaxWidth())

/** An hour with its AM or PM when the clock has 12 hours. */
@Composable
fun TimeLabel(
    hour: Int,
    minute: Int,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    val h24 = use24()
    val density = LocalDensity.current
    // Hours are already big: very large text only makes them a little bigger, or they would be cut
    val capped = Density(density.density, density.fontScale.coerceAtMost(1.25f))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, LocalDensity provides capped) {
        Row(modifier) {
            ClockDigits(digits(hour, minute, h24), style, Modifier.alignByBaseline(), color)
            if (!h24) Text(halfDay(hour), Modifier.padding(start = 6.dp).alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = color, maxLines = 1)
        }
    }
}

/** The main action of a tab, above the bar. */
@Composable
fun BoxScope.ClockFab(icon: ImageVector, description: String, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val dots = nothing
    M3MorphSurface(
        rest = M3Corners.all(if (dots) 32.dp else 28.dp),
        pressed = M3Corners.all(if (dots) 32.dp else 18.dp),
        color = if (dots) s.tertiary else s.primaryContainer,
        haptic = M3Haptic.Medium,
        onClick = onClick,
        modifier = Modifier.align(Alignment.BottomEnd)
            .padding(end = 20.dp, bottom = LocalBottomBarSpace.current + 20.dp)
            .size(if (dots) 64.dp else 80.dp)
            .semantics { contentDescription = description },
    ) { Icon(icon, null, Modifier.size(if (dots) 28.dp else 34.dp), tint = if (dots) s.onTertiary else s.onPrimaryContainer) }
}

/** A round button of the clock: [strong] for the main one. */
@Composable
fun RoundAction(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    enabled: Boolean = true,
    size: Int = 56,
    onClick: () -> Unit,
) {
    val s = MaterialTheme.colorScheme
    val round = (size / 2).dp
    M3MorphSurface(
        rest = M3Corners.all(round),
        pressed = M3Corners.all(if (nothing) round else round * 0.55f),
        color = if (strong) s.primary else s.secondaryContainer,
        haptic = if (strong) M3Haptic.Medium else M3Haptic.Light,
        height = size.dp,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        val tint = if (strong) s.onPrimary else s.onSecondaryContainer
        Icon(icon, null, Modifier.size((size * 0.46f).dp), tint = if (enabled) tint else tint.copy(alpha = 0.35f))
    }
}

/** Seven round buttons, one per day. */
@Composable
fun DayPicker(days: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier, off: Color = MaterialTheme.colorScheme.surfaceContainerHighest) {
    val s = MaterialTheme.colorScheme
    val names = StringTable.array("clock_days_narrow")
    val full = StringTable.array("clock_days_long")
    val haptic = rememberHaptics()
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        for (d in useWeekOrder()) {
            val on = days shr d and 1 == 1
            val shape = animateM3Shape(M3Corners.all(if (on || nothing) 20.dp else 12.dp))
            val bg by animateColorAsState(if (on) s.primary else off, M3Motion.effectsDefault(), label = "day")
            Box(
                Modifier.size(40.dp)
                    .semantics { contentDescription = full.getOrElse(d) { "" }; toggleableState = ToggleableState(on) }
                    .m3Clickable({ haptic(M3Haptic.Selection); onChange(days xor (1 shl d)) }, shape = shape, role = Role.Checkbox)
                    .background(bg, shape),
                contentAlignment = Alignment.Center,
            ) { Text(names.getOrElse(d) { "" }, Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.labelLarge, color = if (on) s.onPrimary else s.onSurfaceVariant) }
        }
    }
}

/** Hour and minute, on a dial or typed. A short window only has room for typing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockTimeDialog(title: String, hour: Int, minute: Int, onDismiss: () -> Unit, onPicked: (Int, Int) -> Unit) {
    val state = rememberTimePickerState(hour, minute, use24())
    val tall = LocalWindowInfo.current.containerSize.height / LocalDensity.current.density > 620
    var typing by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                if (typing || !tall) TimeInput(state) else TimePicker(state)
                if (tall) IconButton({ typing = !typing }, Modifier.align(Alignment.Start)) {
                    Icon(if (typing) Icons.Rounded.Schedule else Icons.Rounded.Keyboard, tx(if (typing) "clock_pick_dial" else "clock_pick_type"))
                }
            }
        },
        confirmButton = {
            M3DialogButtons(L.commonCancel, onDismiss, L.commonSave, { onPicked(state.hour, state.minute) })
        },
    )
}

/** One line of text, for a name. */
@Composable
fun NameDialog(title: String, value: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(value) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                text, { text = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone(text.trim()) }),
            )
        },
        confirmButton = { M3DialogButtons(L.commonCancel, onDismiss, L.commonSave, { onDone(text.trim()) }) },
    )
}

/** Asks for what the alarms need before they can ring. Nothing when all is allowed. */
@Composable
fun AccessCard(modifier: Modifier = Modifier) {
    val access = rememberAlarmAccess()
    val ask = access.ask
    if (ask != null) NoticeCard(Icons.Rounded.NotificationsOff, tx("clock_access_title"), tx("clock_access_text"), modifier, tx("clock_access_button"), ask)
}

@Composable
fun NoticeCard(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, button: String? = null, onClick: () -> Unit = {}) {
    val s = MaterialTheme.colorScheme
    M3ShapeMorph(M3Corners.all(24.dp), s.secondaryContainer, modifier.fillMaxWidth(), PaddingValues(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, tint = s.onSecondaryContainer)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = s.onSecondaryContainer)
                Text(message, style = MaterialTheme.typography.bodySmall, color = s.onSecondaryContainer)
                if (button != null) M3LabelButton(button, onClick, Modifier.padding(top = 10.dp).heightIn(min = 40.dp), height = 40.dp)
            }
        }
    }
}
