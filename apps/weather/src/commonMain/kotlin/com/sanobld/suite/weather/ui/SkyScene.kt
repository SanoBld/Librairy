package com.sanobld.suite.weather.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.materialkolor.blend.Blend
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.cookiePath
import com.sanobld.suite.ui.theme.isDarkColor
import com.sanobld.suite.ui.theme.isNeutralColor
import com.sanobld.suite.ui.theme.rememberLoop
import com.sanobld.suite.ui.theme.tonalColor
import com.sanobld.suite.weather.data.Fall
import com.sanobld.suite.weather.data.Sky
import com.sanobld.suite.weather.data.WeatherPrefs
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Length of the loop. Everything in it turns a whole number of times, so the end meets the start. */
private const val LOOP_MS = 40_000
private const val TAU = (2 * PI).toFloat()

internal fun frac(v: Float) = v - floor(v)

/** Same number for the same seed, from 0 to 1. */
internal fun noise(seed: Int): Float = frac(abs(sin(seed * 12.9898f) * 43758.547f))

/** Short light of a storm: two flashes, five times in the loop. */
private fun flash(t: Float): Float {
    val p = frac(t * 5 + 0.7f) * 8f // seconds
    return max(1f - abs(p - 0.10f) / 0.10f, 0.7f * (1f - abs(p - 0.38f) / 0.12f)).coerceAtLeast(0f)
}

/**
 * The weather of now, moving. Material You: big soft shapes in the colours of the theme. Nothing: a grid of
 * points that light up. It answers to the finger, and stands still when animations are turned down.
 */
@Composable
fun SkyScene(code: Int, day: Boolean, windKmh: Double, modifier: Modifier = Modifier) {
    val settings = SuiteContainer.instance.settings
    val moving by settings.collectAsState(WeatherPrefs.animatedSky)
    val loop = rememberLoop(LOOP_MS, enabled = moving)
    val lean = (windKmh / 60).toFloat().coerceIn(0f, 1f)
    val sky = Sky.of(code)
    if (LocalDesignStyle.current == DesignStyle.Nothing) DotScene(sky, day, loop, rememberSkyHaptic(sky), modifier)
    else SoftSky(sky, day, lean, loop, modifier)
}

/** Ticks that go with the weather: heavy for thunder, light for rain. The base silences them when haptics are off; eco mode too. */
@Composable
private fun rememberSkyHaptic(sky: Sky): () -> Unit {
    val haptic = rememberHaptics()
    val container = SuiteContainer.instance
    val on by container.settings.collectAsState(WeatherPrefs.skyHaptics)
    val latest by rememberUpdatedState(sky)
    return {
        if (on && !container.state.ecoModeActive.value) haptic(
            when {
                latest.thunder -> M3Haptic.Heavy
                latest.fall == Fall.Rain && latest.amount > 0.5f -> M3Haptic.Medium
                latest.fall != Fall.None -> M3Haptic.Light
                else -> M3Haptic.Selection
            },
        )
    }
}

// ── Material You ──

/** Yellow of the sun, before it moves towards the colour of the theme. */
private val SunSeed = Color(0xFFFFB300)

private class SoftColors(val sun: Color, val halo: Color, val moon: Color, val moonHalo: Color, val snow: Color, val back: Color, val front: Color, val fall: Color, val star: Color)

@Composable
private fun SoftSky(sky: Sky, day: Boolean, lean: Float, loop: State<Float>, modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    val dark = isDarkColor(s.surface)
    val sun = remember(s.primary) {
        // A grey theme keeps a grey sun
        if (isNeutralColor(s.primary)) tonalColor(s.primary, 65) else tonalColor(Color(Blend.harmonize(SunSeed.toArgb(), s.primary.toArgb())), 80)
    }
    val colors = SoftColors(
        sun = sun, halo = sun.copy(alpha = 0.3f),
        moon = if (dark) s.tertiary else s.surfaceBright, moonHalo = (if (dark) s.tertiary else s.primary).copy(alpha = 0.18f),
        snow = if (dark) s.onPrimaryContainer else s.surfaceBright,
        back = lerp(s.primaryContainer, s.primary, 0.22f), front = lerp(s.primaryContainer, s.surfaceBright, 0.55f),
        fall = s.primary.copy(alpha = 0.7f), star = s.onPrimaryContainer,
    )
    val scope = rememberCoroutineScope()
    val kick = remember { Animatable(0f) }
    val haptic = rememberSkyHaptic(sky)
    val reduced = LocalReducedMotion.current
    val touch = if (reduced) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            haptic()
            scope.launch {
                kick.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f))
                kick.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 60f))
            }
        }
    }
    // The scene leaves room for the words, on the side where they are written
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Crossfade(sky to day, modifier.graphicsLayer { scaleX = side }.then(touch), tween(if (reduced) 100 else 600), label = "sky") { (now, light) ->
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val r = min(size.width * 0.22f, size.height * 0.27f)
                val sunSize = Size(r * 2, r * 2)
                val sun = cookiePath(sunSize, 9, 0.08f)
                val drops = (now.amount * size.width / 7.dp.toPx()).toInt().coerceAtMost(90)
                onDrawBehind {
                    val t = loop.value
                    val k = kick.value
                    val c = Offset(size.width * 0.79f, size.height * 0.3f)
                    if (now.open) {
                        if (light) {
                            for ((grow, turn, color) in listOf(Triple(1.55f + 0.05f * sin(TAU * t * 4), -1f, colors.halo), Triple(1f + 0.08f * k, 1f, colors.sun))) {
                                rotate(turn * (360f * t + 80f * k), c) { scale(grow, c) { translate(c.x - r, c.y - r) { drawPath(sun, color) } } }
                            }
                        } else {
                            stars(t, colors.star, now.clouds)
                            val z = r * 2 / 24f
                            drawCircle(colors.moonHalo, r * (1.5f + 0.04f * sin(TAU * t * 3)), c)
                            rotate(-8f + 5f * sin(TAU * t * 2) + 25f * k, c) { translate(c.x - r, c.y - r) { scale(z, Offset.Zero) { drawPath(MoonPath, colors.moon) } } }
                        }
                    }
                    if (now.thunder) {
                        val f = max(flash(t), k.coerceIn(0f, 1f))
                        if (f > 0f) {
                            drawRect(colors.star.copy(alpha = 0.16f * f))
                            val z = r / 6f
                            translate(size.width * 0.72f - 12 * z, size.height * 0.34f - 11 * z) { scale(z, Offset.Zero) { drawPath(BoltPath, colors.sun.copy(alpha = f)) } }
                        }
                    }
                    if (now.fall != Fall.None) falling(now, drops, t, lean, colors)
                    if (now.clouds >= 0.25f) {
                        val n = if (now.clouds > 0.9f) 3 else if (now.clouds > 0.5f) 2 else 1
                        val spots = listOf(Triple(0.80f, 0.42f, 1.15f), Triple(0.56f, 0.24f, 0.8f), Triple(0.95f, 0.20f, 0.95f))
                        for (i in n - 1 downTo 0) {
                            val (x, y, z) = spots[i]
                            val w = r * 2.3f * z
                            val dx = sin(TAU * (t * (2 + i) + i * 0.3f)) * size.width * (0.02f + 0.03f * lean) + k * w * 0.12f * (if (i == 1) -1 else 1)
                            translate(size.width * x + dx - w / 2, size.height * y - w * 0.55f) {
                                scale(w / 24f, Offset.Zero) { drawPath(CloudPath, if (i == 0) colors.front else colors.back) }
                            }
                        }
                    }
                    if (now.fog) for (i in 0..4) {
                        val w = size.width * (0.45f + 0.35f * noise(i))
                        val x = size.width * (0.3f + 0.1f * i % 0.5f) + sin(TAU * (t * (1 + i % 3) + noise(i + 9))) * size.width * 0.12f
                        val h = 14.dp.toPx()
                        drawRoundRect((if (i % 2 == 0) colors.front else colors.back).copy(alpha = 0.75f), Offset(x, size.height * (0.1f + 0.1f * i)), Size(w, h), CornerRadius(h))
                    }
                }
            },
        )
    }
}

private fun DrawScope.stars(t: Float, color: Color, clouds: Float) {
    val n = (16 * (1 - clouds)).toInt()
    for (i in 0 until n) {
        val twinkle = 0.35f + 0.3f * sin(TAU * (t * (6 + i % 5) + noise(i)))
        drawCircle(color.copy(alpha = twinkle), (1.2f + 1.2f * noise(i + 40)).dp.toPx(), Offset(size.width * (0.38f + 0.6f * noise(i + 3)), size.height * 0.62f * noise(i + 77)))
    }
}

private fun DrawScope.falling(sky: Sky, count: Int, t: Float, lean: Float, colors: SoftColors) {
    val top = size.height * 0.28f
    val room = size.height - top + 20.dp.toPx()
    val slant = 0.12f + 0.5f * lean
    for (i in 0 until count) {
        val snow = sky.fall == Fall.Snow || sky.fall == Fall.Sleet && i % 2 == 0
        val turns = if (snow) 5 + i % 4 else 34 + i % 14
        val p = frac(t * turns + noise(i))
        val y = top + p * room
        // Under the clouds, on the side the text leaves free, thinner towards the edges
        val x = size.width * (0.42f + 0.62f * noise(i + 200)) - slant * p * room * 0.5f
        val a = min(1f, min(p * 5, (1 - p) * 4)) * ((x / size.width - 0.4f) / 0.2f).coerceIn(0.15f, 1f)
        if (snow) {
            val sway = sin(TAU * (t * 9 + noise(i + 5))) * 8.dp.toPx()
            drawCircle(colors.snow.copy(alpha = a), (2f + 2.2f * noise(i + 7)).dp.toPx(), Offset(x + sway, y))
        } else {
            val l = (9 + 9 * sky.amount).dp.toPx()
            drawLine(colors.fall.copy(alpha = 0.7f * a), Offset(x, y), Offset(x - slant * l, y + l), 2.5.dp.toPx(), StrokeCap.Round)
        }
    }
}
