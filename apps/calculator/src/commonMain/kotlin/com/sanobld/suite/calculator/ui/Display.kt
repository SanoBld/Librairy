package com.sanobld.suite.calculator.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.calculator.CalculatorPrefs
import com.sanobld.suite.calculator.CalculatorState
import com.sanobld.suite.calculator.math.CalcError
import com.sanobld.suite.calculator.math.NumberStyle
import com.sanobld.suite.calculator.math.format
import com.sanobld.suite.calculator.math.fractionText
import com.sanobld.suite.calculator.math.readPasted
import com.sanobld.suite.calculator.math.render
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.M3BubbleMenu
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalNothingFonts
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

fun errorText(error: CalcError): String = when (error) {
    CalcError.Syntax -> tx("calculator_err_syntax")
    CalcError.DivideByZero -> tx("calculator_err_zero")
    CalcError.Domain -> tx("calculator_err_domain")
    CalcError.TooBig -> tx("calculator_err_big")
}

/**
 * The calculation and its result. While typing, the calculation is big and the result so far small under it;
 * after "=" they trade places: the calculation shrinks and steps back, the result grows.
 */
@Composable
fun Display(state: CalculatorState, style: NumberStyle, modifier: Modifier = Modifier) {
    val settings = SuiteContainer.instance.settings
    val digits by settings.collectAsState(CalculatorPrefs.digits)
    val fractions by settings.collectAsState(CalculatorPrefs.fractions)
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val reduced = LocalReducedMotion.current
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val fonts = LocalNothingFonts.current
    val density = LocalDensity.current

    val done = state.result != null
    // 0: typing, 1: result. A spring, so "=" pressed twice quickly never jumps.
    val swap by animateFloatAsState(if (done) 1f else 0f, if (reduced) snap() else if (nothing) tween(180, easing = M3Motion.Standard) else M3Motion.spatialDefault(), label = "swap")
    val cleared = rememberBurst(state.clearCount)
    val failed = rememberBurst(state.errorCount)
    val shake = remember { Animatable(0f) }
    LaunchedEffect(state.errorCount) {
        if (state.error == null || reduced || nothing) return@LaunchedEffect
        shake.snapTo(0f)
        for (x in listOf(-14f, 11f, -7f, 4f, 0f)) shake.animateTo(x, tween(60, easing = M3Motion.EaseInOut))
    }

    BoxWithConstraints(
        modifier
            .wave(cleared, if (nothing) scheme.onSurface else scheme.primaryContainer)
            .wave(failed, if (nothing) scheme.tertiary else scheme.errorContainer),
        contentAlignment = Alignment.BottomEnd,
    ) {
        val room = maxHeight
        val line = maxWidth - 48.dp
        val big = (room * 0.36f).coerceIn(36.dp, 76.dp)
        val small = (room * 0.15f).coerceIn(18.dp, 28.dp)

        val rendered = remember(state.tokens, style) { render(state.tokens, style) }
        val sumStyle = if (nothing) type.titleLarge.copy(fontFamily = fonts.mono) else type.displayMedium
        val sumText = remember(rendered, scheme.primary, scheme.onSurfaceVariant, nothing) {
            AnnotatedString(rendered.text.ifEmpty { "0" }, rendered.marks.map { r ->
                AnnotatedString.Range(SpanStyle(color = if (nothing) scheme.onSurfaceVariant else scheme.primary), r.first, r.last + 1)
            })
        }
        val sumFit = fitted(sumText.text, sumStyle, line, big * (if (nothing) 0.8f else 1f), big * 0.5f)
        val answer = state.result ?: state.preview
        val answerText = remember(answer, digits, style) { answer?.format(digits, style).orEmpty() }
        val dotted = fitted(answerText, type.displayLarge, line, big, 0.dp)
        // Dots are for big digits only: a long result falls back on the fixed width font
        val dots = nothing && done && dotted >= 36.dp
        val bigStyle = when {
            !nothing -> type.displayLarge
            dots -> type.displayLarge
            else -> type.titleLarge.copy(fontFamily = fonts.mono)
        }
        val answerFit = if (dots) dotted else fitted(answerText, bigStyle, line, big, big * 0.45f)
        val smallAnswer = small * 1.15f
        val sumSize = androidx.compose.ui.unit.lerp(sumFit, small, swap)
        // In dots, the result is at its place at once and forms there
        val answerSize = if (dots) answerFit else androidx.compose.ui.unit.lerp(smallAnswer, answerFit, swap).coerceAtLeast(1.dp)
        val reveal = rememberBurst(if (dots) state.result else null)

        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy((room * 0.03f).coerceAtMost(12.dp), Alignment.Bottom),
            horizontalAlignment = Alignment.End,
        ) {
            Sum(
                state, sumText, rendered.offsets, style,
                sumStyle.sized(sumSize), typing = !done,
                Modifier.graphicsLayer { translationX = shake.value * density.density },
            )
            val error = state.error
            if (error != null) {
                Text(
                    errorText(error),
                    Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    color = scheme.error, style = type.titleMedium,
                )
            } else {
                Answer(
                    answerText, bigStyle.sized(answerSize), done,
                    lerp(scheme.onSurfaceVariant, if (nothing) scheme.onSurface else scheme.primary, swap.coerceIn(0f, 1f)),
                    if (dots) Modifier.dotReveal(reveal) else Modifier,
                )
                val fraction = if (fractions) state.result?.fractionText() else null
                if (fraction != null) {
                    Text(
                        "= $fraction",
                        Modifier.m3Clickable(onClick = { M3Overlay.copy(fraction, tx("calculator_copied")) }).padding(horizontal = 4.dp),
                        color = scheme.onSurfaceVariant,
                        style = (if (nothing) type.titleMedium.copy(fontFamily = fonts.mono) else type.titleMedium),
                    )
                }
            }
        }
    }
}

@Composable
private fun TextStyle.sized(size: Dp): TextStyle {
    val sp: TextUnit = with(LocalDensity.current) { size.toSp() }
    return copy(fontSize = sp, lineHeight = sp * 1.15f, letterSpacing = 0.sp)
}

/** The biggest size from [max] down to [min] at which [text] holds on a line of [width]. */
@Composable
private fun fitted(text: String, style: TextStyle, width: Dp, max: Dp, min: Dp): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val density = LocalDensity.current
    val at100 = remember(text, style, density) {
        with(density) { measurer.measure(text, style.copy(fontSize = 100.dp.toSp(), letterSpacing = 0.sp), softWrap = false, maxLines = 1).size.width.toDp() }
    }
    return if (at100.value <= 0f) max else (100.dp * (width / at100)).coerceIn(min, max)
}

/** The calculation: scrolls when it is too long, with a cursor that a tap moves. Kept down: copy and paste. */
@Composable
private fun Sum(state: CalculatorState, text: AnnotatedString, offsets: IntArray, style: NumberStyle, look: TextStyle, typing: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val scroll = rememberScrollState()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var menu by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val buzz = rememberHaptics()
    val offset = offsets.getOrElse(state.cursor) { 0 }.coerceAtMost(text.length)
    val blink = rememberBlink(state.tokens, state.cursor)
    val empty = state.tokens.isEmpty()
    val places by rememberUpdatedState(offsets)

    LaunchedEffect(offset, layout, typing) { layout?.let { keepVisible(scroll, it, offset, typing) } }

    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(
            text,
            Modifier
                .horizontalScroll(scroll)
                .pointerInput(state) {
                    detectTapGestures(
                        onLongPress = {
                            buzz(M3Haptic.Medium)
                            menu = true
                        },
                        onTap = { at ->
                            val l = layout ?: return@detectTapGestures
                            val i = l.getOffsetForPosition(at)
                            state.moveTo(places.indices.minByOrNull { kotlin.math.abs(places[it] - i) } ?: 0)
                        },
                    )
                }
                .drawWithContent {
                    drawContent()
                    val l = layout
                    if (typing && !empty && blink.value && l != null && offset <= l.layoutInput.text.length) {
                        val r = l.getCursorRect(offset)
                        val w = 2.dp.toPx()
                        drawRoundRect(
                            if (nothing) scheme.tertiary else scheme.primary,
                            Offset((r.left - w / 2f).coerceIn(0f, size.width - w), r.top + r.height * 0.1f),
                            Size(w, r.height * 0.8f), CornerRadius(w / 2f),
                        )
                    }
                }
                .semantics { contentDescription = text.text },
            color = if (empty) scheme.onSurfaceVariant.copy(alpha = 0.6f) else if (typing) scheme.onSurface else scheme.onSurfaceVariant,
            style = look,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { layout = it },
        )
        M3BubbleMenu(
            expanded = menu,
            onDismiss = { menu = false },
            options = if (empty) listOf("paste") else listOf("copy", "paste"),
            selected = null,
            onSelect = {
                if (it == "copy") M3Overlay.copy(text.text, tx("calculator_copied")) else pasteInto(state, clipboard.getText()?.text, style)
            },
            label = { tx(if (it == "copy") "calculator_copy" else "calculator_paste") },
        )
    }
}

/** Reads what was copied, or says that it is not a calculation. */
fun pasteInto(state: CalculatorState, text: String?, style: NumberStyle) {
    val tokens = text?.let { readPasted(it, style) }
    if (tokens == null) M3Overlay.toast(tx("calculator_paste_bad")) else state.put(tokens)
}

private suspend fun keepVisible(scroll: ScrollState, layout: TextLayoutResult, offset: Int, typing: Boolean) {
    if (offset > layout.layoutInput.text.length) return
    if (!typing || offset == layout.layoutInput.text.length) {
        scroll.scrollTo(scroll.maxValue)
        return
    }
    val x = layout.getCursorRect(offset).left
    val margin = scroll.viewportSize * 0.15f
    if (x < scroll.value + margin) scroll.scrollTo((x - margin).roundToInt().coerceAtLeast(0))
    else if (x > scroll.value + scroll.viewportSize - margin) scroll.scrollTo((x - scroll.viewportSize + margin).roundToInt())
}

/** The cursor blinks twice a second, and stays lit while keys are pressed. No frame is asked in between. */
@Composable
private fun rememberBlink(vararg keys: Any?): androidx.compose.runtime.State<Boolean> {
    val lit = remember { mutableStateOf(true) }
    val active = LocalPageActive.current && !LocalReducedMotion.current
    LaunchedEffect(active, *keys) {
        lit.value = true
        while (active) {
            delay(530)
            AppVisibility.awaitVisible()
            lit.value = !lit.value
        }
    }
    return lit
}

/** The result. Once "=" is pressed, a tap copies it. */
@Composable
private fun Answer(text: String, look: TextStyle, done: Boolean, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(
            text,
            Modifier
                .then(if (done) Modifier.m3Clickable(onClick = { M3Overlay.copy(text, tx("calculator_copied")) }) else Modifier)
                .horizontalScroll(scroll)
                .then(modifier)
                .widthIn(min = 1.dp)
                .semantics { if (done) liveRegion = LiveRegionMode.Polite },
            color = color, style = look, maxLines = 1, softWrap = false,
        )
    }
}
