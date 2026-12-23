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
    if (LocalDesignStyle.current == DesignStyle.Nothing) DotSky(Sky.of(code), day, lean, loop, modifier)
    else SoftSky(Sky.of(code), day, lean, loop, modifier)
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

// ── Nothing ──

/** Steps of light a point can have: they are drawn together, step by step, so a big grid stays cheap. */
private const val STEPS = 6

@Composable
private fun DotSky(sky: Sky, day: Boolean, lean: Float, loop: State<Float>, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val reduced = LocalReducedMotion.current
    val haptic = rememberSkyHaptic(sky)
    val scope = rememberCoroutineScope()
    // What is on the grid, and what was there before: a change goes point by point, from the middle
    var shown by remember { mutableStateOf(sky to day) }
    var before by remember { mutableStateOf<Pair<Sky, Boolean>?>(null) }
    val change = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(sky, day, reduced) {
        if (shown != sky to day) {
            before = shown
            shown = sky to day
            change.snapTo(0f)
        }
        if (reduced) change.snapTo(1f) else change.animateTo(1f, tween(450))
        before = null
    }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val press = remember { Animatable(0f) }
    val touch = if (reduced) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            finger = down.position
            haptic()
            scope.launch { press.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 500f)) }
            do {
                val e = awaitPointerEvent()
                e.changes.firstOrNull()?.let { finger = it.position }
            } while (e.changes.any { it.pressed })
            scope.launch { press.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 120f)) }
        }
    }
    Box(
        modifier.then(touch).drawWithCache {
            val pitch = 8.dp.toPx()
            val cols = floor(size.width / pitch).toInt().coerceAtLeast(1)
            val rows = floor(size.height / pitch).toInt().coerceAtLeast(1)
            val left = (size.width - (cols - 1) * pitch) / 2
            val topPad = (size.height - (rows - 1) * pitch) / 2
            val lists = List(STEPS + 1) { ArrayList<Offset>(cols * rows / 4) }
            onDrawBehind {
                val t = loop.value
                val p = change.value
                val hold = press.value
                val old = before
                val (now, light) = shown
                lists.forEach { it.clear() }
                val reach = hypot(cols / 2f, rows / 2f)
                for (row in 0 until rows) for (col in 0 until cols) {
                    val at = Offset(left + col * pitch, topPad + row * pitch)
                    var v = dot(now, light, lean, col, row, cols, rows, t)
                    if (p < 1f) {
                        // 450 ms in all, 120 ms for each point, later as it is farther
                        val far = hypot(col - cols / 2f, row - rows / 2f) / reach
                        val mine = ((p * 450f - far * 330f) / 120f).coerceIn(0f, 1f)
                        val was = if (old == null) 0f else dot(old.first, old.second, lean, col, row, cols, rows, t)
                        v = was + (v - was) * mine
                    }
                    if (hold > 0.01f) {
                        val d = (at - finger).getDistance() / pitch
                        v = max(v, hold * exp(-d * d / 14f))
                    }
                    lists[(v * STEPS).toInt().coerceIn(0, STEPS)].add(at)
                }
                for (i in 0..STEPS) if (lists[i].isNotEmpty()) {
                    val a = if (i == 0) 0.11f else 0.11f + 0.89f * i / STEPS
                    drawPoints(lists[i], PointMode.Points, ink.copy(alpha = a), pitch * (0.5f + 0.22f * i / STEPS), StrokeCap.Round)
                }
            }
        },
    )
}

/** Light of one point of the grid, 0 to 1. */
private fun dot(sky: Sky, day: Boolean, lean: Float, col: Int, row: Int, cols: Int, rows: Int, t: Float): Float {
    val x = col - cols / 2f
    val y = row - rows / 2f
    val unit = min(rows / 2f, cols / 3f)
    var v = 0f
    val clouded = sky.clouds >= 0.25f
    if (sky.open) {
        val cx = if (clouded) unit * 0.55f else 0f
        val cy = if (clouded) -unit * 0.3f else 0f
        val d = hypot(x - cx, y - cy)
        val r = unit * (if (clouded) 0.42f else 0.5f)
        if (day) {
            if (d <= r) v = 1f
            else {
                // Rays: rings of points that leave the disc and fade
                val wave = 0.5f + 0.5f * sin(TAU * (d / 4f - t * 16))
                val a = kotlin.math.atan2(y - cy, x - cx) / TAU * 12 + t * 2
                val ray = if (frac(a + 12) < 0.5f) 1f else 0f
                v = ray * wave * (1f - (d - r) / (unit * 0.75f)).coerceIn(0f, 1f) * 0.8f
            }
        } else {
            val bite = hypot(x - cx - r * 0.55f, y - cy - (-r * 0.35f))
            if (d <= r && bite > r * 0.85f) v = 1f
            else if (d > r + 1.5f && noise(col * 71 + row * 193) > 0.965f) {
                v = 0.35f + 0.55f * (0.5f + 0.5f * sin(TAU * (t * (8 + (col + row) % 5) + noise(col + row * 7))))
            }
        }
    }
    val drift = sin(TAU * t * 3) * (1f + 2.5f * lean)
    val high = if (sky.fall != Fall.None || sky.thunder) unit * 0.35f else 0f
    if (clouded || sky.fog) {
        val u = (x - drift) / unit
        val w = (y + high) / unit
        if (sky.fog) {
            val band = sin(TAU * (y / 5f)) > 0.2f && abs(w) < 0.8f
            if (band) v = max(v, (0.35f + 0.5f * sin(TAU * (x / 26f + t * (if ((row / 5) % 2 == 0) 4 else -3)))).coerceIn(0f, 1f) * (1f - abs(u) / 1.7f).coerceIn(0f, 1f))
        } else {
            val inside = max(
                max(0.42f - hypot(u - 0.05f, w + 0.05f), 0.32f - hypot(u + 0.45f, w - 0.12f)),
                max(0.30f - hypot(u - 0.52f, w - 0.14f), min(0.75f - abs(u - 0.03f), 0.16f - abs(w - 0.28f))),
            )
            // The cloud hides the sun behind it: a dark edge, then points that breathe
            if (inside > 0f) v = 0.62f + 0.2f * sin(TAU * (t * 5 + u * 0.6f))
            else if (inside > -1.4f / unit) v = 0f
        }
    }
    val base = -high + unit * 0.52f
    if (sky.thunder && y > base - 1) {
        // A broken line under the cloud
        val along = (y - base) / (rows / 2f - base)
        val line = unit * (0.1f - 0.35f * along + (if (along in 0.35f..0.55f) 0.3f else 0f))
        if (along in 0f..0.95f && abs(x - line) < 1f) v = max(v, flash(t))
    }
    if (sky.fall != Fall.None && y > base) {
        val slant = floor((y - base) * lean * 0.6f).toInt()
        val lane = col + slant
        val snow = sky.fall == Fall.Snow || sky.fall == Fall.Sleet && lane % 2 == 0
        val edge = abs(x) < unit * 0.95f
        if (edge && noise(lane * 31 + 7) < 0.25f + 0.55f * sky.amount) {
            val room = rows / 2f - base + 4
            val head = frac(t * (if (snow) 9 + lane.mod(3) else 38 + lane.mod(9)) + noise(lane)) * room + base
            val behind = head - y
            val tail = if (snow) 1f else 2f + 2f * sky.amount
            if (behind >= 0f && behind < tail) v = max(v, if (snow) 1f else 1f - behind / ceil(tail) * 0.7f)
        }
    }
    return v.coerceIn(0f, 1f)
}
