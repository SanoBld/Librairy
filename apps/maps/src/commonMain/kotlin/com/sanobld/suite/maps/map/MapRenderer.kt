package com.sanobld.suite.maps.map

import androidx.compose.ui.geometry.Offset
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
    val saved: List<LatLon> = emptyList(),
    val me: LatLon? = null,
    val heading: Double? = null,
    val accuracy: Float = 0f,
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
    /** The position is where the camera looks: it stays still while the map glides under it. */
    val meCentered: Boolean = false,
    /** Ends of the road events on the way. */
    val events: List<LatLon> = emptyList(),
)

/** A mark of the map that can be touched. */
data class SpotHit(val name: String, val kind: PlaceKind, val point: LatLon)

/** Draws the map. Keeps the measured texts from one frame to the next. */
class MapRenderer(private val measurer: TextMeasurer) {
    private val texts = HashMap<String, TextLayoutResult>()
    private var textColors: MapColors? = null
    private val glyphs = HashMap<PlaceKind, Path>()
    private val hits = ArrayList<Pair<Rect, SpotHit>>()

    /** The wavy circle of Material You, of radius 1. */
    private val cookiePath = Path().apply {
        for (i in 0..72) {
            val a = i * kotlin.math.PI / 36
            val r = 1.04 + 0.07 * kotlin.math.cos(9 * a)
            val x = (r * kotlin.math.cos(a)).toFloat()
            val y = (r * kotlin.math.sin(a)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    /** The place marked under the finger, if there is one. */
    fun spotAt(at: Offset): SpotHit? = hits.lastOrNull { it.first.contains(at) }?.second

    fun DrawScope.draw(
        camera: Camera, tiles: TileStore<TileData>, colors: MapColors, overlay: Overlay, buildings: Boolean = true,
        /** Satellite pictures under the lines, in that mode. */
        pictures: TileStore<ImageBitmap>? = null,
        /** Marks of the shops, stations... */
        marks: Boolean = true,
    ) {
        drawRect(colors.land)
        if (colors.mode == MapMode.Satellite && pictures != null) satellite(camera, pictures)
        val drawn = visibleCells(camera).map { id -> id to source(tiles, id) }
        ground(camera, drawn, colors, buildings)
        routes(camera, overlay, colors)
        names(camera, drawn, colors, marks, overlay)
        for (p in overlay.saved) dot(camera.toScreen(p, size, density), 7f * density, colors.marker, colors.halo)
        overlay.parked?.let { parked(camera.toScreen(it, size, density), colors) }
        for (p in overlay.found) dot(camera.toScreen(p, size, density), 7f * density, colors.route, Color.White)
        for (p in overlay.stops) dot(camera.toScreen(p, size, density), 9f * density, colors.routeCasing, Color.White)
        overlay.destination?.let { pin(camera.toScreen(it, size, density), colors) }
        for (p in overlay.events) event(camera.toScreen(p, size, density))
        (if (overlay.meCentered) camera.center else overlay.me)?.let { me(camera, it, overlay, colors) }
    }

    private fun DrawScope.satellite(camera: Camera, store: TileStore<ImageBitmap>) {
        var waiting = false
        for (cell in visibleCells(camera, (camera.zoom + 0.5).toInt().coerceIn(0, 18))) {
            var data = cell
            var image = store.get(data)
            // While it is on its way, the part of a picture above that covers the same ground
            var up = 0
            while (image == null && up < 5 && data.z > 0) {
                data = data.parent()
                up++
                image = store.peek(data)
            }
            if (image == null) {
                waiting = true
                continue
            }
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
        if (waiting) drawRect(Color(0x22000000))
    }

    /** The squares of the ground on screen. Above the zoom of the data (14), a square is a part of a tile. */
    private fun DrawScope.visibleCells(camera: Camera, z: Int = floor(camera.zoom - 0.3).toInt().coerceIn(0, 18)): List<TileId> {
        val n = 1 shl z
        val corners = listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height))
            .map { camera.toWorld(it, size, density) }
        val x0 = floor(corners.minOf { it.first } * n).toInt().coerceIn(0, n - 1)
        val x1 = floor(corners.maxOf { it.first } * n).toInt().coerceIn(0, n - 1)
        val y0 = floor(corners.minOf { it.second } * n).toInt().coerceIn(0, n - 1)
        val y1 = floor(corners.maxOf { it.second } * n).toInt().coerceIn(0, n - 1)
        val out = mutableListOf<TileId>()
        for (x in x0..min(x1, x0 + 11)) for (y in y0..min(y1, y0 + 11)) out += TileId(z, x, y)
        return out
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
    private class Picture(val held: TileId, val size: Int, val image: ImageBitmap)

    private val cells = LinkedHashMap<TileId, Picture>()
    private var drawnWith: Triple<MapColors, Boolean, Int>? = null

    /** Some pictures are still the ones of another zoom: draw again. */
    var pending = false
        private set

    private fun DrawScope.ground(camera: Camera, wantedCells: List<Pair<TileId, Pair<TileId, TileData>?>>, colors: MapColors, buildings: Boolean) {
        val withBuildings = buildings && camera.zoom >= 14.5 && colors.mode != MapMode.Satellite
        // The height of the buildings goes up the screen: redrawn when the map has turned enough
        val turn = if (withBuildings && camera.zoom >= 15.5) ((camera.bearing / 30).roundToInt() * 30 + 360) % 360 else -1
        if (drawnWith != Triple(colors, withBuildings, turn)) {
            cells.clear()
            drawnWith = Triple(colors, withBuildings, turn)
        }
        pending = false
        var budget = 3
        val world = camera.worldSize(density)
        for ((cell, data) in wantedCells) {
            val (held, tile) = data ?: continue
            val n = (1 shl cell.z).toDouble()
            val side = (world / n).toFloat()
            // Sizes in steps, so that a slow zoom does not draw everything at each frame
            val wanted = ((side / 96).roundToInt() * 96).coerceIn(192, 960)
            var picture = cells.remove(cell)
            val exact = picture != null && picture.held == held && picture.size == wanted
            if (picture == null || picture.held != held || (!exact && budget > 0)) {
                picture = Picture(held, wanted, picture(cell, held, tile, wanted, side, camera.zoom, colors, withBuildings, turn))
                budget--
            } else if (!exact) {
                pending = true
            }
            cells[cell] = picture
            val origin = camera.toScreen(cell.x / n, cell.y / n, size, density)
            withTransform({
                translate(origin.x, origin.y)
                rotate(-camera.bearing.toFloat(), Offset.Zero)
                // Half a pixel of overlap hides the seam between two squares
                val scale = (side + 1f) / picture.image.width
                scale(scale, scale, Offset.Zero)
            }) { drawImage(picture.image, filterQuality = FilterQuality.Low) }
        }
        while (cells.size > maxOf(32, wantedCells.size + 8)) cells.remove(cells.keys.first())
    }

    /** Draws the square [cell] from the tile [held] into [px] pixels, which will cover [side] pixels of the screen. */
    private fun DrawScope.picture(cell: TileId, held: TileId, tile: TileData, px: Int, side: Float, zoom: Double, c: MapColors, buildings: Boolean, turn: Int): ImageBitmap {
        val image = ImageBitmap(px, px)
        val part = EXTENT / (1 shl (cell.z - held.z))
        val left = (cell.x - (held.x shl (cell.z - held.z))) * part
        val top = (cell.y - (held.y shl (cell.z - held.z))) * part
        val scale = px / part
        // Widths are meant on screen: the picture is stretched by side / px when shown
        val shrink = px / side
        val screen = Density(density * shrink, fontScale)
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
            val h = min(b.height * perMetre, 22f * density) / scale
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
            Paint.Path -> roadWidth(paint, zoom).let { w ->
                if (w > 0) drawPath(path, c.path, style = stroke(w / scale, dashed(1.5f * w, 2.5f * w)))
            }
            Paint.Cycleway -> {
                val strong = c.mode == MapMode.Bike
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

    private fun DrawScope.routes(camera: Camera, overlay: Overlay, c: MapColors) {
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
        for (zone in overlay.zones) if (zone.size > 1) drawPath(path(zone, 0, zone.lastIndex), Color(0xCCF08A00), style = stroke(22f * density))
        val from = overlay.passed.coerceIn(0, points.lastIndex)
        if (from > 0) drawPath(path(points, 0, from), c.routeOther, style = stroke(6f * density))
        if (from < points.lastIndex) {
            val ahead = path(points, from, points.lastIndex)
            drawPath(ahead, c.routeCasing, style = stroke(11f * density))
            drawPath(ahead, c.route, style = stroke(7f * density))
        }
    }

    private fun DrawScope.text(value: String, style: TextStyle): TextLayoutResult =
        texts.getOrPut("${style.fontSize.value}|${style.color.value}|$value|${style.drawStyle != null}|${style.fontStyle != null}") {
            measurer.measure(value, style, maxLines = 1, density = this)
        }

    /** A name with its halo, turned by [angle] around [at]. */
    private fun DrawScope.write(value: String, style: TextStyle, corner: Offset, c: MapColors, angle: Float = 0f, at: Offset = corner) {
        val layout = text(value, style)
        val halo = text(value, style.copy(color = c.halo, drawStyle = Stroke(3f * density, join = StrokeJoin.Round)))
        rotate(angle, at) {
            drawText(halo, topLeft = corner)
            // Fill is explicit: Android keeps the stroke of the halo on the shared text paint otherwise
            drawText(layout, topLeft = corner, drawStyle = Fill)
        }
    }

    /** From which zoom a kind of place is marked. */
    private fun zoomFor(kind: PlaceKind, mode: MapMode): Double = when {
        mode == MapMode.Transit && (kind == PlaceKind.Train || kind == PlaceKind.Bus) -> if (kind == PlaceKind.Train) 11.0 else 14.0
        else -> when (kind.importance) { 0 -> 12.0; 1 -> 14.0; 2 -> 14.5; 3 -> 14.9; 4 -> 15.4; 5 -> 16.4; else -> 17.0 }
    }

    private fun DrawScope.names(camera: Camera, drawn: List<Pair<TileId, Pair<TileId, TileData>?>>, c: MapColors, marks: Boolean, overlay: Overlay) {
        if (textColors != c || texts.size > 2500) {
            texts.clear()
            textColors = c
        }
        hits.clear()
        val held = drawn.mapNotNull { it.second }.distinctBy { it.first }
        // Gathering and ordering is the same from one frame to the next: kept while nothing changes
        val key = listOf(held.map { it.first }, (camera.zoom * 5).toInt(), c.mode, marks)
        val (all, spots) = ordered?.takeIf { it.first == key }?.second ?: order(held, camera.zoom, c.mode, marks).also { ordered = key to it }
        val taken = mutableListOf<Rect>()
        val written = mutableSetOf<String>()
        // Nothing is written under the position nor under the destination
        for (p in listOfNotNull(overlay.me, overlay.destination)) {
            val at = camera.toScreen(p, size, density)
            taken += Rect(at.x - 16 * density, at.y - 26 * density, at.x + 16 * density, at.y + 16 * density)
        }
        fun screen(id: TileId, x: Float, y: Float): Offset {
            val n = (1 shl id.z).toDouble()
            return camera.toScreen((id.x + x / EXTENT) / n, (id.y + y / EXTENT) / n, size, density)
        }
        fun outside(at: Offset) = at.x < 0 || at.y < 0 || at.x > size.width || at.y > size.height

        fun name(name: Name, id: TileId) {
            val at = screen(id, name.x, name.y)
            if (outside(at)) return
            if (name.kind != NameKind.Number && name.text in written) return
            val style = when (name.kind) {
                NameKind.Town -> TextStyle(c.text, 16.sp, FontWeight.Bold)
                NameKind.Place -> TextStyle(c.minorText, 12.sp, FontWeight.SemiBold, letterSpacing = 0.6.sp)
                NameKind.Water -> TextStyle(c.waterText, 12.sp, FontWeight.Medium, fontStyle = FontStyle.Italic)
                NameKind.Peak -> TextStyle(c.minorText, 11.sp, FontWeight.SemiBold)
                NameKind.Shield -> TextStyle(Color.White, 10.sp, FontWeight.Bold)
                NameKind.Street -> TextStyle(c.text, 11.sp, FontWeight.Medium)
                NameKind.Number -> TextStyle(c.minorText, 9.sp)
            }
            val value = if (name.kind == NameKind.Place) name.text.uppercase() else name.text
            val layout = text(value, style)
            val w = layout.size.width.toFloat()
            val h = layout.size.height.toFloat()
            var angle = 0f
            if (name.kind == NameKind.Street) {
                // Not on a piece of road shorter than its name
                if (name.length * camera.worldSize(density) / (1 shl id.z) / EXTENT < w * 0.6f) return
                angle = name.angle - camera.bearing.toFloat()
                while (angle > 90) angle -= 180
                while (angle < -90) angle += 180
            }
            val turned = kotlin.math.abs(angle) * (kotlin.math.PI / 180)
            val bw = (w * kotlin.math.cos(turned) + h * kotlin.math.sin(turned)).toFloat()
            val bh = (w * kotlin.math.sin(turned) + h * kotlin.math.cos(turned)).toFloat()
            val box = Rect(at.x - bw / 2 - 4, at.y - bh / 2 - 4, at.x + bw / 2 + 4, at.y + bh / 2 + 4)
            if (taken.any { it.overlaps(box) }) return
            taken += box
            written += name.text
            val corner = Offset(at.x - w / 2, at.y - h / 2)
            if (name.kind == NameKind.Shield) {
                drawRoundRect(
                    if (name.rank == 0) Color(0xFF2F62C9) else Color(0xFFC8453D), corner - Offset(4f * density, density),
                    Size(w + 8f * density, h + 2f * density), CornerRadius(4f * density),
                )
                drawText(layout, topLeft = corner, drawStyle = Fill)
            } else write(value, style, corner, c, angle, at)
        }

        fun spot(spot: Spot, id: TileId) {
            val at = screen(id, spot.x, spot.y)
            if (outside(at)) return
            val r = (if (spot.kind.importance <= 1) 10f else 8.5f) * density
            val box = Rect(at.x - r - 2, at.y - r - 2, at.x + r + 2, at.y + r + 2)
            if (taken.any { it.overlaps(box) }) return
            var whole = box
            // The name beside the mark, when there is room
            val style = TextStyle(lerp(spot.kind.color(), c.text, if (c.dark || c.mode == MapMode.Satellite) 0.75f else 0.35f), 11.sp, FontWeight.SemiBold)
            val label = spot.name.takeIf { it.isNotEmpty() && camera.zoom >= zoomFor(spot.kind, c.mode) + 0.3 }
            var corner: Offset? = null
            var value = ""
            if (label != null) {
                value = if (label.length > 26) label.take(25).trimEnd() + "…" else label
                val layout = text(value, style)
                val w = layout.size.width.toFloat()
                val h = layout.size.height.toFloat()
                val side = Rect(at.x + r + 3 * density, at.y - h / 2, at.x + r + 3 * density + w, at.y + h / 2)
                if (taken.none { it.overlaps(side) }) {
                    corner = side.topLeft
                    whole = Rect(box.left, min(box.top, side.top), side.right, max(box.bottom, side.bottom))
                }
            }
            taken += whole
            // Material You: a soft shape in the tone of the kind, warmed by the colour of the phone, its icon on it
            val tone = lerp(spot.kind.color(), c.route, 0.2f)
            val container = lerp(tone, if (c.dark) Color(0xFF1B1B1F) else Color.White, if (c.dark) 0.45f else 0.74f)
            val ink = lerp(tone, if (c.dark) Color.White else Color.Black, if (c.dark) 0.7f else 0.38f)
            val cookie = spot.kind.importance <= 1
            fun shape(radius: Float, color: Color, dy: Float = 0f) {
                if (cookie) withTransform({
                    translate(at.x, at.y + dy)
                    scale(radius, radius, Offset.Zero)
                }) { drawPath(cookiePath, color) }
                else drawRoundRect(color, Offset(at.x - radius, at.y - radius + dy), Size(radius * 2, radius * 2), CornerRadius(radius * 0.72f))
            }
            shape(r + 1.6f * density, Color(0x33000000), density)
            shape(r + 1.4f * density, c.halo)
            shape(r, container)
            val glyph = glyphs.getOrPut(spot.kind) { spot.kind.icon().outline() }
            withTransform({
                translate(at.x - r * 0.68f, at.y - r * 0.68f)
                scale(r * 1.36f / 24f, r * 1.36f / 24f, Offset.Zero)
            }) { drawPath(glyph, ink) }
            corner?.let { write(value, style, it, c) }
            val n = (1 shl id.z).toDouble()
            val touch = whole.inflate(6f * density)
            hits += touch to SpotHit(spot.name, spot.kind, LatLon(latAt((id.y + spot.y / EXTENT) / n), lonAt((id.x + spot.x / EXTENT) / n)))
        }

        // Towns and districts first, then the places, then the streets
        var count = 0
        for ((n, id) in all) if (n.kind <= NameKind.Place && count < 30) { name(n, id); count++ }
        val before = taken.size
        for ((s, id) in spots) {
            if (taken.size - before >= 45) break
            spot(s, id)
        }
        val start = taken.size
        for ((n, id) in all) {
            if (taken.size - start >= 70) break
            if (n.kind > NameKind.Place) name(n, id)
        }
    }

    private var ordered: Pair<List<Any>, Pair<List<Pair<Name, TileId>>, List<Pair<Spot, TileId>>>>? = null

    private fun order(held: List<Pair<TileId, TileData>>, zoom: Double, mode: MapMode, marks: Boolean): Pair<List<Pair<Name, TileId>>, List<Pair<Spot, TileId>>> {
        val all = mutableListOf<Pair<Name, TileId>>()
        val spots = mutableListOf<Pair<Spot, TileId>>()
        for ((id, tile) in held) {
            for (name in tile.names) {
                val from = when (name.kind) {
                    NameKind.Street -> if (name.rank == 3) 16.0 else 14.0
                    NameKind.Place -> 11.0
                    NameKind.Shield -> if (name.rank == 0) 9.0 else 12.0
                    NameKind.Number -> 17.6
                    NameKind.Peak -> 11.0
                    else -> 0.0
                }
                if (zoom >= from) all += name to id
            }
            if (marks) for (spot in tile.spots) if (zoom >= zoomFor(spot.kind, mode)) spots += spot to id
        }
        all.sortWith(compareBy({ it.first.kind }, { it.first.rank }))
        spots.sortWith(compareBy({ !(mode == MapMode.Transit && it.first.kind == PlaceKind.Train) }, { it.first.kind.importance > 1 }, { it.first.rank }, { it.first.kind.importance }))
        return all to spots
    }

    private fun DrawScope.event(at: Offset) {
        val r = 11f * density
        drawCircle(Color.White, r + 2f * density, at)
        drawCircle(Color(0xFFD9480F), r, at)
        drawLine(Color.White, at - Offset(0f, r * 0.5f), at + Offset(0f, r * 0.12f), 3f * density, StrokeCap.Round)
        drawCircle(Color.White, 1.8f * density, at + Offset(0f, r * 0.52f))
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

    private fun DrawScope.pin(at: Offset, c: MapColors) {
        val r = 13f * density
        val head = Offset(at.x, at.y - 2f * r)
        val tail = Path().apply {
            moveTo(at.x, at.y)
            lineTo(head.x - r * 0.8f, head.y + r * 0.55f)
            lineTo(head.x + r * 0.8f, head.y + r * 0.55f)
            close()
        }
        drawOval(Color(0x40000000), Offset(at.x - r * 0.5f, at.y - r * 0.18f), androidx.compose.ui.geometry.Size(r, r * 0.36f))
        drawPath(tail, c.marker)
        drawCircle(c.marker, r, head)
        drawCircle(c.onMarker, r * 0.4f, head)
    }

    private fun DrawScope.me(camera: Camera, p: LatLon, overlay: Overlay, c: MapColors) {
        val at = camera.toScreen(p, size, density)
        if (overlay.accuracy > 0 && !overlay.arrow) {
            val metres = 40_075_016.0 * kotlin.math.cos(p.lat * kotlin.math.PI / 180)
            val radius = (overlay.accuracy / metres * camera.worldSize(density)).toFloat()
            if (radius > 16 * density) drawCircle(c.me.copy(alpha = 0.14f), radius, at)
        }
        val heading = overlay.heading?.let { (it - camera.bearing).toFloat() }
        if (overlay.arrow) {
            drawCircle(Color(0x33000000), 21f * density, at)
            drawCircle(c.halo.copy(alpha = 1f), 19f * density, at)
            val s = 13f * density
            rotate(heading ?: 0f, at) {
                drawPath(Path().apply {
                    moveTo(at.x, at.y - s)
                    lineTo(at.x + s * 0.8f, at.y + s * 0.8f)
                    lineTo(at.x, at.y + s * 0.35f)
                    lineTo(at.x - s * 0.8f, at.y + s * 0.8f)
                    close()
                }, c.me)
            }
        } else {
            if (heading != null) rotate(heading, at) {
                drawPath(Path().apply {
                    moveTo(at.x, at.y - 24f * density)
                    lineTo(at.x + 9f * density, at.y - 9f * density)
                    lineTo(at.x - 9f * density, at.y - 9f * density)
                    close()
                }, c.me.copy(alpha = 0.7f))
            }
            dot(at, 8f * density, c.me, Color.White)
        }
    }
}
