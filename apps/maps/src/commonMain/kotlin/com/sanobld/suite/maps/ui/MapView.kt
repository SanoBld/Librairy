package com.sanobld.suite.maps.ui

import androidx.compose.material3.MaterialTheme
import com.sanobld.suite.maps.map.MapFilter
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.map.Sample
import com.sanobld.suite.maps.map.Motion
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameNanos
import com.sanobld.suite.maps.data.distance
import kotlinx.coroutines.Dispatchers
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
    /** The town around is a big one, as counted by the last drawing: not observed, only asked. */
    var dense = false
    var size by mutableStateOf(Size.Zero)

    /** A move in progress towards another view. */
    internal class Flight(val to: Camera, val millis: Int, val steady: Boolean)
    internal var flight by mutableStateOf<Flight?>(null)

    /** While the map follows, its centre is the arrow as drawn. */
    internal var pin: LatLon? = null

    /** Whether the camera is following something that moves. */
    internal var chasing by mutableStateOf(false)
    private var chase: Chase? = null

    /**
     * Follows [to], which moves again in about [seconds]: the centre glides at one speed, while the zoom and the
     * direction turn like on a spring, which never starts nor stops with a jolt.
     */
    fun follow(to: Camera, seconds: Float, density: Float) {
        val away = (camera.toScreen(to.center, size, density) - Offset(size.width * camera.anchorX, size.height * camera.anchorY)).getDistance()
        if (size == Size.Zero || away > size.maxDimension * 3) return jump(to)
        // A glide is under way: the next position will take over where it lands
        if (flight != null) return
        if (!chasing && (away > size.minDimension * 0.3f || abs(to.zoom - camera.zoom) > 0.8)) return fly(to, 800, density = density)
        chase = (chase?.takeIf { chasing } ?: Chase()).also { it.aim(camera.center, to, seconds, camera.zoom) }
        chasing = true
    }

    /** One frame of [follow], [dt] seconds after the one before. */
    internal fun step(dt: Float) {
        val c = chase ?: return
        camera = c.step(camera, dt)
        pin?.let { camera = camera.copy(center = it) }
        if (c.done(camera)) chasing = false
    }

    fun jump(next: Camera) {
        chasing = false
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
        chasing = false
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
        fly(next, 420, density = density)
    }
}

/** A camera on its way to a target that keeps moving. */
internal class Chase {
    private lateinit var from: LatLon
    private lateinit var to: Camera
    private var elapsed = 0f
    private var span = 1f
    private var zoom = 0.0
    private var zoomFrom = Double.NaN
    private var turn = 0.0
    private var x = 0.0
    private var y = 0.0

    fun aim(start: LatLon, target: Camera, seconds: Float, startZoom: Double) {
        // Where the ramp of the zoom stands, so that a new position carries it on without a halt
        zoomFrom = if (zoomFrom.isNaN()) startZoom else ramp(elapsed / span)
        from = start
        to = target
        elapsed = 0f
        span = seconds.coerceIn(0.3f, 2f)
    }

    private fun ramp(t: Float) = zoomFrom + (to.zoom - zoomFrom) * t.coerceIn(0f, 1f)

    /** A spring with no bounce: the speed of [value] towards [target] after [dt]. */
    private fun spring(value: Double, target: Double, speed: Double, dt: Float, stiff: Double = 5.0) =
        speed + (stiff * stiff * (target - value) - 2 * stiff * speed) * dt

    fun step(now: Camera, dt: Float): Camera {
        elapsed += dt
        val t = (elapsed / span).coerceAtMost(1f).toDouble()
        var camera = now
        // Small steps keep the springs steady when a frame is late
        var left = dt.coerceAtMost(0.2f)
        while (left > 0f) {
            val h = left.coerceAtMost(1f / 60)
            left -= h
            // The zoom goes at one speed from a position to the next, the spring only rounding its corners
            zoom = spring(camera.zoom, ramp(elapsed / span), zoom, h, stiff = 6.0)
            val off = (to.bearing - camera.bearing + 540) % 360 - 180
            turn = spring(0.0, off, turn, h)
            x = spring(camera.anchorX.toDouble(), to.anchorX.toDouble(), x, h)
            y = spring(camera.anchorY.toDouble(), to.anchorY.toDouble(), y, h)
            camera = camera.copy(
                zoom = camera.zoom + zoom * h, bearing = (camera.bearing + turn * h + 360) % 360,
                anchorX = (camera.anchorX + x * h).toFloat(), anchorY = (camera.anchorY + y * h).toFloat(),
            )
        }
        val c = to.center
        return camera.copy(center = LatLon(from.lat + (c.lat - from.lat) * t, from.lon + (c.lon - from.lon) * t))
    }

    fun done(now: Camera) = elapsed >= span && abs(now.zoom - to.zoom) < 0.005 && abs((to.bearing - now.bearing + 540) % 360 - 180) < 0.1 &&
        abs(now.anchorX - to.anchorX) < 0.002f && abs(now.anchorY - to.anchorY) < 0.002f
}

/**
 * Whether a frame at [now] is drawn when one only every [gap] nanoseconds is wanted. Every loop counts from the
 * same clock: two of them never draw on alternate frames, which would undo the saving.
 */
internal fun due(now: Long, last: Long, gap: Long) = gap == 0L || last <= 0L || now / gap != last / gap

/** Material 3 "emphasized": leaves quickly, lands softly. */
private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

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
    flow: TileStore<ImageBitmap>? = null,
    /** Metres per second of the position. */
    speed: Double = 0.0,
    /** The route followed and the metres done on it. */
    guided: Pair<Route, Double>? = null,
    /** Half the frames, to spare the battery. */
    calm: Boolean = false,
    raised: Boolean = true,
    /** Buildings laid flat by themselves in big towns. */
    adaptive: Boolean = false,
    hidden: Set<MapFilter> = emptySet(),
) {
    // While following, it leans at one speed from a position to the next, like the zoom
    val lean by animateFloatAsState(state.tilt, if (state.chasing) tween(1100, easing = LinearEasing) else spring(dampingRatio = 1f, stiffness = 200f))
    val flight = state.flight
    LaunchedEffect(flight) {
        if (flight == null) return@LaunchedEffect
        val from = state.camera
        animate(0f, 1f, animationSpec = tween(flight.millis, easing = if (flight.steady) LinearEasing else Emphasized)) { t, _ ->
            if (state.flight === flight) state.camera = from.towards(flight.to, t)
        }
        if (state.flight === flight) state.flight = null
    }
    // A moving map is drawn 60 times a second at most, also on screens that could do twice that: the eye sees
    // little more and the battery pays for each drawing. Half of it when sparing. Slightly above 60 (and 30),
    // so that a 60 Hz screen keeps every frame it should.
    val gap = 1_000_000_000L / if (calm) 31 else 62
    LaunchedEffect(state.chasing, gap) {
        var last = -1L
        while (state.chasing) withFrameNanos { now ->
            if (!due(now, last, gap)) return@withFrameNanos
            state.step(if (last < 0) 1f / 60 else (now - last) / 1e9f)
            last = now
        }
    }
    // Where the finger is on the flat map that is drawn
    fun lens(degrees: Float) = if (degrees < 0.5f) null else Lens(degrees, state.size, state.camera.anchorY, state.camera.anchorX)
    fun flat(at: Offset) = lens(lean)?.unproject(at) ?: at
    val measurer = rememberTextMeasurer()
    val worker = remember { Dispatchers.Default.limitedParallelism(1) }
    val scope = rememberCoroutineScope()
    val renderer = remember(measurer) { MapRenderer(measurer, scope, worker) }
    renderer.signStyle = MaterialTheme.typography.titleSmall
    // The position is carried forward at each frame between two fixes, and the map with it while it follows
    val motion = remember { Motion() }
    var me by remember { mutableStateOf(overlay.me) }
    var facing by remember { mutableStateOf(overlay.heading) }
    val sample = overlay.me?.let { Sample(it, overlay.heading, speed, guided?.first, guided?.second ?: 0.0) }
    LaunchedEffect(sample) {
        if (sample == null) {
            me = null
            state.pin = null
            return@LaunchedEffect
        }
        motion.take(sample)
        var drawnAt = 0L
        do {
            withFrameNanos { nanos ->
                if (!due(nanos, drawnAt, gap)) return@withFrameNanos
                drawnAt = nanos
                val pose = motion.at(nanos) ?: return@withFrameNanos
                me = pose.point
                facing = pose.heading
            }
        } while (!motion.still)
    }
    val pinned = overlay.meCentered
    LaunchedEffect(me, pinned, state.follow) {
        state.pin = me.takeIf { pinned && state.follow }
        val at = state.pin ?: return@LaunchedEffect
        // A glide towards the person ends before the map sticks to them
        if (state.flight == null && distance(state.camera.center, at) < 200) state.camera = state.camera.copy(center = at)
    }
    var doubt by remember { mutableFloatStateOf(overlay.accuracy) }
    if (overlay.accuracy > 25f && !overlay.arrow) doubt = overlay.accuracy
    val halo by animateFloatAsState(if (overlay.accuracy > 25f && !overlay.arrow) 1f else 0f, tween(600))
    val version by tiles.version.collectAsState()
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onLongPress)
    val label = tx("maps_map")
    var again by remember { mutableIntStateOf(0) }
    // A destination chosen drops onto the map and sends a ring around it
    val drop = remember { Animatable(1f) }
    val ring = remember { Animatable(1f) }
    LaunchedEffect(overlay.destination) {
        if (overlay.destination == null) return@LaunchedEffect
        drop.snapTo(0f)
        ring.snapTo(0f)
        launch { ring.animateTo(1f, tween(900, delayMillis = 150, easing = LinearOutSlowInEasing)) }
        drop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 320f))
    }
    val spot by rememberUpdatedState(onSpot)
    val arrived = pictures?.version?.collectAsState()?.value
    val moving = flow?.version?.collectAsState()?.value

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
                        val hit = renderer.spotAt(at)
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
                            val drag = if (lean < 0.5f) pan else flat(event.calculateCentroid()) - flat(event.calculateCentroid() - pan)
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
        moving
        again
        if (size.width > 0) {
            val lens = lens(lean)
            val shown = overlay.copy(me = me, heading = facing, drop = drop.value, ring = ring.value, accuracy = doubt, halo = halo)
            with(renderer) { draw(state.camera, tiles, colors, shown, buildings, pictures, marks, lens, flow, raised, hidden, solid = !calm, adaptive = adaptive); state.dense = renderer.dense }
            if (renderer.fading && !calm) again++
            // The far side of a leaned map fades into the sky
            if (lens != null) drawRect(
                Brush.verticalGradient(listOf(colors.land, colors.land.copy(alpha = 0f)), 0f, size.height * 0.2f),
                size = Size(size.width, size.height * 0.2f), alpha = (lean / 20f).coerceAtMost(1f),
            )
        }
    }
}
