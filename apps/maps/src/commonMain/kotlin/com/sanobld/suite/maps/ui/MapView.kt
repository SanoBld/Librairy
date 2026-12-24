package com.sanobld.suite.maps.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
    var size by mutableStateOf(Size.Zero)

    fun moveByHand(next: Camera) {
        follow = false
        camera = next
    }

    fun zoom(factor: Float, density: Float, around: Offset = Offset(size.width / 2, size.height * camera.anchorY)) {
        camera = camera.zoomed(factor, around, size, density)
    }
}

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
    /** Degrees the map leans back, as seen from behind the car. */
    tilt: Float = 0f,
) {
    val lean by animateFloatAsState(tilt, spring(dampingRatio = 0.9f, stiffness = 120f))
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
                    onDoubleTap = { state.zoom(2f, density, it) },
                    onLongPress = { hold(state.camera.toPoint(it, state.size, density)) },
                    onTap = { at ->
                        val hit = if (lean == 0f) renderer.spotAt(at) else null
                        if (hit != null) spot(hit) else tap(state.camera.toPoint(at, state.size, density))
                    },
                )
            }
            .pointerInput(state) {
                // Drag and pinch; a move smaller than the slop stays a tap
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var moved = Offset.Zero
                    var moving = false
                    var turned = 0f
                    do {
                        val event = awaitPointerEvent()
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        // Two fingers turn the map, once they have turned enough to mean it
                        val rotation = event.calculateRotation()
                        turned += rotation
                        moved += pan
                        if (!moving && (moved.getDistance() > viewConfiguration.touchSlop || zoom != 1f)) moving = true
                        val turning = abs(turned) > 14f && rotation != 0f
                        if (moving && (pan != Offset.Zero || zoom != 1f || turning)) {
                            var camera = state.camera.panned(pan, state.size, density)
                            if (turning) camera = camera.rotated(-rotation.toDouble(), event.calculateCentroid(), state.size, density)
                            if (zoom != 1f) camera = camera.zoomed(zoom, event.calculateCentroid(), state.size, density)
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
                    Key.Plus, Key.Equals, Key.NumPadAdd -> state.camera = state.camera.copy(zoom = (state.camera.zoom + 1).coerceAtMost(19.0))
                    Key.Minus, Key.NumPadSubtract -> state.camera = state.camera.copy(zoom = (state.camera.zoom - 1).coerceAtLeast(3.0))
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
