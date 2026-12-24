package com.sanobld.suite.recorder.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.M3Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Between the middle of the big button and the middle of the ones beside it. */
private val SIDE_DISTANCE = 110.dp

/**
 * A button that is only there while recording. It comes out from behind the big one: [side] is -1 for the one
 * before it and 1 for the one after it. The big one does not move.
 */
@Composable
internal fun SideButton(shown: Boolean, side: Int, content: @Composable () -> Unit) {
    val still = LocalReducedMotion.current
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val t by animateFloatAsState(
        if (shown) 1f else 0f,
        when {
            still -> tween(120)
            // Nothing does not bounce
            nothing -> tween(320, easing = M3Motion.Standard)
            else -> spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "side",
    )
    // In a mirrored screen the button "before" is on the right
    val mirror = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Box(Modifier.width(76.dp), contentAlignment = Alignment.Center) {
        if (shown || t > 0.01f) Box(
            Modifier.graphicsLayer {
                alpha = (t * 1.6f).coerceIn(0f, 1f)
                if (!still) {
                    translationX = -side * mirror * SIDE_DISTANCE.toPx() * (1f - t)
                    val k = 0.35f + 0.65f * t
                    scaleX = k
                    scaleY = k
                    if (!nothing) rotationZ = side * mirror * 90f * (1f - t)
                }
            },
        ) { content() }
    }
}

/** One wave that leaves the big button when a recording starts: a ring in Material You, a ring of dots in Nothing. */
@Composable
internal fun StartBurst(recording: Boolean, modifier: Modifier = Modifier) {
    val s = MaterialTheme.colorScheme
    val still = LocalReducedMotion.current
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val wave = remember { Animatable(1f) }
    // Not when the screen is opened on a recording already running
    var was by remember { mutableStateOf(recording) }
    LaunchedEffect(recording) {
        val starts = recording && !was
        was = recording
        if (starts && !still) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(700, easing = M3Motion.Standard))
        }
    }
    Canvas(modifier) {
        val t = wave.value
        if (t >= 1f) return@Canvas
        val radius = size.minDimension / 2 * (1f + 1.6f * t)
        if (nothing) {
            for (i in 0 until 36) {
                val a = 2 * PI.toFloat() * i / 36
                drawCircle(s.tertiary.copy(alpha = 1f - t), 2.5.dp.toPx(), center + Offset(cos(a) * radius, sin(a) * radius))
            }
        } else {
            drawCircle(s.primary.copy(alpha = 0.55f * (1f - t)), radius, center, style = Stroke(10.dp.toPx() * (1f - t) + 1f))
        }
    }
}
