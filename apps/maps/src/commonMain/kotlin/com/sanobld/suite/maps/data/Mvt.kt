package com.sanobld.suite.maps.data

/**
 * Reader of Mapbox Vector Tiles (the protobuf format of OpenMapTiles), for the few layers the map draws.
 * https://github.com/mapbox/vector-tile-spec
 */
class MvtLayer(val name: String, val extent: Int, val features: List<MvtFeature>)

/** [type]: 1 points, 2 lines, 3 polygons. Each part is x, y, x, y... in tile units. */
class MvtFeature(val type: Int, val tags: Map<String, Any>, val parts: List<IntArray>)

private class Proto(val data: ByteArray, var pos: Int, val end: Int) {
    val more get() = pos < end

    fun varint(): Long {
        var shift = 0
        var out = 0L
        while (pos < end) {
            val b = data[pos++].toInt()
            out = out or ((b and 0x7f).toLong() shl shift)
            if (b >= 0) break
            shift += 7
        }
        return out
    }

    fun sub(): Proto {
        val n = varint().toInt()
        require(n >= 0 && n <= end - pos) { "cut tile" }
        return Proto(data, pos, pos + n).also { pos += n }
    }

    fun string() = sub().let { data.decodeToString(it.pos, it.end) }

    fun fixed(bytes: Int): Long {
        var out = 0L
        for (i in 0 until bytes) out = out or ((data[pos + i].toLong() and 0xff) shl (8 * i))
        pos += bytes
        return out
    }

    fun skip(wire: Int) {
        when (wire) {
            0 -> varint()
            1 -> pos += 8
            2 -> sub()
            5 -> pos += 4
            else -> throw IllegalArgumentException("wire $wire")
        }
    }
}

fun decodeTile(data: ByteArray, wanted: Set<String>): List<MvtLayer> {
    val tile = Proto(data, 0, data.size)
    val out = mutableListOf<MvtLayer>()
    while (tile.more) {
        val key = tile.varint().toInt()
        if (key ushr 3 == 3 && key and 7 == 2) layer(tile.sub(), wanted)?.let(out::add) else tile.skip(key and 7)
    }
    return out
}

private fun layer(p: Proto, wanted: Set<String>): MvtLayer? {
    var name = ""
    var extent = 4096
    val raw = mutableListOf<Proto>()
    val keys = mutableListOf<String>()
    val values = mutableListOf<Any>()
    while (p.more) {
        val key = p.varint().toInt()
        when (key ushr 3) {
            1 -> name = p.string()
            2 -> raw.add(p.sub())
            3 -> keys.add(p.string())
            4 -> values.add(value(p.sub()))
            5 -> extent = p.varint().toInt()
            else -> p.skip(key and 7)
        }
    }
    if (name !in wanted) return null
    return MvtLayer(name, extent, raw.map { feature(it, keys, values) })
}

private fun value(p: Proto): Any {
    var out: Any = ""
    while (p.more) {
        val key = p.varint().toInt()
        out = when (key ushr 3) {
            1 -> p.string()
            2 -> Float.fromBits(p.fixed(4).toInt()).toDouble()
            3 -> Double.fromBits(p.fixed(8))
            4, 5 -> p.varint()
            6 -> p.varint().let { (it ushr 1) xor -(it and 1) }
            7 -> p.varint() != 0L
            else -> out.also { p.skip(key and 7) }
        }
    }
    return out
}

private fun feature(p: Proto, keys: List<String>, values: List<Any>): MvtFeature {
    var type = 0
    val tags = HashMap<String, Any>()
    var geometry: Proto? = null
    while (p.more) {
        val key = p.varint().toInt()
        when (key ushr 3) {
            2 -> p.sub().let { t ->
                while (t.more) {
                    val k = t.varint().toInt()
                    val v = t.varint().toInt()
                    if (k in keys.indices && v in values.indices) tags[keys[k]] = values[v]
                }
            }
            3 -> type = p.varint().toInt()
            4 -> geometry = p.sub()
            else -> p.skip(key and 7)
        }
    }
    return MvtFeature(type, tags, geometry?.let(::parts).orEmpty())
}

private fun parts(g: Proto): List<IntArray> {
    val out = mutableListOf<IntArray>()
    var current = ArrayList<Int>()
    var x = 0
    var y = 0
    fun zig() = g.varint().toInt().let { (it ushr 1) xor -(it and 1) }
    fun flush() {
        if (current.isNotEmpty()) out.add(current.toIntArray())
        current = ArrayList()
    }
    while (g.more) {
        val command = g.varint().toInt()
        val id = command and 7
        val count = command ushr 3
        if (id == 7) {
            // Close the ring: back to its first point
            if (current.size >= 2) {
                current.add(current[0])
                current.add(current[1])
            }
            continue
        }
        repeat(count) {
            if (!g.more) return@repeat
            x += zig()
            y += zig()
            if (id == 1) flush()
            current.add(x)
            current.add(y)
        }
    }
    flush()
    return out
}
