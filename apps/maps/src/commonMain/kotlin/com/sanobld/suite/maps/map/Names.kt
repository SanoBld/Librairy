package com.sanobld.suite.maps.map

import com.sanobld.suite.maps.data.Travel
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.TileId
import com.sanobld.suite.maps.data.latAt
import com.sanobld.suite.maps.data.lonAt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The names and the marks of the places. Which ones are written is chosen now and then, not at each frame: a
 * moving map stays steady and fast. Each text is drawn once into a small picture.
 */
/** What can be left off the map: groups of places, and the names of the streets. */
enum class MapFilter(val key: String, vararg val kinds: PlaceKind) {
    Food("food", PlaceKind.Restaurant, PlaceKind.Cafe, PlaceKind.FastFood, PlaceKind.Bar, PlaceKind.Bakery),
    Shops("shops", PlaceKind.Supermarket, PlaceKind.Shop),
    Cars("cars", PlaceKind.Fuel, PlaceKind.Charging, PlaceKind.Parking, PlaceKind.Rest),
    Transport("transport", PlaceKind.Airport, PlaceKind.Train, PlaceKind.Bus, PlaceKind.BikeShare),
    Sights("sights", PlaceKind.Attraction, PlaceKind.Museum, PlaceKind.Park, PlaceKind.Culture, PlaceKind.Hotel, PlaceKind.Sport),
    Health("health", PlaceKind.Hospital, PlaceKind.Pharmacy, PlaceKind.Doctor),
    Services("services", PlaceKind.Bank, PlaceKind.Post, PlaceKind.School, PlaceKind.Worship, PlaceKind.Public, PlaceKind.Toilets),
    Streets("streets"),
    Buildings("buildings"),
    /** Home, work, favourites and contacts. */
    Mine("mine"),
    /** Works, jams, speed bumps and danger zones. */
    Alerts("alerts"),
}

internal class Names(private val measurer: TextMeasurer) {
    private class Label(val image: ImageBitmap, val width: Float, val height: Float)

    /** Something chosen to be written, where it is in the world. */
    private sealed class Item(val x: Double, val y: Double)
    private class Text(x: Double, y: Double, val key: String, val label: Label, val street: Float?, val shield: Color?) : Item(x, y)
    private class Mark(x: Double, y: Double, val spot: Spot, val radius: Float, val label: Label?) : Item(x, y)

    private val labels = HashMap<Pair<String, TextStyle>, Label>()

    /** When each name appeared: a new one fades in rather than popping. */
    private val born = HashMap<String, TimeMark>()
    /** Something is still appearing: draw again. */
    var fading = false
        private set

    /** Names and marks just left, fading out. */
    private val gone = HashMap<String, Pair<Item, TimeMark>>()

    private fun Item.id() = when (this) {
        is Text -> "t$key"
        is Mark -> "m${spot.name}:${spot.kind}:${(x * 1e6).toLong()}"
    }

    private fun appearing(item: Item): Float {
        val age = born[item.id()]?.elapsedNow()?.inWholeMilliseconds ?: return 1f
        if (age >= FADE_MS) return 1f
        fading = true
        return (age / FADE_MS.toFloat()).coerceAtLeast(0.1f)
    }
    private var labelColors: MapColors? = null
    private val glyphs = HashMap<PlaceKind, Path>()

    private var items: List<Item> = emptyList()
    private var chosenFor: List<Any?>? = null
    private var chosenAt: Camera? = null

    private fun DrawScope.label(value: String, style: TextStyle, halo: Color?): Label = labels.getOrPut(value to style) {
        val layout = measurer.measure(value, style, maxLines = 1, density = this)
        val edge = if (halo != null) measurer.measure(value, style.copy(color = halo, drawStyle = Stroke(3f * density, join = StrokeJoin.Round)), maxLines = 1, density = this) else null
        val pad = 2f * density
        val image = ImageBitmap((layout.size.width + 2 * pad).toInt().coerceAtLeast(1), (layout.size.height + 2 * pad).toInt().coerceAtLeast(1))
        CanvasDrawScope().draw(this, layoutDirection, Canvas(image), Size(image.width.toFloat(), image.height.toFloat())) {
            if (edge != null) drawText(edge, topLeft = Offset(pad, pad))
            // Fill is explicit: Android keeps the stroke of the halo on the shared text paint otherwise
            drawText(layout, topLeft = Offset(pad, pad), drawStyle = Fill)
        }
        Label(image, layout.size.width.toFloat(), layout.size.height.toFloat())
    }

    private fun DrawScope.write(label: Label, corner: Offset, alpha: Float = 1f) {
        val pad = 2f * density
        translate(corner.x - pad, corner.y - pad) { drawImage(label.image, alpha = alpha, filterQuality = FilterQuality.Low) }
    }

    fun DrawScope.draw(
        camera: Camera, lens: Lens?, area: Rect, held: List<Pair<TileId, TileData>>, c: MapColors, marks: Boolean,
        /** Where nothing is written: the position, the destination. */
        clear: List<Offset>, hits: MutableList<Pair<Rect, SpotHit>>,
        hidden: Set<MapFilter> = emptySet(),
    ) {
        if (hidden != left) {
            left = hidden
            chosenFor = null
            ordered = null
        }
        if (labelColors != c || labels.size > 700) {
            labels.clear()
            labelColors = c
            chosenFor = null
        }
        val key = listOf(held.map { it.first }, (camera.zoom * 3).toInt(), c, marks, lens != null, size)
        val last = chosenAt
        val moved = last == null || (camera.toScreen(last.center, size, density) - Offset(size.width * camera.anchorX, size.height * camera.anchorY)).getDistance() > 72 * density ||
            abs((camera.bearing - last.bearing + 540) % 360 - 180) > 20
        if (key != chosenFor || moved) {
            val before = items
            items = choose(camera, lens, area, held, c, marks, clear)
            val now = TimeSource.Monotonic.markNow()
            val staying = items.mapTo(HashSet()) { it.id() }
            for (old in before) if (old.id() !in staying) gone[old.id()] = old to now
            gone.keys.removeAll(staying)
            val kept = items.associate { it.id() to (born[it.id()] ?: now) }
            born.clear()
            born.putAll(kept)
            chosenFor = key
            chosenAt = camera
        }
        fun flat(x: Double, y: Double) = camera.toScreen(x, y, size, density)
        fun seen(at: Offset) = lens?.project(at) ?: at
        fading = false
        val inside = area.inflate(64f * density)
        val screen = Rect(-80f * density, -40f * density, size.width + 80f * density, size.height + 40f * density)
        val leaving = gone.values.iterator()
        while (leaving.hasNext()) {
            val (item, since) = leaving.next()
            val age = since.elapsedNow().inWholeMilliseconds
            if (age >= FADE_MS) leaving.remove() else {
                fading = true
                paint(item, 1f - age / FADE_MS.toFloat(), camera, lens, inside, screen, c, null)
            }
        }
        for (item in items) paint(item, appearing(item), camera, lens, inside, screen, c, hits)
    }

    private fun DrawScope.paint(
        item: Item, shown: Float, camera: Camera, lens: Lens?, inside: Rect, screen: Rect, c: MapColors, hits: MutableList<Pair<Rect, SpotHit>>?,
    ) {
        fun flat(x: Double, y: Double) = camera.toScreen(x, y, size, density)
        fun seen(at: Offset) = lens?.project(at) ?: at
        val f = flat(item.x, item.y)
        if (!inside.contains(f)) return
        val at = seen(f)
        if (!screen.contains(at)) return
        when (item) {
            is Text -> {
                val w = item.label.width
                val h = item.label.height
                var angle = 0f
                if (item.street != null) {
                    // The direction of the street as it is seen
                    val a = item.street * PI / 180
                    val step = 1e-7
                    val to = seen(flat(item.x + cos(a) * step, item.y + sin(a) * step)) - at
                    angle = (atan2(to.y, to.x) * 180 / PI).toFloat()
                    while (angle > 90) angle -= 180
                    while (angle < -90) angle += 180
                }
                val corner = Offset(at.x - w / 2, at.y - h / 2)
                if (item.shield != null) drawRoundRect(item.shield, corner - Offset(4f * density, density), Size(w + 8f * density, h + 2f * density), CornerRadius(4f * density), alpha = shown)
                rotate(angle, at) { write(item.label, corner, shown) }
            }
            is Mark -> {
                // The marks pop up as they appear and fade as they go
                var whole = Rect.Zero
                faded(shown, at, 200f * density) { scale(0.5f + 0.5f * shown, at) { whole = mark(item, at, c) } }
                if (hits != null) {
                    val world = LatLon(latAt(item.y), lonAt(item.x))
                    hits += whole.inflate(6f * density) to SpotHit(item.spot.name, item.spot.kind, world)
                }
            }
        }
    }

    /** Material You: a soft shape in the tone of the kind, warmed by the colour of the phone, its icon on it. */
    private fun DrawScope.mark(item: Mark, at: Offset, c: MapColors): Rect {
        val spot = item.spot
        val r = item.radius
        val tone = lerp(spot.kind.color(), c.accent, 0.2f)
        val container = lerp(tone, if (c.dark) Color(0xFF1B1B1F) else Color.White, if (c.dark) 0.45f else 0.74f)
        val ink = lerp(tone, if (c.dark) Color.White else Color.Black, if (c.dark) 0.7f else 0.38f)
        val cookie = spot.kind.importance <= 1
        // A known shop front wears its own logo, on white
        val brand = brandOf(spot.name, spot.kind.key)
        if (brand != null) {
            val wide = r * 1.15f
            drawCircle(Color(0x33000000), wide + 1.5f * density, at + Offset(0f, density))
            drawCircle(Color.White, wide + 1.2f * density, at)
            val half = wide * 0.72f
            withTransform({
                translate(at.x - half, at.y - half)
                scale(half / 12f, half / 12f, Offset.Zero)
            }) { drawPath(brand.shape(), brand.ink) }
        }
        fun shape(radius: Float, color: Color, dy: Float = 0f) {
            if (cookie) withTransform({
                translate(at.x, at.y + dy)
                scale(radius, radius, Offset.Zero)
            }) { drawPath(cookiePath, color) }
            else drawRoundRect(color, Offset(at.x - radius, at.y - radius + dy), Size(radius * 2, radius * 2), CornerRadius(radius * 0.72f))
        }
        if (brand == null) {
            shape(r + 1.6f * density, Color(0x33000000), density)
            shape(r + 1.4f * density, c.halo)
            shape(r, container)
            val glyph = glyphs.getOrPut(spot.kind) { spot.kind.icon().outline() }
            withTransform({
                translate(at.x - r * 0.68f, at.y - r * 0.68f)
                scale(r * 1.36f / 24f, r * 1.36f / 24f, Offset.Zero)
            }) { drawPath(glyph, ink) }
        }
        val box = Rect(at.x - r, at.y - r, at.x + r, at.y + r)
        val label = item.label ?: return box
        write(label, Offset(at.x + r + 3 * density, at.y - label.height / 2))
        return Rect(box.left, min(box.top, at.y - label.height / 2), at.x + r + 3 * density + label.width, max(box.bottom, at.y + label.height / 2))
    }

    /** From which zoom a kind of place is marked. */
    private fun zoomFor(kind: PlaceKind, mode: MapMode): Double = when {
        mode == MapMode.Transit && (kind == PlaceKind.Train || kind == PlaceKind.Bus) -> if (kind == PlaceKind.Train) 11.0 else 14.0
        else -> when (kind.importance) { 0 -> 12.0; 1 -> 14.0; 2 -> 14.5; 3 -> 14.9; 4 -> 15.4; 5 -> 16.4; else -> 17.0 }
    }

    /** What is written, from the most important down, none over another, a little beyond the screen too. */
    private fun DrawScope.choose(
        camera: Camera, lens: Lens?, area: Rect, held: List<Pair<TileId, TileData>>, c: MapColors, marks: Boolean, clear: List<Offset>,
    ): List<Item> {
        val (all, spots) = order(held, camera.zoom, c.mode, marks)
        val out = mutableListOf<Item>()
        val taken = mutableListOf<Rect>()
        val written = mutableSetOf<String>()
        for (at in clear) taken += Rect(at.x - 18 * density, at.y - 28 * density, at.x + 18 * density, at.y + 18 * density)
        val near = Rect(-90f * density, -90f * density, size.width + 90f * density, size.height + 90f * density)
        fun world(id: TileId, x: Float, y: Float): Pair<Double, Double> {
            val n = (1 shl id.z).toDouble()
            return (id.x + x / EXTENT) / n to (id.y + y / EXTENT) / n
        }
        fun seen(p: Pair<Double, Double>): Offset? {
            val f = camera.toScreen(p.first, p.second, size, density)
            if (!area.inflate(64f * density).contains(f)) return null
            return (lens?.project(f) ?: f).takeIf { near.contains(it) }
        }

        fun name(name: Name, id: TileId) {
            // At the wheel, footpaths and door numbers are only noise
            if (c.travel == Travel.Car && (name.foot || name.kind == NameKind.Number)) return
            val p = world(id, name.x, name.y)
            val at = seen(p) ?: return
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
            // Not on a piece of road shorter than its name
            if (name.kind == NameKind.Street && name.length * camera.worldSize(density) / (1 shl id.z) / EXTENT < value.length * 5 * density * 0.6f) return
            val label = label(value, style, if (name.kind == NameKind.Shield) null else c.halo)
            val w = label.width
            val h = label.height
            val turned = if (name.kind == NameKind.Street) abs(name.angle - camera.bearing) * PI / 180 else 0.0
            val bw = (w * abs(cos(turned)) + h * abs(sin(turned))).toFloat()
            val bh = (w * abs(sin(turned)) + h * abs(cos(turned))).toFloat()
            val box = Rect(at.x - bw / 2 - 4, at.y - bh / 2 - 4, at.x + bw / 2 + 4, at.y + bh / 2 + 4)
            if (taken.any { it.overlaps(box) }) return
            taken += box
            written += name.text
            val shield = if (name.kind != NameKind.Shield) null else if (name.rank == 0) Color(0xFF2F62C9) else Color(0xFFC8453D)
            out += Text(p.first, p.second, "${name.text}:${(p.first * 1e5).toLong()}", label, name.angle.takeIf { name.kind == NameKind.Street }, shield)
        }

        fun spot(spot: Spot, id: TileId) {
            val p = world(id, spot.x, spot.y)
            val at = seen(p) ?: return
            val r = (if (spot.kind.importance <= 1) 10f else 8.5f) * density
            val box = Rect(at.x - r - 2, at.y - r - 2, at.x + r + 2, at.y + r + 2)
            if (taken.any { it.overlaps(box) }) return
            var whole = box
            var label: Label? = null
            // The name beside the mark, when there is room
            if (spot.name.isNotEmpty() && camera.zoom >= zoomFor(spot.kind, c.mode) + 0.3) {
                val style = TextStyle(lerp(spot.kind.color(), c.text, if (c.dark || c.mode == MapMode.Satellite) 0.75f else 0.35f), 11.sp, FontWeight.SemiBold)
                val made = label(if (spot.name.length > 26) spot.name.take(25).trimEnd() + "…" else spot.name, style, c.halo)
                val side = Rect(at.x + r + 3 * density, at.y - made.height / 2, at.x + r + 3 * density + made.width, at.y + made.height / 2)
                if (taken.none { it.overlaps(side) }) {
                    label = made
                    whole = Rect(box.left, min(box.top, side.top), side.right, max(box.bottom, side.bottom))
                }
            }
            taken += whole
            out += Mark(p.first, p.second, spot, r, label)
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
            if (taken.size - start >= 60) break
            if (n.kind > NameKind.Place) name(n, id)
        }
        return out
    }

    private var left: Set<MapFilter> = emptySet()
    private var ordered: Pair<List<Any>, Pair<List<Pair<Name, TileId>>, List<Pair<Spot, TileId>>>>? = null

    private fun order(held: List<Pair<TileId, TileData>>, zoom: Double, mode: MapMode, marks: Boolean): Pair<List<Pair<Name, TileId>>, List<Pair<Spot, TileId>>> {
        val key = listOf(held.map { it.first }, (zoom * 5).toInt(), mode, marks)
        ordered?.takeIf { it.first == key }?.let { return it.second }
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
                if (zoom >= from && !(name.kind == NameKind.Street && MapFilter.Streets in left)) all += name to id
            }
            if (marks) for (spot in tile.spots) if (zoom >= zoomFor(spot.kind, mode) && left.none { spot.kind in it.kinds }) spots += spot to id
        }
        all.sortWith(compareBy({ it.first.kind }, { it.first.rank }))
        spots.sortWith(compareBy({ !(mode == MapMode.Transit && it.first.kind == PlaceKind.Train) }, { it.first.kind.importance > 1 }, { it.first.rank }, { it.first.kind.importance }))
        return (all to spots).also { ordered = key to it }
    }
}
