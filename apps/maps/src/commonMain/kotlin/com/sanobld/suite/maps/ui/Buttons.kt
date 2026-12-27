package com.sanobld.suite.maps.ui

import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3MorphSurface
import com.sanobld.suite.ui.components.M3PressRowScope

/*
 * The connected buttons of the suite, as in LastStats: round at the two ends of the group, barely rounded where
 * two buttons meet. Under the finger a button grows, its neighbours make room, and its corners tighten a little:
 * it never turns into a circle.
 */

internal class ControlItem(val icon: ImageVector, val label: String, val strong: Boolean = false, val onClick: () -> Unit)

/** The same group standing up, for the buttons floating over the map. */
@Composable
internal fun ControlStack(items: List<ControlItem>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val buzz = rememberHaptics()
    var held by remember { mutableStateOf(-1) }
    val grow = 12.dp
    Column(modifier, Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
        items.forEachIndexed { i, item ->
            val source = remember { MutableInteractionSource() }
            val down by source.collectIsPressedAsState()
            androidx.compose.runtime.LaunchedEffect(down) { if (down) held = i else if (held == i) held = -1 }
            val press = remember { Animatable(0f) }
            androidx.compose.runtime.LaunchedEffect(down) { press.animateTo(if (down) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 800f)) }
            // The neighbours of the one held give it their room: the group keeps its height
            val give = remember { Animatable(0f) }
            val beside = held >= 0 && held != i && kotlin.math.abs(held - i) == 1
            val share = if (held == 0 || held == items.lastIndex) 1f else 0.5f
            androidx.compose.runtime.LaunchedEffect(beside) { give.animateTo(if (beside) share else 0f, spring(dampingRatio = 0.6f, stiffness = 800f)) }
            val p = press.value
            fun corner(outer: Boolean): Dp = if (outer) lerp(26.dp, 18.dp, p) else lerp(8.dp, 6.dp, p)
            val top = corner(i == 0).coerceAtLeast(0.dp)
            val bottom = corner(i == items.lastIndex).coerceAtLeast(0.dp)
            val shape = RoundedCornerShape(top, top, bottom, bottom)
            val color by animateColorAsState(if (item.strong) scheme.primaryContainer else scheme.surfaceContainerHigh)
            Surface(
                Modifier.width(52.dp).height(52.dp + grow * (p - give.value)),
                shape = shape, color = color, shadowElevation = 4.dp,
            ) {
                Box(
                    Modifier.clip(shape).clickable(source, ripple(), role = Role.Button) {
                        buzz(M3Haptic.Selection)
                        item.onClick()
                    },
                    Alignment.Center,
                ) {
                    AnimatedContent(item.icon to item.label, transitionSpec = { (scaleIn(initialScale = 0.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) }) { (icon, label) ->
                        Icon(icon, label, tint = if (item.strong) scheme.onPrimaryContainer else scheme.primary)
                    }
                }
            }
        }
    }
}

/** The corners of button [i] of [n] side by side, at rest and under the finger. */
internal fun joined(i: Int, n: Int): Pair<M3Corners, M3Corners> = Pair(
    M3Corners.horizontal(if (i == 0) 28.dp else 8.dp, if (i == n - 1) 28.dp else 8.dp),
    M3Corners.horizontal(if (i == 0) 18.dp else 6.dp, if (i == n - 1) 18.dp else 6.dp),
)

/** A button of a group of [n] in an [com.sanobld.suite.ui.components.M3PressRow] spaced by 3 dp. */
@Composable
internal fun M3PressRowScope.Joined(
    i: Int, n: Int, label: String, icon: ImageVector, onClick: () -> Unit,
    /** The main action: filled, and with its words. */
    main: Boolean = false,
    /** Only the icon, as wide as [width]. */
    width: Dp? = null,
    height: Dp = 56.dp,
    /** A picture behind the icon, which turns white over it. */
    art: ImageBitmap? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val (rest, pressed) = joined(i, n)
    val ink = if (art != null) Color.White else if (main) scheme.onPrimary else scheme.onSecondaryContainer
    M3MorphSurface(
        rest = rest, pressed = pressed, color = if (main) scheme.primary else scheme.secondaryContainer,
        modifier = (if (width != null) Modifier.ownWidth().width(width) else Modifier.weight(1f)).height(height), onClick = onClick,
    ) {
        if (art != null) {
            Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            // Darkened a little so that the icon reads over a pale cover
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        }
        Row(Modifier.padding(horizontal = if (width != null) 0.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, if (width != null) label else null, Modifier.size(22.dp), tint = ink)
            if (width == null) Text(
                label, Modifier.padding(start = 8.dp), color = ink, style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
