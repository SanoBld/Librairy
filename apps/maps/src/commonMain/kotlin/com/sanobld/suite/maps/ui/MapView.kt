package com.sanobld.suite.maps.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.inset
import com.sanobld.suite.maps.map.Lens
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.ui.graphics.ImageBitmap
import com.sanobld.suite.maps.map.SpotHit
import kotlin.math.abs
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.toSize
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.TileStore
import com.sanobld.suite.maps.map.Camera
import com.sanobld.suite.maps.map.MapColors
import com.sanobld.suite.maps.map.MapRenderer
import com.sanobld.suite.maps.map.Overlay
import com.sanobld.suite.maps.map.TileData

/** Where the map looks, kept while the app runs. */
class MapState(start: Camera) {
    var camera by mutableStateOf(start)
    /** The camera follows the person until the map is moved by hand. */
    var follow by mutableStateOf(true)
    /** The map turns with the phone. */
    var headingUp by mutableStateOf(false)
    /** Degrees the map leans back, as seen from behind. */
    var tilt by mutableFloatStateOf(0f)
    var size by mutableStateOf(Size.Zero)

    /** A move in progress towards another view. */
    internal class Flight(val to: Camera, val millis: Int, val steady: Boolean)
    internal var flight by mutableStateOf<Flight?>(null)

    fun jump(next: Camera) {
        flight = null
        camera = next
    }

    /**
     * Glides to [to]. [steady] keeps one speed, to chain the fixes of a moving car. A view too far to be crossed
     * without streaking over the whole map is shown at once.
     */
    fun fly(to: Camera, millis: Int = 600, steady: Boolean = false, density: Float = 1f) {
        val from = camera.toScreen(to.center, size, density)
        val screens = (from - Offset(size.width / 2, size.height * camera.anchorY)).getDistance() / size.maxDimension.coerceAtLeast(1f)
        if (size == Size.Zero || screens > 3f) jump(to) else flight = Flight(to, millis, steady)
    }

    fun moveByHand(next: Camera) {
        follow = false
        headingUp = false
        jump(next)
    }

    fun zoom(factor: Float, density: Float, around: Offset = Offset(size.width / 2, size.height * camera.anchorY)) {
        val next = camera.zoomed(factor, around, size, density)
        follow = false
        headingUp = false
        fly(next, 250, density = density)
    }
}

/** The most the map leans back. */
const val MAX_TILT = 55f

@Composable
fun MapView(
    state: MapState,
    tiles: TileStore<TileData>,
    colors: MapColors,
    overlay: Overlay,
    buildings: Boolean,
    onTap: (LatLon) -> Unit,
    onLongPress: (LatLon) -> Unit,
    modifier: Modifier = Modifier,
    pictures: TileStore<ImageBitmap>? = null,
    marks: Boolean = true,
    onSpot: (SpotHit) -> Unit = {},
) {
    val lean by animateFloatAsState(state.tilt, spring(dampingRatio = 1f, stiffness = 200f))
    val flight = state.flight
    LaunchedEffect(flight) {
        if (flight == null) return@LaunchedEffect
        val from = state.camera
        animate(0f, 1f, animationSpec = tween(flight.millis, easing = if (flight.steady) LinearEasing else FastOutSlowInEasing)) { t, _ ->
            if (state.flight === flight) state.camera = from.towards(flight.to, t)
        }
    }
    // Where the finger is on the flat map that is drawn
    fun flat(at: Offset) = if (state.tilt == 0f) at else Lens(state.tilt, state.size, state.camera.anchorY).unproject(at)
    val measurer = rememberTextMeasurer()
    val renderer = remember(measurer) { MapRenderer(measurer) }
    val version by tiles.version.collectAsState()
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onLongPress)
    val label = tx("maps_map")
    var again by remember { mutableIntStateOf(0) }
    val spot by rememberUpdatedState(onSpot)
    val arrived = pictures?.version?.collectAsState()?.value

    Canvas(
        modifier
            .clipToBounds()
            .graphicsLayer()
            .semantics { contentDescription = label }
            .onSizeChanged { state.size = it.toSize() }
            .pointerInput(state) {
                detectTapGestures(
                    onDoubleTap = { state.zoom(2f, density, flat(it)) },
                    onLongPress = { hold(state.camera.toPoint(flat(it), state.size, density)) },
                    onTap = { at ->
                        val on = flat(at)
                        // The marks are recorded on the area drawn, which starts before the screen when leaned
                        val origin = if (state.tilt == 0f) Offset.Zero else Lens(state.tilt, state.size, state.camera.anchorY).area.topLeft
                        val hit = renderer.spotAt(on - origin)
                        if (hit != null) spot(hit) else tap(state.camera.toPoint(on, state.size, density))
                    },
                )
            }
            .pointerInput(state) {
                // Drag and pinch; a move smaller than the slop stays a tap. Two fingers side by side going up
                // or down together lean the map.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var moved = Offset.Zero
                    var moving = false
                    var turned = 0f
                    var zoomed = 1f
                    var leaning: Boolean? = null
                    do {
                        val event = awaitPointerEvent()
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        // Two fingers turn the map, once they have turned enough to mean it
                        val rotation = event.calculateRotation()
                        turned += rotation
                        zoomed *= zoom
                        moved += pan
                        val down = event.changes.filter { it.pressed }
                        if (down.size == 2 && leaning == null && moved.getDistance() > viewConfiguration.touchSlop) {
                            val line = down[1].position - down[0].position
                            leaning = abs(line.y) < abs(line.x) * 0.6f && abs(moved.y) > abs(moved.x) * 1.8f &&
                                abs(turned) < 8f && abs(zoomed - 1f) < 0.08f
                        }
                        if (!moving && (moved.getDistance() > viewConfiguration.touchSlop || zoom != 1f)) moving = true
                        if (leaning == true) {
                            state.tilt = (state.tilt - pan.y / density * 0.35f).coerceIn(0f, MAX_TILT)
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        val turning = abs(turned) > 14f && rotation != 0f
                        if (moving && (pan != Offset.Zero || zoom != 1f || turning)) {
                            val center = flat(event.calculateCentroid())
                            // On a leaned map the finger moves the ground under it, farther where the ground is far
                            val drag = if (state.tilt == 0f) pan else flat(event.calculateCentroid()) - flat(event.calculateCentroid() - pan)
                            var camera = state.camera.panned(drag, state.size, density)
                            if (turning) camera = camera.rotated(-rotation.toDouble(), center, state.size, density)
                            if (zoom != 1f) camera = camera.zoomed(zoom, center, state.size, density)
                            state.moveByHand(camera)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(state) {
                // Mouse wheel on computers
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.firstOrNull() ?: continue
                        val steps = change.scrollDelta.y.coerceIn(-3f, 3f)
                        if (steps != 0f) state.zoom(if (steps < 0) 1f - steps * 0.35f else 1f / (1f + steps * 0.35f), density, change.position)
                        change.consume()
                    }
                }
            }
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                val d = state.size.minDimension / 6
                fun pan(x: Float, y: Float) = state.moveByHand(state.camera.panned(Offset(x, y), state.size, 1f))
                when (it.key) {
                    Key.DirectionLeft -> pan(d, 0f)
                    Key.DirectionRight -> pan(-d, 0f)
                    Key.DirectionUp -> pan(0f, d)
                    Key.DirectionDown -> pan(0f, -d)
                    Key.Plus, Key.Equals, Key.NumPadAdd -> state.zoom(2f, 1f)
                    Key.Minus, Key.NumPadSubtract -> state.zoom(0.5f, 1f)
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable(),
    ) {
        version // Drawn again when a tile arrives
        arrived
        again // and while some pictures are being refreshed
        if (size.width > 0) {
            if (lean < 0.5f) with(renderer) { draw(state.camera, tiles, colors, overlay, buildings, pictures, marks) }
            else {
                val lens = Lens(lean, size, state.camera.anchorY)
                val area = lens.area
                drawIntoCanvas { it.save(); it.concat(lens.matrix) }
                // A larger flat map than the screen, then leaned back: the far side of it fills the top
                inset(area.left, area.top, size.width - area.right, size.height - area.bottom) {
                    val camera = state.camera.copy(anchorY = (lens.pivot.y - area.top) / area.height, anchorX = (lens.pivot.x - area.left) / area.width)
                    with(renderer) { draw(camera, tiles, colors, overlay, buildings, pictures, marks) }
                }
                drawIntoCanvas { it.restore() }
                drawRect(
                    Brush.verticalGradient(listOf(colors.land, colors.land.copy(alpha = 0f)), 0f, size.height * 0.2f),
                    size = Size(size.width, size.height * 0.2f),
                )
            }
            if (renderer.pending) again++
        }
    }
}
