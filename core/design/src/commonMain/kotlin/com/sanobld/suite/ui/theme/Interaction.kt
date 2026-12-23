package com.sanobld.suite.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** How strong the "pressed" fill is. It fills the exact shape of the widget. */
const val PRESS_ALPHA = 0.08f

/** Scale of a tappable while pressed (1 = no bounce). */
const val BOUNCE_SCALE = 0.97f

/** Default corner of a tappable that gets no shape. */
val PressRadius = 16.dp

/** Top bar: always the same colour, never turns grey when content scrolls. */
fun m3TopBarColor(s: ColorScheme): Color = s.surface

// ── Indication: no round ripple, the pressed state fills the shape ───────────

/** [instant]: the fill comes and goes at once, for people who turned animations down. */
class PressIndication(private val color: Color, private val instant: Boolean = false) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressIndicationNode(interactionSource, color, instant)

    override fun equals(other: Any?): Boolean = other is PressIndication && other.color == color && other.instant == instant

    override fun hashCode(): Int = 31 * color.hashCode() + instant.hashCode()
}

private class PressIndicationNode(
    private val interactionSource: InteractionSource,
    private val color: Color,
    private val instant: Boolean,
) : Modifier.Node(), DrawModifierNode {
    private var presses = 0
    private var hovers = 0
    private var focuses = 0
    private val fill = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { i ->
                when (i) {
                    is PressInteraction.Press -> presses++
                    is PressInteraction.Release, is PressInteraction.Cancel -> presses--
                    is HoverInteraction.Enter -> hovers++
                    is HoverInteraction.Exit -> hovers--
                    is FocusInteraction.Focus -> focuses++
                    is FocusInteraction.Unfocus -> focuses--
                }
                val target = when {
                    presses > 0 -> 1f
                    hovers > 0 || focuses > 0 -> 0.5f
                    else -> 0f
                }
                // From where it is now: a quick tap in the middle of a fade never jumps
                launch { if (instant) fill.snapTo(target) else fill.animateTo(target, tween(if (presses > 0) 90 else 180, easing = M3Motion.Standard)) }
            }
        }
    }

    override fun androidx.compose.ui.graphics.drawscope.ContentDrawScope.draw() {
        drawContent()
        if (fill.value > 0f) drawRect(color.copy(alpha = color.alpha * fill.value))
    }
}

@Composable
fun rememberPressIndication(): PressIndication {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = PRESS_ALPHA)
    val instant = LocalReducedMotion.current
    return remember(color, instant) { PressIndication(color, instant) }
}

// ── THE tappable of the app ──────────────────────────────────────────────────

/**
 * Use it instead of clickable everywhere.
 * - no round ripple, the pressed state fills the exact shape
 * - a rounded shape is used when none is given (never a sharp square)
 * - small bounce (scale down while the finger is down), on by default so every tappable answers the same way
 * - [captureOrigin] remembers where the item is, so the next page can grow out of it
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.m3Clickable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(PressRadius),
    enabled: Boolean = true,
    bounce: Boolean = true,
    bounceScale: Float = BOUNCE_SCALE,
    captureOrigin: Boolean = false,
    role: Role? = null,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    // In an M3PressRow the button widens when pressed instead of shrinking
    val canBounce = bounce && enabled && !com.sanobld.suite.ui.components.LocalInPressRow.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && canBounce && !reduced) bounceScale else 1f,
        animationSpec = M3Motion.spatialFast(),
        label = "bounce",
    )
    val indication = LocalIndication.current
    val bounds = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .then(if (captureOrigin) Modifier.onGloballyPositioned { bounds[0] = it.boundsInRoot() } else Modifier)
        .combinedClickable(
            interactionSource = source,
            indication = indication,
            enabled = enabled,
            role = role,
            onLongClick = onLongClick,
            onClick = {
                if (captureOrigin) M3Origin.rect = bounds[0]
                onClick()
            },
        )
}

// ── Tooltip in the app style ─────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTooltip(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = {
            PlainTooltip(
                containerColor = cs.surfaceContainerHighest,
                contentColor = cs.onSurface,
                shape = RoundedCornerShape(50),
            ) {
                Text(text, fontWeight = FontWeight.W700, style = MaterialTheme.typography.labelLarge)
            }
        },
        state = rememberTooltipState(),
        modifier = modifier,
        content = content,
    )
}
