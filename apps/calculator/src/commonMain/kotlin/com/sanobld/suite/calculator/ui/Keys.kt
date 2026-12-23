package com.sanobld.suite.calculator.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3PressRow
import com.sanobld.suite.ui.theme.BOUNCE_SCALE
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalNothingFonts
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import kotlinx.coroutines.delay
import kotlin.math.min

/** What a key is for: it gives its colour. */
enum class KeyRole { Digit, Operator, Action, Equals, Science }

/**
 * A key of the pad. [id] names it for the keyboard, [name] is the text key of what a screen reader says
 * ([label] when null). "sin^-1" in [label] writes the end as an exponent.
 */
class PadKey(
    val id: String,
    val label: String,
    val role: KeyRole,
    val name: String? = null,
    val repeats: Boolean = false,
    /** Switched on: second functions, for example. */
    val on: Boolean = false,
    /** Drawn in place of the label. */
    val icon: ImageVector? = null,
    val action: () -> Unit,
)

/** Corners from a pill (0) to a soft square (1). A bouncing spring goes a little further both ways. */
private class KeyShape(private val squared: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val half = min(size.width, size.height) / 2f
        val r = (half * (1f - 0.45f * squared)).coerceIn(0f, half)
        return Outline.Rounded(RoundRect(Rect(Offset.Zero, size), CornerRadius(r, r)))
    }
}

/**
 * One row of keys. Material You: the key under the finger widens and its neighbours give it room, as on the
 * other button rows of the suite. Nothing: the keys keep their place.
 */
@Composable
fun KeyRow(keys: List<PadKey>, held: Set<String>, labelSize: Dp, modifier: Modifier = Modifier, gap: Dp = 8.dp) {
    if (LocalDesignStyle.current == DesignStyle.Nothing) {
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) {
            for (k in keys) Key(k, k.id in held, labelSize, Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        M3PressRow(modifier.fillMaxWidth(), spacing = gap) {
            for (k in keys) Key(k, k.id in held, labelSize, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun Key(key: PadKey, held: Boolean, labelSize: Dp, modifier: Modifier) {
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val buzz = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    val touched by source.collectIsPressedAsState()
    val hovered by source.collectIsHoveredAsState()
    val down = touched || held
    val press by rememberUpdatedState {
        buzz(if (key.role == KeyRole.Equals) M3Haptic.Medium else M3Haptic.Light)
        key.action()
    }

    // Kept down, the key repeats, faster and faster
    var repeated by remember { mutableStateOf(false) }
    if (key.repeats) LaunchedEffect(touched) {
        if (!touched) return@LaunchedEffect
        repeated = false
        var wait = 420L
        while (true) {
            delay(wait)
            repeated = true
            press()
            wait = (if (wait > 200L) 110L else wait - 10L).coerceAtLeast(40L)
        }
    }

    val (container, content) = if (nothing) when {
        key.on -> scheme.primary to scheme.onPrimary
        key.role == KeyRole.Digit -> scheme.surfaceContainer to scheme.onSurface
        key.role == KeyRole.Equals -> scheme.tertiary to scheme.onTertiary
        key.role == KeyRole.Science -> Color.Transparent to scheme.onSurfaceVariant
        else -> Color.Transparent to scheme.onSurface
    } else when {
        key.on -> scheme.primary to scheme.onPrimary
        key.role == KeyRole.Digit -> scheme.surfaceContainerHigh to scheme.onSurface
        key.role == KeyRole.Operator -> scheme.primaryContainer to scheme.onPrimaryContainer
        key.role == KeyRole.Action -> scheme.secondaryContainer to scheme.onSecondaryContainer
        key.role == KeyRole.Equals -> scheme.primary to scheme.onPrimary
        else -> scheme.surfaceContainerLow to scheme.onSurfaceVariant
    }
    val fill by animateColorAsState(container, if (reduced) snap() else M3Motion.effectsDefault(), label = "keyFill")
    val ink by animateColorAsState(content, if (reduced) snap() else M3Motion.effectsDefault(), label = "keyInk")
    val squared by animateFloatAsState(if (down && !nothing) 1f else 0f, if (reduced) snap() else M3Motion.spatialFast(), label = "keyShape")
    val scale by animateFloatAsState(if (down && nothing && !reduced) BOUNCE_SCALE else 1f, M3Motion.spatialFast(), label = "keyScale")
    // A press on the keyboard has no touch: the light that goes with it is drawn here
    val light by animateFloatAsState(if (held) 0.12f else 0f, if (reduced) snap() else M3Motion.effectsFast(), label = "keyLight")
    val shape = KeyShape(squared)
    val outlined = nothing && !key.on && (key.role == KeyRole.Operator || key.role == KeyRole.Action)
    val spoken = key.name?.let { tx(it) } ?: key.label

    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(fill)
            .then(if (outlined) Modifier.border(BorderStroke(1.dp, if (hovered || down) scheme.onSurfaceVariant else scheme.outline), shape) else Modifier)
            // The arrows and Enter belong to the calculation: a key clicked once must not catch the next Enter
            .focusProperties { canFocus = false }
            .combinedClickable(source, LocalIndication.current, role = Role.Button) {
                if (repeated) repeated = false else press()
            }
            .background(ink.copy(alpha = light))
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        if (key.icon != null) {
            Icon(key.icon, null, Modifier.size(labelSize), tint = ink)
        } else {
            KeyLabel(key, labelSize, ink, nothing)
        }
    }
}

@Composable
private fun KeyLabel(key: PadKey, size: Dp, color: Color, nothing: Boolean) {
    val type = MaterialTheme.typography
    val style = when {
        nothing && key.role == KeyRole.Science -> type.bodyLarge.copy(fontFamily = LocalNothingFonts.current.mono)
        nothing -> type.headlineSmall.copy(letterSpacing = 0.em)
        key.role == KeyRole.Science -> type.titleMedium
        else -> type.headlineMedium
    }
    // Sized from the key and not from the text size of the phone: the label always fits
    val factor = when {
        key.role != KeyRole.Science && key.label.length > 2 && ' ' !in key.label -> 0.7f
        key.role == KeyRole.Operator || key.role == KeyRole.Equals -> 1.15f
        key.label.length > 5 -> 0.8f
        else -> 1f
    }
    val sp = with(LocalDensity.current) { (size * factor).toSp() }
    val base = key.label.substringBefore('^')
    val power = key.label.substringAfter('^', "")
    Text(
        if (base.isEmpty() || power.isEmpty()) buildAnnotatedString { append(key.label) } else buildAnnotatedString {
            append(base)
            withStyle(SpanStyle(fontSize = 0.6.em, baselineShift = BaselineShift(0.55f))) { append(power) }
        },
        color = color,
        style = style.copy(fontSize = sp, lineHeight = sp * 1.2f),
        fontWeight = if (nothing) FontWeight.Normal else if (key.role == KeyRole.Science) FontWeight.SemiBold else null,
        maxLines = 1,
        softWrap = false,
    )
}
