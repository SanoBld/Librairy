package com.sanobld.suite.maps.data

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh

/** The places of the map itself: found in the tiles, anywhere in the world, without asking a search service. */
fun placesIn(bytes: ByteArray, id: TileId): List<Poi> {
    if (bytes.isEmpty()) return emptyList()
    val out = mutableListOf<Poi>()
    val n = (1 shl id.z).toDouble()
    for (layer in decodeTile(bytes, setOf("poi"))) {
        for (f in layer.features) {
            val kind = PlaceKind.of(f.tags["class"] as? String, f.tags["subclass"] as? String) ?: continue
            val part = f.parts.firstOrNull()?.takeIf { it.size >= 2 } ?: continue
            val x = part[0].toDouble() / layer.extent
            val y = part[1].toDouble() / layer.extent
            if (x < 0 || y < 0 || x >= 1 || y >= 1) continue
            val name = (f.tags["name:latin"] as? String ?: f.tags["name"] as? String).orEmpty()
            val lat = atan(sinh(PI * (1 - 2 * (id.y + y) / n))) * 180 / PI
            val lon = (id.x + x) / n * 360 - 180
            out += Poi(name, "", LatLon(lat, lon), kind.key)
        }
    }
    return out
}

/** The squares of zoom 14 (about 1.5 km each) at [ring] squares around [point], nearest first. */
fun squaresAround(point: LatLon, ring: Int): List<TileId> {
    val cx = (worldX(point.lon) * (1 shl 14)).toInt()
    val cy = (worldY(point.lat) * (1 shl 14)).toInt()
    val out = mutableListOf<TileId>()
    for (dx in -ring..ring) for (dy in -ring..ring) {
        if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) == ring || ring == 0) out += TileId(14, cx + dx, cy + dy)
    }
    return out
}
