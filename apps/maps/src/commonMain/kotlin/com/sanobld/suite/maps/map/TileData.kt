package com.sanobld.suite.maps.map

import androidx.compose.ui.graphics.Path
import com.sanobld.suite.maps.data.MvtFeature
import com.sanobld.suite.maps.data.MvtLayer
import com.sanobld.suite.maps.data.decodeTile

/** What a tile draws, from the bottom up. */
internal enum class Paint {
    Park, Wood, Residential, Water, River, Building,
    Path, Service, Minor, Secondary, Primary, Motorway, Rail, Boundary,
}

internal enum class NameKind { Place, Town, Street }

/** A name to write: [x], [y] in tile units, [angle] in degrees for a street. */
internal class Name(val text: String, val x: Float, val y: Float, val kind: NameKind, val rank: Int, val angle: Float = 0f, val length: Float = 0f)

/** A tile ready to draw: one path for each kind of drawing, in units of 0..4096. */
class TileData internal constructor(internal val shapes: Map<Paint, Path>, internal val names: List<Name>)

internal const val EXTENT = 4096f

private val layers = setOf("park", "landcover", "landuse", "water", "waterway", "building", "transportation", "boundary", "place", "transportation_name")

fun readTile(bytes: ByteArray): TileData = prepare(decodeTile(bytes, layers))

internal fun prepare(found: List<MvtLayer>): TileData {
    val shapes = HashMap<Paint, Path>()
    val names = mutableListOf<Name>()
    for (layer in found) {
        val k = EXTENT / layer.extent
        for (f in layer.features) {
            if (layer.name == "place" || layer.name == "transportation_name") {
                name(layer.name, f, k)?.let(names::add)
                continue
            }
            val paint = paintOf(layer.name, f) ?: continue
            val path = shapes.getOrPut(paint) { Path() }
            val closed = f.type == 3
            // A line layer also holds areas (places), which would be drawn as odd loops
            val wantsArea = paint <= Paint.Building && paint != Paint.River
            if (closed != wantsArea) continue
            for (part in f.parts) {
                if (part.size < 4) continue
                path.moveTo(part[0] * k, part[1] * k)
                for (i in 2 until part.size step 2) path.lineTo(part[i] * k, part[i + 1] * k)
                if (closed) path.close()
            }
        }
    }
    return TileData(shapes, names)
}

private fun paintOf(layer: String, f: MvtFeature): Paint? {
    val kind = f.tags["class"] as? String ?: ""
    return when (layer) {
        "park" -> Paint.Park
        "landcover" -> when (kind) {
            "wood", "forest" -> Paint.Wood
            "grass" -> Paint.Park
            else -> null
        }
        "landuse" -> when (kind) {
            "residential", "suburb", "neighbourhood" -> Paint.Residential
            "cemetery", "pitch", "playground" -> Paint.Park
            else -> null
        }
        "water" -> Paint.Water
        "waterway" -> Paint.River
        "building" -> Paint.Building
        "boundary" -> if ((f.tags["admin_level"] as? Long ?: 9) <= 4 && f.tags["maritime"] != 1L) Paint.Boundary else null
        "transportation" -> when (kind) {
            "motorway" -> Paint.Motorway
            "trunk", "primary" -> Paint.Primary
            "secondary", "tertiary" -> Paint.Secondary
            "minor" -> Paint.Minor
            "service", "track" -> Paint.Service
            "path" -> Paint.Path
            "rail", "transit" -> Paint.Rail
            else -> null
        }
        else -> null
    }
}

private fun name(layer: String, f: MvtFeature, k: Float): Name? {
    val text = (f.tags["name:latin"] as? String ?: f.tags["name"] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val kind = f.tags["class"] as? String ?: ""
    val part = f.parts.firstOrNull() ?: return null
    if (part.size < 2) return null
    if (layer == "place") {
        val rank = (f.tags["rank"] as? Long ?: 20L).toInt()
        val big = kind in setOf("city", "town", "country", "state")
        val x = part[0] * k
        val y = part[1] * k
        // A point of the margin belongs to the tile next to this one
        if (x < 0 || y < 0 || x >= EXTENT || y >= EXTENT) return null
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
    return Name(text, x, y, NameKind.Street, rank, angle, kotlin.math.sqrt(best) * k)
}
