package com.sanobld.suite.maps.map

import androidx.compose.ui.graphics.Path
import com.sanobld.suite.maps.data.MvtFeature
import com.sanobld.suite.maps.data.MvtLayer
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.decodeTile

/** What a tile draws, from the bottom up: the areas first (up to [Building]), then the lines. */
internal enum class Paint {
    Residential, Commercial, Industrial, School, Hospital, Sand, Park, Wood, Water, River, Plaza, Building,
    Ferry, Path, Cycleway, Service, Minor, Secondary, Primary, Motorway, Rail, Subway, Boundary,
}

internal enum class NameKind { Town, Place, Water, Peak, Shield, Street, Number }

/** A name to write: [x], [y] in tile units, [angle] in degrees for a street. */
internal class Name(
    val text: String, val x: Float, val y: Float, val kind: NameKind, val rank: Int, val angle: Float = 0f, val length: Float = 0f,
    /** A way no car takes: a passage, a footpath, a flight of steps. */
    val foot: Boolean = false,
)

/** A place of the map: shop, station, museum... [x], [y] in tile units. */
internal class Spot(val name: String, val kind: PlaceKind, val x: Float, val y: Float, val rank: Int)

/** The outline of one building, x, y, x, y in tile units, and its height in metres. */
internal class Block(val ring: FloatArray, val height: Float) {
    /** Which way round the outline goes (1 or -1), and so which side of a wall is out: worked out once. */
    val way: Float = run {
        var turn = 0f
        for (i in 0 until ring.size - 3 step 2) turn += ring[i] * ring[i + 3] - ring[i + 2] * ring[i + 1]
        if (turn >= 0) 1f else -1f
    }
}

/** A tile ready to draw: one path for each kind of drawing, in units of 0..4096. */
class TileData internal constructor(
    internal val shapes: Map<Paint, Path>,
    internal val names: List<Name>,
    internal val spots: List<Spot> = emptyList(),
    internal val blocks: List<Block> = emptyList(),
)

internal const val EXTENT = 4096f

private val layers = setOf(
    "park", "landcover", "landuse", "water", "waterway", "building", "transportation", "boundary", "place", "transportation_name",
    "poi", "housenumber", "water_name", "mountain_peak", "aerodrome_label",
)

fun readTile(bytes: ByteArray): TileData = prepare(decodeTile(bytes, layers))

internal fun prepare(found: List<MvtLayer>): TileData {
    val shapes = HashMap<Paint, Path>()
    val names = mutableListOf<Name>()
    val spots = mutableListOf<Spot>()
    val blocks = mutableListOf<Block>()
    for (layer in found) {
        val k = EXTENT / layer.extent
        for (f in layer.features) {
            when (layer.name) {
                "place", "transportation_name" -> {
                    name(layer.name, f, k)?.let(names::add)
                    if (layer.name == "transportation_name") shield(f, k)?.let(names::add)
                }
                "water_name" -> point(f, k)?.let { (x, y) -> label(f)?.let { names.add(Name(it, x, y, NameKind.Water, 5)) } }
                "mountain_peak" -> point(f, k)?.let { (x, y) ->
                    label(f)?.let { n ->
                        val height = (f.tags["ele"] as? Long)?.let { " · $it m" }.orEmpty()
                        names.add(Name("▲ $n$height", x, y, NameKind.Peak, (f.tags["rank"] as? Long ?: 9L).toInt()))
                    }
                }
                "housenumber" -> point(f, k)?.let { (x, y) ->
                    (f.tags["housenumber"] as? String)?.let { names.add(Name(it, x, y, NameKind.Number, 9)) }
                }
                "poi" -> spot(f, k)?.let(spots::add)
                "aerodrome_label" -> point(f, k)?.let { (x, y) -> label(f)?.let { spots.add(Spot(it, PlaceKind.Airport, x, y, 0)) } }
                else -> {
                    val paint = paintOf(layer.name, f) ?: continue
                    val closed = f.type == 3
                    // A line layer also holds areas (places), which would be drawn as odd loops
                    val wantsArea = paint <= Paint.Building && paint != Paint.River
                    if (closed != wantsArea) continue
                    val path = shapes.getOrPut(paint) { Path() }
                    for (part in f.parts) {
                        if (part.size < 4) continue
                        path.moveTo(part[0] * k, part[1] * k)
                        for (i in 2 until part.size step 2) path.lineTo(part[i] * k, part[i + 1] * k)
                        if (closed) path.close()
                        if (paint == Paint.Building && part.size >= 8 && f.tags["hide_3d"] != true) {
                            val height = ((f.tags["render_height"] as? Number)?.toFloat() ?: 6f).coerceIn(3f, 60f)
                            blocks.add(Block(FloatArray(part.size) { part[it] * k }, height))
                        }
                    }
                }
            }
        }
    }
    spots.sortWith(compareBy({ it.kind.importance }, { it.rank }))
    return TileData(shapes, names, spots, blocks)
}

private fun paintOf(layer: String, f: MvtFeature): Paint? {
    val kind = f.tags["class"] as? String ?: ""
    val sub = f.tags["subclass"] as? String ?: ""
    return when (layer) {
        "park" -> Paint.Park
        "landcover" -> when (kind) {
            "wood", "forest" -> Paint.Wood
            "grass" -> Paint.Park
            "sand" -> Paint.Sand
            else -> null
        }
        "landuse" -> when (kind) {
            "residential", "suburb", "neighbourhood" -> Paint.Residential
            "commercial", "retail" -> Paint.Commercial
            "industrial", "railway", "quarry" -> Paint.Industrial
            "school", "university", "college", "kindergarten", "library" -> Paint.School
            "hospital" -> Paint.Hospital
            "cemetery", "pitch", "playground", "stadium" -> Paint.Park
            else -> null
        }
        "water" -> Paint.Water
        "waterway" -> Paint.River
        "building" -> Paint.Building
        "boundary" -> if ((f.tags["admin_level"] as? Long ?: 9) <= 4 && f.tags["maritime"] != 1L) Paint.Boundary else null
        "transportation" -> if (f.type == 3) {
            if (kind == "path" || kind == "pedestrian") Paint.Plaza else null
        } else when (kind) {
            "motorway" -> Paint.Motorway
            "trunk", "primary" -> Paint.Primary
            "secondary", "tertiary" -> Paint.Secondary
            "minor" -> Paint.Minor
            "service", "track" -> Paint.Service
            "path" -> if (sub == "cycleway") Paint.Cycleway else Paint.Path
            "rail" -> Paint.Rail
            "transit" -> Paint.Subway
            "ferry" -> Paint.Ferry
            else -> null
        }
        else -> null
    }
}

private fun label(f: MvtFeature): String? =
    (f.tags["name:latin"] as? String ?: f.tags["name"] as? String)?.takeIf { it.isNotBlank() }

/** The first point of a feature, when it is inside this tile: a point of the margin belongs to the next one. */
private fun point(f: MvtFeature, k: Float): Pair<Float, Float>? {
    val part = f.parts.firstOrNull()?.takeIf { it.size >= 2 } ?: return null
    val x = part[0] * k
    val y = part[1] * k
    return if (x < 0 || y < 0 || x >= EXTENT || y >= EXTENT) null else x to y
}

private fun spot(f: MvtFeature, k: Float): Spot? {
    val kind = PlaceKind.of(f.tags["class"] as? String, f.tags["subclass"] as? String) ?: return null
    val (x, y) = point(f, k) ?: return null
    // Car parks and toilets have rarely a name, and are still useful
    val name = label(f) ?: if (kind == PlaceKind.Parking || kind == PlaceKind.Toilets || kind == PlaceKind.Charging || kind == PlaceKind.Fuel) "" else return null
    return Spot(name, kind, x, y, (f.tags["rank"] as? Long ?: 30L).toInt())
}

/** The number of a main road, on its little plate. */
private fun shield(f: MvtFeature, k: Float): Name? {
    val ref = (f.tags["ref"] as? String)?.takeIf { it.length in 1..7 } ?: return null
    if (f.tags["class"] !in listOf("motorway", "trunk", "primary", "secondary")) return null
    val part = f.parts.firstOrNull()?.takeIf { it.size >= 4 } ?: return null
    val mid = part.size / 4 * 2
    val x = part[mid] * k
    val y = part[mid + 1] * k
    if (x < 0 || y < 0 || x >= EXTENT || y >= EXTENT) return null
    return Name(ref, x, y, NameKind.Shield, if (f.tags["class"] == "motorway") 0 else 1)
}

private fun name(layer: String, f: MvtFeature, k: Float): Name? {
    val text = label(f) ?: return null
    val kind = f.tags["class"] as? String ?: ""
    val part = f.parts.firstOrNull() ?: return null
    if (part.size < 2) return null
    if (layer == "place") {
        val rank = (f.tags["rank"] as? Long ?: 20L).toInt()
        val big = kind in setOf("city", "town", "country", "state")
        val (x, y) = point(f, k) ?: return null
        return Name(text, x, y, if (big) NameKind.Town else NameKind.Place, rank)
    }
    // A street name goes along the longest straight piece of its line
    var best = 0f
    var at = 0
    for (i in 0 until part.size - 2 step 2) {
        val dx = (part[i + 2] - part[i]).toFloat()
        val dy = (part[i + 3] - part[i + 1]).toFloat()
        val l = dx * dx + dy * dy
        if (l > best) {
            best = l
            at = i
        }
    }
    if (best == 0f) return null
    val x = (part[at] + part[at + 2]) / 2f * k
    val y = (part[at + 1] + part[at + 3]) / 2f * k
    if (x < 0 || y < 0 || x >= EXTENT || y >= EXTENT) return null
    var angle = (kotlin.math.atan2((part[at + 3] - part[at + 1]).toFloat(), (part[at + 2] - part[at]).toFloat()) * 180 / kotlin.math.PI).toFloat()
    if (angle > 90) angle -= 180
    if (angle < -90) angle += 180
    val rank = when (kind) {
        "motorway", "trunk", "primary" -> 1
        "secondary", "tertiary" -> 2
        else -> 3
    }
    return Name(text, x, y, NameKind.Street, rank, angle, kotlin.math.sqrt(best) * k, foot = kind == "path" || kind == "pedestrian")
}
