package com.sanobld.suite.maps.map

import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.VectorGroup
import com.sanobld.suite.maps.data.Travel
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.geometry.RoundRect
import kotlin.time.TimeSource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.abs
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.Icons
import com.sanobld.suite.maps.data.between
import com.sanobld.suite.maps.data.project
import com.sanobld.suite.maps.ui.icon
import com.sanobld.suite.maps.data.EventKind
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontStyle
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.latAt
import com.sanobld.suite.maps.data.lonAt
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.TileId
import com.sanobld.suite.maps.data.TileStore
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** What is drawn over the map. */
data class Overlay(
    /** The routes, and which one is chosen. The others are grey. */
    val routes: List<List<LatLon>> = emptyList(),
    val chosen: Int = 0,
    /** Point of the chosen route where the person is: before it, the route is faded. */
    val passed: Int = 0,
    val destination: LatLon? = null,
    val stops: List<LatLon> = emptyList(),
    /** What each stop is (the key of its PlaceKind, empty when unknown), for the sign drawn on it. */
    val stopKinds: List<String> = emptyList(),
    /** Home, work, favourites and contacts, each with its own sign. */
    val people: List<PersonPin> = emptyList(),
    val me: LatLon? = null,
    val heading: Double? = null,
    val accuracy: Float = 0f,
    /** How much the circle of doubt shows, from 0 to 1. */
    val halo: Float = 1f,
    /** The other cars of a convoy, each with its colour and, if wanted, the way it takes. */
    val cars: List<CarPin> = emptyList(),
    /** While guiding: one's own places are only hinted at. */
    val quiet: Boolean = false,
    /** The shape of the position while moving: arrow | chevron | dot */
    val puck: String = "arrow",
    /** The position is drawn as an arrow, for guidance. */
    val arrow: Boolean = false,
    /** Where the car was left. */
    val parked: LatLon? = null,
    /** Places of a search around. */
    val found: List<LatLon> = emptyList(),
    /** A trip by public transport: each part with the colour of its line, null on foot. */
    val legs: List<Pair<List<LatLon>, Color?>> = emptyList(),
    /** The parts of the route in a zone de danger. */
    val zones: List<List<LatLon>> = emptyList(),
    /** Stretches of the route where traffic crawls. */
    val jams: List<List<LatLon>> = emptyList(),
    /** Indices of the chosen route where each stretch ends, when there are stops. */
    val cuts: List<Int> = emptyList(),
    /** The time of each route offered, written on it. */
    val labels: List<Pair<LatLon, String>> = emptyList(),
    /** The position is where the camera looks: it stays still while the map glides under it. */
    val meCentered: Boolean = false,
    /** Ends of the road events on the way. */
    val events: List<LatLon> = emptyList(),
    val eventKinds: List<EventKind> = emptyList(),
    /** The part of the route where the next turn is made, drawn as an arrow. */
    val turn: List<LatLon> = emptyList(),
    /** The road the next turn leads to and where, written in a bubble. */
    val turnName: String = "",
    /** The arrow of that turn, shown beside the name. */
    val turnPicture: ImageVector? = null,
    /** Or how far that turn is. */
    val turnDistance: String = "",
    /** Points of the road the turn leads to, the best to name first. */
    val turnRoad: List<LatLon> = emptyList(),
    /** What of the screen is under the panels, in pixels: nothing is written there. */
    val clearTop: Float = 0f,
    val clearBottom: Float = 0f,
    val clearEnd: Float = 0f,
    val clearStart: Float = 0f,
    /** The destination dropping into place: its size, and the ring it sends out, from 0 to 1. */
    val drop: Float = 1f,
    val ring: Float = 1f,
)

/** A mark of the map that can be touched. */
/** Another car of the convoy on the map. */
data class CarPin(val id: String, val name: String, val point: LatLon, val heading: Double?, val color: Color, val way: List<LatLon> = emptyList())

/** Own places too close to be drawn apart. */
internal class PinGroup(val pins: List<PersonPin>)

data class SpotHit(val name: String, val kind: PlaceKind?, val point: LatLon)

enum class PinKind { Home, Work, Favorite, Contact }

/** A place of one's own: [name] is short, a first name for a contact. */
data class PersonPin(
    val name: String, val point: LatLon, val kind: PinKind,
    /** Chosen by the person for a kept place. */
    val icon: ImageVector? = null, val color: Color? = null,
)

/** The wavy circle of Material You, of radius 1. */
internal val cookiePath by lazy { Path().apply {
    for (i in 0..72) {
        val a = i * kotlin.math.PI / 36
        val r = 1.04 + 0.07 * kotlin.math.cos(9 * a)
        val x = (r * kotlin.math.cos(a)).toFloat()
        val y = (r * kotlin.math.sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
} }

/** The most squares drawn at once; the stores of tiles hold more. */
/** The colour of a zone de danger, on the map and in its banner. */
internal val DangerTint = Color(0xFFE9595F)

private const val MOST_CELLS = 90
private const val MOST_SOLIDS = 700
/** So near that walls of one stand in front of the roof of another: each is drawn on its own. */
private const val ONE_BY_ONE = 70
/** How far buildings stand, as the depth of the lens (1 at the pivot): never closer than this. */
private const val LEAST_REACH = 1.08f
private const val MOST_REACH = 2.6f

private const val GLASS_HOLD = 900L
/** Buildings per square kilometre round the camera: above, a big town, laid flat; below the second, stood up again. */
private const val DENSE_TOWN = 800f
private const val OPEN_COUNTRY = 600f
private const val DENSITY_RADIUS = 260.0
/** How long buildings take to rise or to lie down. */
private const val RISE_MILLIS = 900f
/** A little taller than life, so that the volumes read from a car. */
private const val BUILDING_RISE = 1.35f

/**
 * Draws the map. Keeps the pictures of the ground and the names from one frame to the next. With a [scope], the
 * ground is drawn into its pictures away from the screen's thread, so that a move never waits for it.
 */
class MapRenderer(
    private val measurer: TextMeasurer,
    private val scope: CoroutineScope? = null,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
    /** For those who draw outside a composition: a picture is ready. */
    private val onReady: () -> Unit = {},
) {
    private val glyphs = HashMap<PlaceKind, Path>()
    private val eventGlyphs = HashMap<EventKind, Path>()
    private val hits = ArrayList<Pair<Rect, SpotHit>>()
    private val names = Names(measurer)
    private val peopleFade = Fader<PinGroup> { it.pins.first().point }
    private val parkedFade = Fader<LatLon> { it }
    private val carsFade = Fader<CarPin> { it.id }
    private val glide = Glide()
    private val started = TimeSource.Monotonic.markNow()
    private val foundFade = Fader<LatLon> { it }
    private val stopsFade = Fader<Pair<Int, LatLon>> { it }
    private val eventsFade = Fader<Pair<LatLon, EventKind?>> { it }

    /** Changes when a picture of the ground is ready: read it to be drawn again. */
    var ready by mutableIntStateOf(0)
        private set

    /** Names are still appearing: draw another frame. */
    val fading get() = names.fading || rising || posting || peopleFade.fading || parkedFade.fading || carsFade.fading || glide.moving || foundFade.fading || stopsFade.fading || eventsFade.fading

    /** The place marked under the finger, if there is one. */
    fun spotAt(at: Offset): SpotHit? = hits.lastOrNull { it.first.contains(at) }?.second

    fun DrawScope.draw(
        camera: Camera, tiles: TileStore<TileData>, colors: MapColors, overlay: Overlay, buildings: Boolean = true,
        /** Satellite pictures under the lines, in that mode. */
        pictures: TileStore<ImageBitmap>? = null,
        /** Marks of the shops, stations... */
        marks: Boolean = true,
        /** The map leaned back: the ground and what lies on it are seen through it, the names stay upright. */
        lens: Lens? = null,
        /** Live speeds of the roads. */
        flow: TileStore<ImageBitmap>? = null,
        /** Buildings stood up; flat otherwise. */
        raised: Boolean = true,
        hidden: Set<MapFilter> = emptySet(),
        /** Buildings with real walls on a leaned map; left flat to spare the battery. */
        solid: Boolean = true,
        /** Stood up in the open, laid flat in a big town where they would be too much. */
        adaptive: Boolean = false,
    ) {
        drawRect(colors.land)
        val built = buildings && MapFilter.Buildings !in hidden
        val alerts = MapFilter.Alerts !in hidden
        val able = solid && lens != null && camera.zoom >= 15.0 && colors.mode != MapMode.Satellite
        val area = lens?.area ?: Rect(0f, 0f, size.width, size.height)
        // Gliding with the position, the arrow sits still; anywhere else it stays on its place on the ground
        val me = overlay.me?.let { at ->
            val off = (camera.toScreen(at, size, density) - Offset(size.width * camera.anchorX, size.height * camera.anchorY)).getDistance()
            if (overlay.meCentered && off < 40 * density) camera.center else at
        }
        fun leaned(block: DrawScope.() -> Unit) {
            if (lens == null) block() else {
                drawIntoCanvas { it.save(); it.concat(lens.matrix) }
                block()
                drawIntoCanvas { it.restore() }
            }
        }
        val drawn = visibleCells(camera, lens).map { id -> id to source(tiles, id) }
        val held = drawn.mapNotNull { it.second }.distinctBy { it.first }
        if (!adaptive) dense = false
        else if (camera.zoom >= 14.0) density(camera, held)?.let { dense = it > if (dense) OPEN_COUNTRY else DENSE_TOWN }
        rising = false
        val moving = rise(able && built && raised && !dense)
        val standing = able && stature > 0f
        if (moving && able) rising = true
        leaned {
            if (colors.mode == MapMode.Satellite && pictures != null) satellite(camera, pictures, lens)
            ground(camera, drawn, colors, built, raised && !standing && !dense)
            if (flow != null && alerts) satellite(camera, flow, lens)
        }
        fun ways() = leaned {
            // Under one's own route: where the ways are the same, only ours is seen
            for (car in overlay.cars) if (car.way.size > 1) carWay(camera, car)
            routes(camera, overlay, colors, me)
            turnArrow(camera, overlay.turn, colors)
        }
        // The route lies on the ground and the buildings stand on it
        ways()
        if (standing && lens != null) {
            solids(camera, lens, area, held, colors)
            // Never lost behind a house: the way shows faintly through whatever stands on it
            leaned {
                seeThrough(camera, overlay, colors, stature)
                // Drawn again on top: nothing of the way may cover the manoeuvre
                turnArrow(camera, overlay.turn, colors)
            }
        }
        fun seen(p: LatLon): Offset {
            val flat = camera.toScreen(p, size, density)
            return lens?.project(flat) ?: flat
        }
        // Far behind the horizon of a leaned map, a point would come back upside down
        fun show(p: LatLon, block: DrawScope.(Offset) -> Unit) {
            val flat = camera.toScreen(p, size, density)
            if (lens == null || area.inflate(64f).contains(flat)) block(lens?.project(flat) ?: flat)
        }
        hits.clear()
        with(names) { draw(camera, lens, area, drawn.mapNotNull { it.second }.distinctBy { it.first }, colors, marks, (listOfNotNull(me, overlay.destination) + overlay.turn).map(::seen), hits, hidden) }
        // A place one is standing at would show through the position: left out while there
        val here = me?.let { camera.toScreen(it, size, density) }
        val own = if (MapFilter.Mine in hidden || camera.zoom < 12.5) emptyList() else overlay.people.filter { here == null || (camera.toScreen(it.point, size, density) - here).getDistance() > 30f * density }
        people(camera, lens, area, own, colors, overlay.quiet)
        for ((p, a) in parkedFade.frame(listOfNotNull(overlay.parked))) show(p) { at -> faded(a, at, 60f * density) { parked(at, colors) } }
        val cars = carsFade.frame(overlay.cars)
        glide.frame(cars.mapTo(HashSet()) { it.first.id })
        val now = started.elapsedNow().inWholeMilliseconds
        for ((told, a) in cars) {
            // Where the other car is on its way to what it last told, unless the map is kept calm
            val mark = if (solid) glide.at(told.id, told.point, told.heading, now) else Glide.Mark(told.point, told.heading)
            val car = told.copy(point = mark.point, heading = mark.heading)
            show(car.point) { at -> faded(a, at, 120f * density) { car(at, camera.toScreen(car.point, size, density), car, camera.bearing, colors, lens, overlay.puck, ::leaned) } }
        }
        for ((p, a) in foundFade.frame(overlay.found)) show(p) { at -> faded(a, at, 30f * density) { dot(at, 7f * density, colors.route, Color.White) } }
        for ((stop, a) in stopsFade.frame(overlay.stops.mapIndexed { i, p -> i to p })) show(stop.second) { at -> faded(a, at, 60f * density) { stopPin(at, overlay.stopKinds.getOrNull(stop.first).orEmpty(), colors) } }
        overlay.destination?.let { p ->
            show(p) { at ->
                if (overlay.ring < 1f) drawCircle(colors.marker.copy(alpha = 0.45f * (1f - overlay.ring)), (8f + 46f * overlay.ring) * density, at)
                scale(overlay.drop, overlay.drop, at) { pin(at, colors) }
            }
        }
        overlay.labels.forEachIndexed { i, (p, text) -> show(p) { label(it, text, i == overlay.chosen, colors) } }
        val events = if (alerts) overlay.events.mapIndexed { i, p -> p to overlay.eventKinds.getOrNull(i) } else emptyList()
        for ((e, a) in eventsFade.frame(events)) show(e.first) { at -> faded(a, at, 60f * density) { event(at, e.second) } }
        signpost(overlay, colors, camera, lens, area, ::seen, here = me?.let(::seen))
        me?.let { me(camera, it, overlay, colors, lens, ::leaned) }
    }

    /** The route ahead, drawn once more over the buildings, light enough for them to stay buildings. */
    private fun DrawScope.seeThrough(camera: Camera, overlay: Overlay, c: MapColors, strength: Float) {
        val route = overlay.routes.getOrNull(overlay.chosen).orEmpty()
        val from = overlay.passed.coerceIn(0, maxOf(0, route.size - 1))
        if (route.size - from < 2) return
        val ahead = Path()
        var last = Offset.Zero
        for (i in from..route.lastIndex) {
            val at = camera.toScreen(route[i], size, density)
            if (i == from) ahead.moveTo(at.x, at.y)
            else if ((at - last).getDistanceSquared() < 2f && i != route.lastIndex) continue
            else ahead.lineTo(at.x, at.y)
            last = at
        }
        drawPath(ahead, c.route.copy(alpha = 0.38f * strength), style = stroke(7f * density))
    }

    /**
     * The name of the road to take, on a board whose point touches that very road. The board stands beside it,
     * never over the way, the position or a panel; when there is no such room, nothing is written.
     */
    /** Where the chip of the next road stands and what it says, kept from one frame to the next. */
    private class Sign(val key: Any, val place: LatLon, val dx: Float, val dy: Float, val reach: Float) {
        var name = ""
        var far = ""
        var picture: ImageVector? = null
        val born = TimeSource.Monotonic.markNow()
        var cramped: TimeSource.Monotonic.ValueTimeMark? = null
        var gone: TimeSource.Monotonic.ValueTimeMark? = null
    }

    private var post: Sign? = null

    /** The chip is coming, going or about to move: draw again. */
    private var posting = false

    private fun DrawScope.signpost(overlay: Overlay, c: MapColors, camera: Camera, lens: Lens?, area: Rect, seen: (LatLon) -> Offset, here: Offset?) {
        posting = false
        val wanted = overlay.turnName.isNotEmpty() && overlay.turnRoad.isNotEmpty()
        val key: Any? = if (wanted) overlay.turnName to overlay.turnRoad.first() else null
        post?.let { kept ->
            if (kept.key != key && kept.gone == null) kept.gone = TimeSource.Monotonic.markNow()
            if (kept.gone?.let { it.elapsedNow().inWholeMilliseconds >= SIGN_FADE } == true) post = null
        }
        if (post == null && !wanted) return
        val room = Rect(overlay.clearStart + 6f * density, overlay.clearTop, size.width - overlay.clearEnd, size.height - overlay.clearBottom)
        // The way ahead as it shows on the screen
        val route = overlay.routes.getOrNull(overlay.chosen).orEmpty()
        val way by lazy {
            (overlay.passed.coerceAtLeast(0) until route.size).mapNotNull { i ->
                val flat = camera.toScreen(route[i], size, density)
                if (lens == null || area.inflate(64f).contains(flat)) lens?.project(flat) ?: flat else null
            }
        }
        val tail = 12f * density
        fun board(sign: Sign, tip: Offset): Rect {
            val written = sign(sign.name, c.onChip)
            val lead = lead(sign, c)
            val w = lead + written.size.width + 16f * density
            val h = maxOf(40f * density, written.size.height + 16f * density)
            val centre = Offset(tip.x + sign.dx * (w / 2 + tail * sign.reach), tip.y + sign.dy * (h / 2 + tail * sign.reach))
            return Rect(centre.x - w / 2, centre.y - h / 2, centre.x + w / 2, centre.y + h / 2)
        }
        fun free(board: Rect, margin: Float): Boolean {
            if (board.left < room.left || board.top < room.top || board.right > room.right || board.bottom > room.bottom) return false
            if (here != null && board.inflate(30f * density).contains(here)) return false
            val wide = board.inflate(margin)
            return (1 until way.size).none { crosses(way[it - 1], way[it], wide) }
        }
        fun fill(sign: Sign) {
            sign.name = overlay.turnName.let { if (it.length > 26) it.take(25) + "…" else it }
            sign.far = overlay.turnDistance
            sign.picture = overlay.turnPicture
        }
        if (post == null) {
            // Above first, then below, then the sides, then the corners further off
            search@ for (place in overlay.turnRoad) {
                if (!room.contains(seen(place))) continue
                for ((dx, dy) in SIGN_PLACES) for (reach in floatArrayOf(1f, 2f)) {
                    val sign = Sign(key!!, place, dx, dy, reach).also(::fill)
                    // A new place has some air round it, so that it is not lost at the next move
                    if (free(board(sign, seen(place)), 12f * density)) {
                        post = sign
                        break@search
                    }
                }
            }
        }
        val sign = post ?: return
        val leaving = sign.gone
        if (leaving == null) fill(sign)
        val tip = seen(sign.place)
        val board = board(sign, tip)
        if (leaving == null) {
            // It stays where it is through a passing lack of room: only a lasting one moves it
            if (free(board, 4f * density)) sign.cramped = null else {
                val since = sign.cramped ?: TimeSource.Monotonic.markNow().also { sign.cramped = it }
                if (since.elapsedNow().inWholeMilliseconds > SIGN_PATIENCE || !room.contains(tip)) sign.gone = TimeSource.Monotonic.markNow()
                posting = true
            }
        }
        val arrived = (sign.born.elapsedNow().inWholeMilliseconds / SIGN_FADE.toFloat()).coerceIn(0.05f, 1f)
        val left = sign.gone?.let { 1f - it.elapsedNow().inWholeMilliseconds / SIGN_FADE.toFloat() } ?: 1f
        val alpha = minOf(arrived, left).coerceIn(0f, 1f)
        if (alpha < 1f) posting = true
        faded(alpha, tip, board.width + 60f * density) {
            val written = sign(sign.name, c.onChip)
            chip(board, tip, c, sign.picture)
            if (sign.picture == null && sign.far.isNotEmpty()) {
                val far = sign(sign.far, c.onChipMark)
                val inset = 5f * density
                val pill = Size(far.size.width + 18f * density, board.height - inset * 2)
                drawRoundRect(c.chipMark, Offset(board.left + inset, board.top + inset), pill, CornerRadius(pill.height / 2))
                drawText(far, topLeft = Offset(board.left + inset + 9f * density, board.center.y - far.size.height / 2f))
            }
            drawText(written, topLeft = Offset(board.left + lead(sign, c), board.center.y - written.size.height / 2f))
        }
    }

    /** The room before the name: for the arrow, the distance, or a margin. */
    private fun DrawScope.lead(sign: Sign, c: MapColors): Float = when {
        sign.picture != null -> 42f * density
        sign.far.isNotEmpty() -> sign(sign.far, c.onChipMark).size.width + 29f * density
        else -> 16f * density
    }

    /** The chip, flat like the rest of Material You, held to its road by a short stem and a dot. */
    private fun DrawScope.chip(board: Rect, tip: Offset, c: MapColors, picture: ImageVector?) {
        val round = board.height / 2
        // The stem leaves from the side of the chip that faces the road
        val foot = Offset(tip.x.coerceIn(board.left + round, board.right - round), tip.y.coerceIn(board.top + 2f, board.bottom - 2f))
        drawLine(c.chipMark, foot, tip, 2.5f * density, StrokeCap.Round)
        drawRoundRect(c.chip, board.topLeft, board.size, CornerRadius(round))
        drawRoundRect(c.chipMark, board.topLeft, board.size, CornerRadius(round), style = Stroke(1.5f * density))
        if (picture != null) {
            val r = board.height / 2 - 5f * density
            val middle = Offset(board.left + 5f * density + r, board.center.y)
            drawCircle(c.chipMark, r, middle)
            val scale = r * 1.5f / 24f
            withTransform({
                translate(middle.x - 12f * scale, middle.y - 12f * scale)
                scale(scale, scale, Offset.Zero)
            }) { picture(picture.root, c.onChipMark) }
        }
        drawCircle(Color.White, 6.5f * density, tip)
        drawCircle(c.chipMark, 4f * density, tip)
    }

    /** An arrow of the guidance, whose lines are strokes and whose head is filled. */
    private fun DrawScope.picture(group: VectorGroup, color: Color) {
        for (node in group) when (node) {
            is VectorGroup -> picture(node, color)
            is VectorPath -> {
                val path = node.pathData.toPath()
                if (node.fill != null) drawPath(path, color, alpha = node.fillAlpha)
                if (node.stroke != null) drawPath(path, color, node.strokeAlpha, Stroke(node.strokeLineWidth, cap = node.strokeLineCap, join = node.strokeLineJoin))
            }
        }
    }

    private val arrivals = HashMap<TileId, TimeSource.Monotonic.ValueTimeMark>()
    private var rising = false

    /** How far buildings stand, moved little by little so that none ever pops in or out. */
    private var reach = 1.7f

    /** Set when the buildings around are too many to stand: with "auto", they lie flat then. */
    var dense = false
        private set

    /** How much the buildings stand, from 0 (flat) to 1: it moves there, never jumps. */
    private var stature = -1f
    private var staturedAt = 0L

    /** Buildings per square kilometre round the middle of the map, counted on the ground, not on the screen. */
    private fun density(camera: Camera, held: List<Pair<TileId, TileData>>): Float? {
        val at = camera.center
        val x = (at.lon + 180) / 360
        val y = (1 - kotlin.math.asinh(kotlin.math.tan(at.lat * kotlin.math.PI / 180)) / kotlin.math.PI) / 2
        val metres = 40_075_016.0 * kotlin.math.cos(at.lat * kotlin.math.PI / 180)
        var found = 0
        var known = false
        for ((id, tile) in held) {
            if (id.z < 14) continue
            val n = (1 shl id.z).toDouble()
            val cx = ((x * n - id.x) * EXTENT).toFloat()
            val cy = ((y * n - id.y) * EXTENT).toFloat()
            val radius = (DENSITY_RADIUS / metres * n * EXTENT).toFloat()
            if (cx >= 0 && cx < EXTENT && cy >= 0 && cy < EXTENT) known = true
            for (b in tile.blocks) {
                val dx = b.ring[0] - cx
                val dy = b.ring[1] - cy
                if (dx * dx + dy * dy < radius * radius) found++
            }
        }
        if (!known) return null
        return (found / (kotlin.math.PI * DENSITY_RADIUS * DENSITY_RADIUS / 1e6)).toFloat()
    }

    /** Moves the stature towards where it should be; true while it is on its way. */
    private fun rise(stand: Boolean): Boolean {
        val now = started.elapsedNow().inWholeMilliseconds
        val wanted = if (stand) 1f else 0f
        // A first picture shows things as they are
        if (stature < 0) stature = wanted
        val step = (now - staturedAt).coerceIn(0L, 100L) / RISE_MILLIS
        staturedAt = now
        stature = if (wanted > stature) minOf(wanted, stature + step) else maxOf(wanted, stature - step)
        return stature != wanted
    }

    private class Solid(val block: Block, val ring: FloatArray, val height: Float, val y: Float, val strength: Float)

    /** The walls, lit by where they face, and the roofs of some buildings. */
    private class Faces {
        val walls = arrayOf(Path(), Path(), Path())
        val roof = Path()
        fun rewind() {
            for (w in walls) w.rewind()
            roof.rewind()
        }
    }

    private val faces = Faces()
    private var base = FloatArray(64)
    private var top = FloatArray(64)

    /**
     * Buildings in three dimensions: each wall that faces the eye, then the roof, seen through the same lens as
     * the ground. The farthest first. Nothing about them jumps from one frame to the next: far ones sink into
     * the ground and a wall keeps its shade whichever way the map turns.
     */
    private fun DrawScope.solids(camera: Camera, lens: Lens, area: Rect, held: List<Pair<TileId, TileData>>, c: MapColors) {
        val world = camera.worldSize(density)
        val perMetre = (world / (40_075_016.0 * kotlin.math.cos(camera.center.lat * kotlin.math.PI / 180))).toFloat()
        // They rise as one comes closer rather than popping up
        val grown = ((camera.zoom - 15.0) / 0.6).coerceIn(0.0, 1.0).toFloat() * (stature * stature * (3 - 2 * stature))
        val began = TimeSource.Monotonic.markNow()
        val found = ArrayList<Solid>()
        if (arrivals.size > 60) arrivals.keys.retainAll(held.mapTo(HashSet()) { it.first })
        val eye = lens.eye
        for ((id, tile) in held) {
            if (id.z < 14 || tile.blocks.isEmpty()) continue
            // A square of the map that has just arrived raises its buildings in half a second
            val age = arrivals.getOrPut(id) { TimeSource.Monotonic.markNow() }.elapsedNow().inWholeMilliseconds
            val arrival = (age / 500f).coerceIn(0.05f, 1f)
            if (arrival < 1f) rising = true
            val n = (1 shl id.z).toDouble()
            val origin = camera.toScreen(id.x / n, id.y / n, size, density)
            val ex = (camera.toScreen((id.x + 1) / n, id.y / n, size, density) - origin) / EXTENT.toFloat()
            val ey = (camera.toScreen(id.x / n, (id.y + 1) / n, size, density) - origin) / EXTENT.toFloat()
            val scale = abs(ex.x) + abs(ex.y)
            for (b in tile.blocks) {
                val r = b.ring
                val x = origin.x + ex.x * r[0] + ey.x * r[1]
                val y = origin.y + ex.y * r[0] + ey.y * r[1]
                if (!area.contains(Offset(x, y))) continue
                val depth = lens.depth(y)
                // Sunk at the far edge and right under the camera, grown in between
                val standing = ((depth - 0.6f) / 0.25f).coerceIn(0f, 1f) * ((reach - depth) / 0.18f).coerceIn(0f, 1f)
                if (standing <= 0f) continue
                // A shed of a few dots across adds nothing but work; it grows with the zoom rather than blinking
                var across = 0f
                for (i in 2 until r.size - 1 step 2) across = maxOf(across, abs(r[i] - r[0]) + abs(r[i + 1] - r[1]))
                val sized = ((across * scale / density - 7f) / 5f).coerceIn(0f, 1f)
                if (sized <= 0f) continue
                // The corners of the screen's rectangle that the leaned view does not show
                val at = lens.project(Offset(x, y))
                val margin = across * scale + 80f * density
                if (at.x < -margin || at.x > size.width + margin) continue
                val flat = FloatArray(r.size)
                var sum = 0f
                for (i in 0 until r.size - 1 step 2) {
                    flat[i] = origin.x + ex.x * r[i] + ey.x * r[i + 1]
                    flat[i + 1] = origin.y + ex.y * r[i] + ey.y * r[i + 1]
                    sum += flat[i + 1]
                }
                // One comes by fading in while it rises the rest of the way: never all at once
                val strength = grown * standing * sized * arrival
                found += Solid(b, flat, b.height * BUILDING_RISE * perMetre * (0.5f + 0.5f * strength), sum / (r.size / 2), strength)
            }
        }
        found.sortBy { it.y }
        val seen = if (found.size > MOST_SOLIDS) found.subList(found.size - MOST_SOLIDS, found.size) else found

        // Walls darker than the roofs, or the volumes do not show on a light map. At night the city stands out of
        // the ground with a little of the colour of the route.
        fun mix(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
        val roof = if (c.dark) mix(c.building, c.route, 0.2f) else c.building
        val edge = if (c.dark) mix(c.building, c.route, 0.42f) else c.buildingEdge
        val lit = if (c.dark) mix(c.building, c.route, 0.09f) else mix(c.buildingWall, Color.Black, 0.05f)
        val shaded = if (c.dark) mix(c.building, Color.Black, 0.18f) else mix(c.buildingWall, Color.Black, 0.22f)
        val shades = arrayOf(shaded, mix(shaded, lit, 0.5f), lit)
        val line = stroke(1f * density)

        // How solid what waits to be painted is, from 1 to SHADES
        var level = SHADES
        fun paint() {
            val a = level / SHADES.toFloat()
            for (i in 0..2) drawPath(faces.walls[i], shades[i], a, style = Fill)
            drawPath(faces.roof, roof, a, style = Fill)
            drawPath(faces.roof, edge, a, style = line)
            faces.rewind()
        }
        faces.rewind()

        for ((index, solid) in seen.withIndex()) {
            val r = solid.ring
            val points = r.size / 2
            if (base.size < r.size) {
                base = FloatArray(r.size * 2)
                top = FloatArray(r.size * 2)
            }
            var left = Float.MAX_VALUE
            var up = Float.MAX_VALUE
            var right = -Float.MAX_VALUE
            var down = -Float.MAX_VALUE
            for (i in 0 until points) {
                val a = lens.lift(r[i * 2], r[i * 2 + 1], 0f)
                val z = lens.lift(r[i * 2], r[i * 2 + 1], solid.height)
                base[i * 2] = a.x
                base[i * 2 + 1] = a.y
                top[i * 2] = z.x
                top[i * 2 + 1] = z.y
                left = minOf(left, a.x, z.x)
                right = maxOf(right, a.x, z.x)
                up = minOf(up, a.y, z.y)
                down = maxOf(down, a.y, z.y)
            }
            if (right < 0 || left > size.width || down < 0 || up > size.height) continue

            // The farthest of a crowded view thin out rather than blink at the limit of the count
            val crowded = if (found.size > MOST_SOLIDS) ((index + 1f) / (MOST_SOLIDS / 10)).coerceAtMost(1f) else 1f
            val mine = kotlin.math.ceil(solid.strength * crowded * SHADES).toInt().coerceIn(1, SHADES)
            if (mine != level) {
                paint()
                level = mine
            }

            val own = solid.block.ring
            val way = solid.block.way
            val look = faces
            for (i in 0 until points - 1) {
                val nx = (r[i * 2 + 3] - r[i * 2 + 1]) * way
                val ny = -(r[i * 2 + 2] - r[i * 2]) * way
                if (nx * (eye.x - r[i * 2]) + ny * (eye.y - r[i * 2 + 1]) <= 0) continue
                // Lit from the south-west of the world, not of the screen: a wall never changes shade
                val wx = (own[i * 2 + 3] - own[i * 2 + 1]) * way
                val wy = -(own[i * 2 + 2] - own[i * 2]) * way
                val facing = (-0.6f * wx + 0.8f * wy) / kotlin.math.sqrt(wx * wx + wy * wy).coerceAtLeast(0.001f)
                val wall = look.walls[if (facing < -0.35f) 0 else if (facing < 0.35f) 1 else 2]
                wall.moveTo(base[i * 2], base[i * 2 + 1])
                wall.lineTo(base[i * 2 + 2], base[i * 2 + 3])
                wall.lineTo(top[i * 2 + 2], top[i * 2 + 3])
                wall.lineTo(top[i * 2], top[i * 2 + 1])
                wall.close()
            }
            for (i in 0 until points) if (i == 0) look.roof.moveTo(top[0], top[1]) else look.roof.lineTo(top[i * 2], top[i * 2 + 1])
            look.roof.close()
            val left2 = seen.size - 1 - index
            if (left2 < ONE_BY_ONE || left2 % 8 == 0) paint()
        }
        paint()
        // As far as this phone draws without falling behind, little by little
        val took = began.elapsedNow().inWholeMicroseconds
        if (took > 9_000 || found.size > MOST_SOLIDS) reach = maxOf(LEAST_REACH, reach - 0.015f)
        else if (took < 5_000 && found.size < MOST_SOLIDS * 3 / 4) reach = minOf(MOST_REACH, reach + 0.008f)
    }

    private fun DrawScope.satellite(camera: Camera, store: TileStore<ImageBitmap>, lens: Lens?) {
        for (cell in visibleCells(camera, lens, (camera.zoom + 0.5).toInt().coerceIn(0, 18))) {
            var data = cell
            var image = store.get(data)
            // While it is on its way, the part of a picture above that covers the same ground
            var up = 0
            while (image == null && up < 5 && data.z > 0) {
                data = data.parent()
                up++
                image = store.peek(data)
            }
            // Nothing yet: the ground stays in its flat colour
            if (image == null) continue
            val n = (1 shl cell.z).toDouble()
            val side = (camera.worldSize(density) / n).toFloat()
            val part = image.width shr up
            if (part < 1) continue
            val dx = (cell.x - (data.x shl up)) * part
            val dy = (cell.y - (data.y shl up)) * part
            val origin = camera.toScreen(cell.x / n, cell.y / n, size, density)
            withTransform({
                translate(origin.x, origin.y)
                rotate(-camera.bearing.toFloat(), Offset.Zero)
                val scale = (side + 1f) / part
                scale(scale, scale, Offset.Zero)
            }) {
                drawImage(image, IntOffset(dx, dy), IntSize(part, part), IntOffset.Zero, IntSize(part, part), filterQuality = FilterQuality.Low)
            }
        }
    }

    /**
     * The squares of the ground the screen shows, at zoom [z]. Far away on a leaned map they are one or two
     * zooms coarser: they are squeezed there anyway, and asking for all the fine ones would never end.
     */
    private fun DrawScope.visibleCells(camera: Camera, lens: Lens?, z: Int = floor(camera.zoom - 0.3).toInt().coerceIn(0, 18)): List<TileId> {
        val corners = listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(size.width, size.height), Offset(0f, size.height))
            .map { camera.toWorld(lens?.unproject(it) ?: it, size, density) }
        val quad = DoubleArray(8) { if (it % 2 == 0) corners[it / 2].first else corners[it / 2].second }
        var target = z
        while (true) {
            val out = ArrayList<TileId>()
            val top = (target - 5).coerceAtLeast(0)
            val n = 1 shl top
            fun range(values: List<Double>) = floor(values.min() * n).toInt().coerceIn(0, n - 1)..floor(values.max() * n).toInt().coerceIn(0, n - 1)
            fun visit(cell: TileId) {
                val side = 1.0 / (1 shl cell.z)
                if (!overlaps(quad, cell.x * side, cell.y * side, side)) return
                var wanted = target
                if (lens != null) {
                    // The nearest corner of the square decides how fine it must be
                    var y = -Float.MAX_VALUE
                    for (i in 0..1) for (j in 0..1) y = max(y, camera.toScreen((cell.x + i) * side, (cell.y + j) * side, size, density).y)
                    val far = lens.depth(y)
                    wanted -= if (far > 1.7f) 2 else if (far > 1.3f) 1 else 0
                }
                if (cell.z >= wanted) out += cell
                else for (i in 0..1) for (j in 0..1) visit(TileId(cell.z + 1, cell.x * 2 + i, cell.y * 2 + j))
            }
            for (x in range(corners.map { it.first })) for (y in range(corners.map { it.second })) visit(TileId(top, x, y))
            // Never more than the store holds: they would push each other out and flicker
            if (out.size <= MOST_CELLS || target == 0) return out
            target--
        }
    }

    /** Whether the square meets the four-sided shape the screen covers on the ground. */
    private fun overlaps(quad: DoubleArray, left: Double, top: Double, side: Double): Boolean {
        var turn = 0.0
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            val k = (i + 2) % 4
            val nx = -(quad[j * 2 + 1] - quad[i * 2 + 1])
            val ny = quad[j * 2] - quad[i * 2]
            turn = nx * (quad[k * 2] - quad[i * 2]) + ny * (quad[k * 2 + 1] - quad[i * 2 + 1])
            // All four corners of the square beyond this side
            var out = 0
            for (cx in 0..1) for (cy in 0..1) if ((nx * (left + cx * side - quad[i * 2]) + ny * (top + cy * side - quad[i * 2 + 1])) * turn < 0) out++
            if (out == 4) return false
        }
        val xs = DoubleArray(4) { quad[it * 2] }
        val ys = DoubleArray(4) { quad[it * 2 + 1] }
        return xs.max() >= left && xs.min() <= left + side && ys.max() >= top && ys.min() <= top + side
    }

    /** The tile of the square, or while it is on its way the part of a tile above it that covers the same ground. */
    private fun source(tiles: TileStore<TileData>, cell: TileId): Pair<TileId, TileData>? {
        var data = cell
        while (data.z > 14) data = data.parent()
        tiles.get(data)?.let { return data to it }
        repeat(4) {
            if (data.z == 0) return null
            data = data.parent()
            tiles.peek(data)?.let { return data to it }
        }
        return null
    }

    /** A square drawn once into a picture, then only moved and turned: drawing the roads at each frame is too slow. */
    private class Picture(val held: TileId, val size: Int, val turn: Int, val look: Pair<MapColors, Boolean>, val image: ImageBitmap)

    private val cells = LinkedHashMap<TileId, Picture>()
    private val making = HashSet<TileId>()

    private fun DrawScope.ground(camera: Camera, wantedCells: List<Pair<TileId, Pair<TileId, TileData>?>>, colors: MapColors, buildings: Boolean, raised: Boolean) {
        val withBuildings = buildings && camera.zoom >= 14.5 && colors.mode != MapMode.Satellite
        // The height of the buildings goes up the screen: redrawn when the map has turned enough
        val turn = if (withBuildings && raised && camera.zoom >= 15.0) ((camera.bearing / 45).roundToInt() * 45 + 360) % 360 else -1
        val look = colors to withBuildings
        val world = camera.worldSize(density)
        ready // Drawn again when a picture is ready
        for ((cell, data) in wantedCells) {
            val n = (1 shl cell.z).toDouble()
            val side = (world / n).toFloat()
            // Sizes in steps, so that a slow zoom does not draw everything at each frame
            val wanted = ((side / 128).roundToInt() * 128).coerceIn(256, 896)
            var picture = cells.remove(cell)
            val exact = picture != null && picture.held == data?.first && picture.size == wanted && picture.turn == turn && picture.look == look
            if (!exact && data != null) {
                val (held, tile) = data
                val d = density
                val f = fontScale
                val way = layoutDirection
                val zoom = camera.zoom
                val make = { Picture(held, wanted, turn, look, picture(cell, held, tile, wanted, side, zoom, colors, withBuildings, turn, d, f, way)) }
                if (scope == null) picture = make()
                // A few at a time: those still missing are asked at the next frames
                else if (making.size < 2 && making.add(cell)) scope.launch {
                    try {
                        val made = withContext(worker) { make().also { it.image.prepareToDraw() } }
                        cells[cell] = made
                        ready++
                        onReady()
                    } finally {
                        making -= cell
                    }
                }
            }
            val at = camera.toScreen(cell.x / n, cell.y / n, size, density)
            if (picture != null) {
                cells[cell] = picture
                place(picture.image, at, side, camera.bearing)
            } else placeholder(cell, at, side, camera.bearing)
        }
        while (cells.size > maxOf(40, wantedCells.size + 16)) cells.remove(cells.keys.first())
    }

    private fun DrawScope.place(image: ImageBitmap, at: Offset, side: Float, bearing: Double, part: Int = 0, partX: Int = 0, partY: Int = 0) {
        val width = if (part > 0) part else image.width
        withTransform({
            translate(at.x, at.y)
            rotate(-bearing.toFloat(), Offset.Zero)
            // Half a pixel of overlap hides the seam between two squares
            val scale = (side + 1f) / width
            scale(scale, scale, Offset.Zero)
        }) { drawImage(image, IntOffset(partX, partY), IntSize(width, width), IntOffset.Zero, IntSize(width, width), filterQuality = FilterQuality.Low) }
    }

    /** While the picture of a square is on its way: the part of a bigger one, or the four smaller ones. */
    private fun DrawScope.placeholder(cell: TileId, at: Offset, side: Float, bearing: Double) {
        var above = cell
        for (up in 1..3) {
            if (above.z == 0) break
            above = above.parent()
            val held = cells[above] ?: continue
            val part = held.image.width shr up
            place(held.image, at, side, bearing, part, (cell.x - (above.x shl up)) * part, (cell.y - (above.y shl up)) * part)
            return
        }
        val a = -bearing * kotlin.math.PI / 180
        for (down in 1..2) {
            val across = 1 shl down
            val piece = side / across
            var found = false
            for (dx in 0 until across) for (dy in 0 until across) {
                val held = cells[TileId(cell.z + down, cell.x * across + dx, cell.y * across + dy)] ?: continue
                found = true
                val x = dx * piece
                val y = dy * piece
                place(held.image, at + Offset((x * kotlin.math.cos(a) - y * kotlin.math.sin(a)).toFloat(), (x * kotlin.math.sin(a) + y * kotlin.math.cos(a)).toFloat()), piece, bearing)
            }
            if (found) return
        }
    }

    /** Draws the square [cell] from the tile [held] into [px] pixels, which will cover [side] pixels of the screen. */
    private fun picture(
        cell: TileId, held: TileId, tile: TileData, px: Int, side: Float, zoom: Double, c: MapColors, buildings: Boolean, turn: Int,
        density: Float, fontScale: Float, layoutDirection: LayoutDirection,
    ): ImageBitmap {
        val image = ImageBitmap(px, px)
        val part = EXTENT / (1 shl (cell.z - held.z))
        val left = (cell.x - (held.x shl (cell.z - held.z))) * part
        val top = (cell.y - (held.y shl (cell.z - held.z))) * part
        val scale = px / part
        // Widths are meant on screen: the picture is stretched by side / px when shown
        val screen = Density(density * (px / side), fontScale)
        val lines = c.mode == MapMode.Satellite
        CanvasDrawScope().draw(screen, layoutDirection, Canvas(image), Size(px.toFloat(), px.toFloat())) {
            if (!lines) drawRect(c.land)
            withTransform({
                scale(scale, scale, Offset.Zero)
                translate(-left, -top)
            }) {
                // The fills first, then the roads from the smallest to the biggest
                for (paint in Paint.entries) {
                    if (lines && paint <= Paint.Building) continue
                    if (paint == Paint.Building && (!buildings || turn >= 0)) continue
                    val path = tile.shapes[paint] ?: continue
                    val casing = casingWidth(paint, zoom)
                    if (casing > 0 && !lines) drawPath(path, casingColor(paint, c), style = stroke(casing / scale))
                    shape(paint, path, scale, zoom, c)
                }
                if (buildings && turn >= 0) raise(tile.blocks, Rect(left, top, left + part, top + part), scale, zoom, turn, c)
            }
        }
        return image
    }

    /** Buildings seen a little from above: their walls, then their roofs moved up. */
    private fun DrawScope.raise(blocks: List<Block>, area: Rect, scale: Float, zoom: Double, turn: Int, c: MapColors) {
        val angle = turn * kotlin.math.PI / 180
        val ux = kotlin.math.sin(angle).toFloat()
        val uy = -kotlin.math.cos(angle).toFloat()
        // Pixels on screen for one metre of height, softened so that towers do not hide the streets
        val perMetre = (0.11 * 2.0.pow(zoom - 15.5)).coerceAtMost(0.5).toFloat() * density
        val near = area.inflate(64f)
        val seen = blocks.filter { near.contains(Offset(it.ring[0], it.ring[1])) }
            // The farthest first, so that nearer ones cover them
            .sortedByDescending { it.ring[0] * ux + it.ring[1] * uy }
        val walls = Path()
        val roof = Path()
        for (b in seen) {
            val h = min(b.height * perMetre, 36f * density) / scale
            val ox = ux * h
            val oy = uy * h
            val r = b.ring
            walls.rewind()
            roof.rewind()
            var i = 0
            while (i < r.size - 2) {
                walls.moveTo(r[i], r[i + 1])
                walls.lineTo(r[i + 2], r[i + 3])
                walls.lineTo(r[i + 2] + ox, r[i + 3] + oy)
                walls.lineTo(r[i] + ox, r[i + 1] + oy)
                walls.close()
                i += 2
            }
            roof.moveTo(r[0] + ox, r[1] + oy)
            for (j in 2 until r.size step 2) roof.lineTo(r[j] + ox, r[j + 1] + oy)
            roof.close()
            drawPath(walls, c.buildingWall, style = Fill)
            drawPath(roof, c.building, style = Fill)
            drawPath(roof, c.buildingEdge, style = stroke(0.8f * density / scale))
        }
    }

    private fun DrawScope.stroke(width: Float, effect: PathEffect? = null) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = effect)

    /** Width of a road on screen, in pixels, that grows with the zoom. */
    private fun DrawScope.roadWidth(paint: Paint, zoom: Double): Float {
        val (base, from) = when (paint) {
            Paint.Motorway -> 2.6 to 5.0
            Paint.Primary -> 2.3 to 8.0
            Paint.Secondary -> 1.9 to 10.0
            Paint.Minor -> 1.5 to 12.0
            Paint.Service -> 0.9 to 14.0
            Paint.Path -> 0.45 to 15.5
            Paint.Cycleway -> 0.6 to 13.0
            else -> return 0f
        }
        if (zoom < from) return 0f
        return (base * 1.45.pow(max(0.0, zoom - 12)) * density).toFloat()
    }

    private fun DrawScope.casingWidth(paint: Paint, zoom: Double): Float {
        if (paint == Paint.Path || paint == Paint.Cycleway || zoom < 12) return 0f
        val w = roadWidth(paint, zoom)
        return if (w > 0) w + 2f * density else 0f
    }

    private fun casingColor(paint: Paint, c: MapColors) = when (paint) {
        Paint.Motorway -> c.motorwayCasing
        Paint.Primary -> c.primaryCasing
        else -> c.casing
    }

    private fun DrawScope.shape(paint: Paint, path: Path, scale: Float, zoom: Double, c: MapColors) {
        fun dashed(on: Float, off: Float) = PathEffect.dashPathEffect(floatArrayOf(on / scale, off / scale))
        when (paint) {
            Paint.Residential -> drawPath(path, c.residential, style = Fill)
            Paint.Commercial -> drawPath(path, c.commercial, style = Fill)
            Paint.Industrial -> drawPath(path, c.industrial, style = Fill)
            Paint.School -> drawPath(path, c.school, style = Fill)
            Paint.Hospital -> drawPath(path, c.hospital, style = Fill)
            Paint.Sand -> drawPath(path, c.sand, style = Fill)
            Paint.Park -> drawPath(path, c.park, style = Fill)
            Paint.Wood -> drawPath(path, c.wood, style = Fill)
            Paint.Water -> drawPath(path, c.water, style = Fill)
            Paint.Plaza -> drawPath(path, c.plaza, style = Fill)
            Paint.Building -> {
                drawPath(path, c.building, style = Fill)
                if (zoom >= 16) drawPath(path, c.buildingEdge, style = stroke(0.8f * density / scale))
            }
            Paint.River -> drawPath(path, c.water, style = stroke((2f * density * 1.3.pow(max(0.0, zoom - 13))).toFloat() / scale))
            Paint.Ferry -> if (zoom >= 8) drawPath(path, c.ferry, style = stroke(1.5f * density / scale, dashed(6f * density, 6f * density)))
            Paint.Rail -> {
                val strong = c.mode == MapMode.Transit
                if (zoom >= if (strong) 9 else 12) drawPath(path, c.rail, style = stroke((if (strong) 2.6f else 1.4f) * density / scale))
                // The sleepers of a railway, when close
                if (zoom >= 15) drawPath(path, c.land, style = stroke(0.6f * density / scale, dashed(7f * density, 7f * density)))
            }
            Paint.Subway -> if (c.mode == MapMode.Transit && zoom >= 10) drawPath(path, c.subway, style = stroke(3f * density / scale))
            Paint.Boundary -> drawPath(path, c.boundary, style = stroke(1.2f * density / scale, dashed(8f * density, 6f * density)))
            // What can be walked: left out at the wheel, faint on a bicycle, made plain on foot
            Paint.Path -> if (c.travel != Travel.Car) {
                val walking = c.travel == Travel.Walk
                // Plain to follow, without covering the streets
                val w = if (walking) max(roadWidth(paint, zoom), if (zoom >= 14) density else 0f) else roadWidth(paint, zoom)
                if (w > 0) drawPath(path, if (walking) lerp(c.path, c.text, 0.15f) else c.path, style = stroke(w / scale, dashed((if (walking) 2.5f else 1.5f) * w / scale, 2.5f * w / scale)))
            }
            Paint.Cycleway -> if (c.travel != Travel.Car) {
                val strong = c.travel == Travel.Bike || c.mode == MapMode.Bike
                val w = if (strong) max(roadWidth(paint, zoom), if (zoom >= 11) 2.2f * density else 0f) * 1.3f else roadWidth(paint, zoom)
                if (w > 0) drawPath(path, c.cycleway.copy(alpha = if (strong) 1f else 0.55f), style = stroke(w / scale))
            }
            else -> roadWidth(paint, zoom).let { w ->
                val color: Color = when (paint) {
                    Paint.Motorway -> c.motorway
                    Paint.Primary -> c.primary
                    Paint.Secondary -> c.secondary
                    else -> c.road
                }
                if (w > 0) drawPath(path, color, style = stroke(w / scale))
            }
        }
    }

    private var overlayCut = 0

    private fun DrawScope.routes(camera: Camera, overlay: Overlay, c: MapColors, me: LatLon?) {
        fun path(points: List<LatLon>, from: Int, to: Int): Path {
            val path = Path()
            var last = Offset.Zero
            for (i in from..to) {
                val at = camera.toScreen(points[i], size, density)
                if (i == from) path.moveTo(at.x, at.y)
                // Points closer than a pixel add nothing: a long route has many thousands
                else if ((at - last).getDistanceSquared() < 2f && i != to) continue
                else path.lineTo(at.x, at.y)
                last = at
            }
            return path
        }
        if (overlay.legs.isNotEmpty()) {
            for ((points, color) in overlay.legs) {
                if (points.size < 2) continue
                val line = path(points, 0, points.lastIndex)
                // On foot, dots; in a vehicle, the colour of the line
                if (color == null) drawPath(line, c.route, style = stroke(5f * density, PathEffect.dashPathEffect(floatArrayOf(1f, 10f * density))))
                else {
                    drawPath(line, Color.White, style = stroke(10f * density))
                    drawPath(line, color, style = stroke(7f * density))
                }
            }
            return
        }
        overlay.routes.forEachIndexed { i, points ->
            if (i == overlay.chosen || points.size < 2) return@forEachIndexed
            drawPath(path(points, 0, points.lastIndex), c.routeOther, style = stroke(6f * density))
        }
        val points = overlay.routes.getOrNull(overlay.chosen)?.takeIf { it.size > 1 } ?: return
        for (zone in overlay.zones) if (zone.size > 1) {
            // One flat band that shows on both sides of the way
            drawPath(path(zone, 0, zone.lastIndex), DangerTint, style = stroke((if (overlay.quiet) 20f else 17f) * density))
        }
        var from = overlay.passed.coerceIn(0, points.lastIndex)
        // Where the arrow is now, between two points of the route
        var cut: LatLon? = null
        if (overlay.arrow && me != null) {
            var best = 40.0
            for (i in (from - 60).coerceAtLeast(0) until (from + 60).coerceAtMost(points.lastIndex)) {
                val (off, t) = project(me, points[i], points[i + 1])
                if (off < best) {
                    best = off
                    cut = between(points[i], points[i + 1], t)
                    overlayCut = i
                }
            }
        }
        if (cut != null) from = overlayCut
        fun joined(a: Int, b: Int) = path(points, a, b).also { line ->
            val at = cut ?: return@also
            val on = camera.toScreen(at, size, density)
            line.lineTo(on.x, on.y)
        }
        fun after(a: Int, b: Int): Path {
            val at = cut?.takeIf { a == from } ?: return path(points, a, b)
            val on = camera.toScreen(at, size, density)
            return Path().apply {
                moveTo(on.x, on.y)
                for (i in a + 1..b) camera.toScreen(points[i], size, density).let { lineTo(it.x, it.y) }
            }
        }
        if (from > 0 || cut != null) drawPath(joined(0, from), c.routeOther, style = stroke(6f * density))
        if (from < points.lastIndex) {
            val ahead = after(from, points.lastIndex)
            // While guiding the way is wider, to be found at a glance: a flat line with a clean edge, no light round it
            val wide = overlay.quiet
            drawPath(ahead, c.routeCasing, style = stroke((if (wide) 14f else 11f) * density))
            drawPath(ahead, c.route, style = stroke((if (wide) 10f else 7f) * density))
        }
        // Each stretch between two stops in its shade
        var start = 0
        overlay.cuts.forEachIndexed { leg, end ->
            val first = maxOf(start, from)
            if (leg % 3 != 0 && first < end && end <= points.lastIndex) drawPath(after(first, end), legShade(c.route, leg), style = stroke(7f * density))
            start = end
        }
        for (jam in overlay.jams) if (jam.size > 1) drawPath(path(jam, 0, jam.lastIndex), Color(0xFFD32F2F), style = stroke(7f * density))
    }

    /** Where the next turn goes: a white arrow laid on the route. */
    private fun DrawScope.turnArrow(camera: Camera, points: List<LatLon>, c: MapColors) {
        if (points.size < 2) return
        val on = points.map { camera.toScreen(it, size, density) }
        val line = Path().apply {
            moveTo(on.first().x, on.first().y)
            for (i in 1 until on.size) lineTo(on[i].x, on[i].y)
        }
        val tip = on.last()
        var back = on.size - 2
        while (back > 0 && (tip - on[back]).getDistance() < 6f * density) back--
        val way = tip - on[back]
        val length = way.getDistance()
        if (length < 1f) return
        val u = way / length
        val side = Offset(-u.y, u.x)
        // White, and as wide as the colour of the way, edge to edge
        val ink = Color.White
        val head = Path().apply {
            val base = tip - u * (6f * density)
            moveTo(tip.x + u.x * 9f * density, tip.y + u.y * 9f * density)
            lineTo(base.x + side.x * 11f * density, base.y + side.y * 11f * density)
            lineTo(base.x - side.x * 11f * density, base.y - side.y * 11f * density)
            close()
        }
        drawPath(head, c.routeCasing, style = stroke(5f * density))
        drawPath(line, ink, style = stroke(10f * density))
        drawPath(head, ink)
        drawPath(head, ink, style = stroke(1.5f * density))
    }

    /** A time on a route: filled for the one chosen. */
    private fun DrawScope.label(at: Offset, text: String, chosen: Boolean, c: MapColors) {
        val written = measurer.measure(text, TextStyle(color = if (chosen) Color.White else c.route, fontSize = 13.sp, fontWeight = FontWeight.Bold))
        val pad = Offset(9f * density, 5f * density)
        val box = Size(written.size.width + pad.x * 2, written.size.height + pad.y * 2)
        val corner = at - Offset(box.width / 2, box.height + 6f * density)
        drawRoundRect(if (chosen) c.route else Color.White, corner, box, CornerRadius(12f * density))
        drawText(written, topLeft = corner + pad)
    }

    private val pinGlyphs = HashMap<ImageVector, Path>()

    /** Those standing on one another are told as one, with how many more: "Léa +2". */
    /** The names under people and cars, measured once rather than at each frame. */
    private val tags = HashMap<Pair<String, Color>, TextLayoutResult>()

    /** How the chip of the next road is written: the type of the theme. */
    var signStyle: TextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

    private fun sign(text: String, color: Color): TextLayoutResult =
        measurer.measure(text, signStyle.copy(color = color), maxLines = 1)

    private fun tag(text: String, color: Color): TextLayoutResult {
        if (tags.size > 60) tags.clear()
        return tags.getOrPut(text to color) { measurer.measure(text, TextStyle(color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1) }
    }

    private fun DrawScope.carWay(camera: Camera, car: CarPin) {
        val path = Path()
        car.way.forEachIndexed { i, p ->
            val at = camera.toScreen(p, size, density)
            if (i == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
        }
        drawPath(path, Color.White, alpha = 0.8f, style = Stroke(9f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, car.color, style = Stroke(5.5f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    /** The same mark as one's own, smaller and in the colour of the car, the name under it. */
    private fun DrawScope.car(at: Offset, flat: Offset, car: CarPin, bearing: Double, c: MapColors, lens: Lens?, puck: String, leaned: (DrawScope.() -> Unit) -> Unit) {
        val heading = car.heading?.let { (it - bearing).toFloat() }
        scale(0.74f, at) { standing(at, flat, heading, car.color, Color.White, heading != null, puck, lens) { } }
        if (car.name.isNotEmpty()) {
            val written = tag(car.name, c.text)
            val corner = Offset(at.x - written.size.width / 2f, at.y + 22f * density)
            drawRoundRect(c.halo, corner - Offset(5f * density, density), Size(written.size.width + 10f * density, written.size.height + 2f * density), CornerRadius(8f * density))
            drawText(written, topLeft = corner)
        }
    }

    private fun DrawScope.people(camera: Camera, lens: Lens?, area: Rect, pins: List<PersonPin>, c: MapColors, quiet: Boolean) {
        val groups = ArrayList<Pair<Offset, MutableList<PersonPin>>>()
        // Home first: it gives its sign to the group
        for (pin in pins.sortedBy { it.kind }) {
            val flat = camera.toScreen(pin.point, size, density)
            if (!area.inflate(64f).contains(flat)) continue
            val at = lens?.project(flat) ?: flat
            val near = groups.firstOrNull { (it.first - at).getDistance() < 34f * density }
            if (near != null) near.second += pin else groups += at to mutableListOf(pin)
        }
        val drawn = peopleFade.frame(groups.map { PinGroup(it.second.toList()) })
        for ((pinned, alpha) in drawn) {
            val group = pinned.pins
            val first = group.first()
            val flat = camera.toScreen(first.point, size, density)
            if (!area.inflate(64f).contains(flat)) continue
            val at = lens?.project(flat) ?: flat
            val r = (if (quiet) 8f else 13f) * density
            faded(alpha, at, 220f * density) {
                cookie(at, r + 2f * density, Color.White)
                cookie(at, r, first.color ?: if (first.kind == PinKind.Contact) c.marker else c.route)
                val sign = first.icon ?: when (first.kind) {
                    PinKind.Home -> Icons.Rounded.Home
                    PinKind.Work -> Icons.Rounded.Work
                    PinKind.Favorite -> Icons.Rounded.Star
                    PinKind.Contact -> Icons.Rounded.Person
                }
                val glyph = pinGlyphs.getOrPut(sign) { sign.outline() }
                val half = r * 0.62f
                withTransform({
                    translate(at.x - half, at.y - half)
                    scale(half / 12f, half / 12f, Offset.Zero)
                }) { drawPath(glyph, Color.White) }
                val text = first.name + if (group.size > 1) " +${group.size - 1}" else ""
                if (!quiet && camera.zoom >= 14.5 && text.isNotEmpty()) {
                    val written = tag(text, c.text)
                    val corner = Offset(at.x - written.size.width / 2f, at.y + r + 3f * density)
                    drawRoundRect(c.halo, corner - Offset(5f * density, density), Size(written.size.width + 10f * density, written.size.height + 2f * density), CornerRadius(8f * density))
                    drawText(written, topLeft = corner)
                }
            }
            hits += Rect(at.x - r * 1.4f, at.y - r * 1.4f, at.x + r * 1.4f, at.y + r * 1.4f) to SpotHit(first.name, null, first.point)
        }
    }

    /** A mark of the road: its own sign, red when the way is slowed or shut, orange otherwise. */
    private fun DrawScope.event(at: Offset, kind: EventKind?) {
        val r = 13f * density
        if (kind == EventKind.Bump) return bumpSign(at)
        val red = kind == EventKind.Accident || kind == EventKind.Closure || kind == EventKind.Jam
        drawCircle(Color.White, r + 2f * density, at)
        drawCircle(if (red) Color(0xFFD32F2F) else Color(0xFFE8710A), r, at)
        val glyph = eventGlyphs.getOrPut(kind ?: EventKind.Obstacle) { (kind ?: EventKind.Obstacle).icon().outline() }
        val half = 9f * density
        withTransform({
            translate(at.x - half, at.y - half)
            scale(half / 12f, half / 12f, Offset.Zero)
        }) { drawPath(glyph, Color.White) }
    }

    /** The road sign of a speed bump: a red triangle, a hump in it. */
    private fun DrawScope.bumpSign(at: Offset) {
        val r = 15f * density
        val triangle = Path().apply {
            moveTo(at.x, at.y - r)
            lineTo(at.x + r, at.y + r * 0.72f)
            lineTo(at.x - r, at.y + r * 0.72f)
            close()
        }
        drawPath(triangle, Color.White, style = Stroke(7f * density, join = StrokeJoin.Round))
        drawPath(triangle, Color.White)
        drawPath(triangle, Color(0xFFD32F2F), style = Stroke(3.2f * density, join = StrokeJoin.Round))
        val hump = Path().apply {
            moveTo(at.x - r * 0.52f, at.y + r * 0.42f)
            cubicTo(at.x - r * 0.2f, at.y + r * 0.42f, at.x - r * 0.24f, at.y, at.x, at.y)
            cubicTo(at.x + r * 0.24f, at.y, at.x + r * 0.2f, at.y + r * 0.42f, at.x + r * 0.52f, at.y + r * 0.42f)
            close()
        }
        drawPath(hump, Color(0xFF1A1A1A))
    }

    private fun DrawScope.parked(at: Offset, c: MapColors) {
        drawCircle(Color.White, 13f * density, at)
        drawCircle(c.route, 11f * density, at)
        val glyph = glyphs.getOrPut(PlaceKind.Parking) { PlaceKind.Parking.icon().outline() }
        val half = 8f * density
        withTransform({
            translate(at.x - half, at.y - half)
            scale(half / 12f, half / 12f, Offset.Zero)
        }) { drawPath(glyph, Color.White) }
    }

    private fun DrawScope.dot(at: Offset, radius: Float, color: Color, ring: Color) {
        drawCircle(ring, radius + 2.5f * density, at)
        drawCircle(color, radius, at)
    }

    private fun DrawScope.cookie(at: Offset, radius: Float, color: Color) = withTransform({
        translate(at.x, at.y)
        scale(radius, radius, Offset.Zero)
    }) { drawPath(cookiePath, color) }

    /** The destination: a wavy head on a short stem. */
    private val stopGlyphs = HashMap<String, Path>()

    /**
     * A stop on the way: a soft square on a short stem, with the sign of what is there. Its colour is the third one
     * of the theme, so that it is mistaken neither for the line nor for the arrival.
     */
    private fun DrawScope.stopPin(at: Offset, kind: String, c: MapColors) {
        val half = 14f * density
        val middle = Offset(at.x, at.y - half - 9f * density)
        drawLine(c.stop, middle, Offset(at.x, at.y - 1.5f * density), 4f * density, StrokeCap.Round)
        fun square(extra: Float, color: Color, down: Float = 0f) = drawRoundRect(
            color, Offset(middle.x - half - extra, middle.y - half - extra + down), Size((half + extra) * 2, (half + extra) * 2), CornerRadius((half + extra) * 0.64f),
        )
        square(2f * density, Color.White)
        square(0f, c.stop)
        val glyph = stopGlyphs.getOrPut(kind) { (PlaceKind.entries.firstOrNull { it.key == kind }?.icon() ?: Icons.Rounded.Flag).outline() }
        val g = 9.5f * density
        withTransform({
            translate(middle.x - g, middle.y - g)
            scale(g / 12f, g / 12f, Offset.Zero)
        }) { drawPath(glyph, c.onStop) }
    }

    private fun DrawScope.pin(at: Offset, c: MapColors) {
        val r = 15f * density
        val head = Offset(at.x, at.y - 1.9f * r)
        drawLine(c.marker, head, Offset(at.x, at.y - 2f * density), 4f * density, StrokeCap.Round)
        cookie(head, r + 2f * density, c.onMarker)
        cookie(head, r, c.marker)
        drawCircle(c.onMarker, r * 0.36f, head)
    }

    private fun DrawScope.me(camera: Camera, p: LatLon, overlay: Overlay, c: MapColors, lens: Lens?, leaned: (DrawScope.() -> Unit) -> Unit) {
        val flat = camera.toScreen(p, size, density)
        // The circle of doubt lies on the ground
        if (overlay.accuracy > 0 && overlay.halo > 0f) {
            val metres = 40_075_016.0 * kotlin.math.cos(p.lat * kotlin.math.PI / 180)
            val radius = (overlay.accuracy / metres * camera.worldSize(density)).toFloat()
            if (radius > 16 * density) leaned { drawCircle(c.me.copy(alpha = 0.14f * overlay.halo), radius, flat) }
        }
        val at = lens?.project(flat) ?: flat
        val heading = overlay.heading?.let { (it - camera.bearing).toFloat() }
        standing(at, flat, heading, c.me, c.onMe, overlay.arrow, overlay.puck, lens, leaned)
    }

    /** The mark of one who is there: the position, and smaller and in their colour, the other cars of a convoy. */
    private fun DrawScope.standing(
        at: Offset, flat: Offset, heading: Float?, tint: Color, onTint: Color, arrow: Boolean, puck: String, lens: Lens?,
        leaned: (DrawScope.() -> Unit) -> Unit,
    ) {
        // A thick token laid on the ground: shortened a little with the map, a soft shadow, a lit top
        val squash = if (lens == null) 1f else 0.45f + 0.55f * lens.squash
        val thick = (if (lens == null) 3f else 4.5f) * density
        fun light(color: Color, by: Float) = androidx.compose.ui.graphics.lerp(color, Color.White, by)
        fun shade(color: Color, by: Float) = androidx.compose.ui.graphics.lerp(color, Color.Black, by)
        val edge = Color(0xFFC3C9DA)

        /** The wavy shape of Material You (or a plain disc), lit from the top, on its own thickness. */
        fun token(radius: Float, top: Color, bottom: Color, side: Color, depth: Float, wavy: Boolean) {
            fun DrawScope.shape(dy: Float, brush: Brush) {
                if (!wavy) drawCircle(brush, radius, at + Offset(0f, dy))
                else withTransform({
                    translate(at.x, at.y + dy)
                    scale(radius, radius, Offset.Zero)
                }) { drawPath(cookiePath, brush) }
            }
            scale(1f, squash, at) {
                var y = depth / squash
                while (y > 0f) {
                    shape(y, androidx.compose.ui.graphics.SolidColor(side))
                    y -= density
                }
                // In the units of the shape for the wavy one, of the screen for the disc
                shape(0f, if (wavy) Brush.verticalGradient(listOf(top, bottom), -1f, 1f) else Brush.verticalGradient(listOf(top, bottom), at.y - radius, at.y + radius))
            }
        }
        /** The pointer: rounded corners, two tones that meet along its middle. */
        fun pointer(s: Float, left: Color, right: Color, side: Color, depth: Float, rim: Color?, round: Float) {
            val whole = Path().apply {
                moveTo(at.x, at.y - s * 1.1f)
                lineTo(at.x + s * 0.82f, at.y + s * 0.8f)
                lineTo(at.x, at.y + s * 0.36f)
                lineTo(at.x - s * 0.82f, at.y + s * 0.8f)
                close()
            }
            val half = Path().apply {
                moveTo(at.x, at.y - s * 1.1f)
                lineTo(at.x + s * 0.82f, at.y + s * 0.8f)
                lineTo(at.x, at.y + s * 0.36f)
                close()
            }
            fun DrawScope.body(color: Color) {
                drawPath(whole, color)
                drawPath(whole, color, style = stroke(round))
            }
            var y = depth
            while (y > 0f) {
                translate(0f, y) { scale(1f, squash, at) { rotate(heading ?: 0f, at) { if (rim != null) drawPath(whole, edge, style = stroke(round + 5f * density)); body(side) } } }
                y -= density
            }
            scale(1f, squash, at) {
                rotate(heading ?: 0f, at) {
                    if (rim != null) drawPath(whole, rim, style = stroke(round + 5f * density))
                    body(left)
                    drawPath(half, right)
                }
            }
        }

        if (arrow && puck != "dot") {
            if (puck == "chevron") {
                pointer(23f * density, light(tint, 0.18f), tint, shade(tint, 0.3f), thick, Color.White, 5f * density)
            } else {
                // The classic one: the white wavy token, its coloured heart and the arrow
                token(25f * density, Color.White, Color(0xFFEDF0F7), edge, thick, wavy = true)
                token(20f * density, light(tint, 0.3f), tint, shade(tint, 0.25f), 1.5f * density, wavy = true)
                pointer(11.5f * density, onTint, androidx.compose.ui.graphics.lerp(onTint, tint, 0.16f), shade(tint, 0.3f), 2f * density, null, 2.6f * density)
            }
        } else {
            // Where one faces: a soft fan that fades away, on the ground
            if (heading != null) {
                val reach = 46f * density
                leaned {
                    drawArc(
                        Brush.radialGradient(listOf(tint.copy(alpha = 0.6f), tint.copy(alpha = 0f)), flat, reach),
                        heading - 90f - 32f, 64f, useCenter = true, Offset(flat.x - reach, flat.y - reach), Size(reach * 2, reach * 2),
                    )
                }
            }
            token(12.5f * density, Color.White, Color(0xFFEDF0F7), edge, thick * 0.7f, wavy = true)
            token(8.5f * density, light(tint, 0.35f), tint, shade(tint, 0.25f), density, wavy = true)
        }
    }
}

/** How many strengths a building goes through as it fades in. */
private const val SHADES = 8
/** How long the chip takes to come or go, and how long it bears a lack of room, in milliseconds. */
private const val SIGN_FADE = 250L
private const val SIGN_PATIENCE = 1200L
private val SIGN_PLACES = listOf(0f to -1f, -1f to -0.6f, 1f to -0.6f, -1f to 0f, 1f to 0f, 0f to 1f, -1f to 1f, 1f to 1f)

/** Whether the stretch from [a] to [b] goes through [box]. */
internal fun crosses(a: Offset, b: Offset, box: Rect): Boolean {
    var t0 = 0f
    var t1 = 1f
    val d = b - a
    for ((p, q) in listOf(-d.x to a.x - box.left, d.x to box.right - a.x, -d.y to a.y - box.top, d.y to box.bottom - a.y)) {
        if (p == 0f) {
            if (q < 0f) return false
        } else {
            val t = q / p
            if (p < 0f) t0 = maxOf(t0, t) else t1 = minOf(t1, t)
            if (t0 > t1) return false
        }
    }
    return true
}
