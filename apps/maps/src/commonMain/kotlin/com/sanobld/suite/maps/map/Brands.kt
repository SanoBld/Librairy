package com.sanobld.suite.maps.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import com.sanobld.suite.maps.data.words

/**
 * The shop front behind a name, or null: then the usual sign of its kind is shown. Only the first words are
 * read, and some names only count for some kinds ("Jet" is a petrol station, not a bar called so).
 */
internal fun brandOf(name: String, kind: String): Brand? {
    val w = words(name)
    for (n in minOf(3, w.size) downTo 1) {
        val start = w.take(n).joinToString("")
        Brands.firstOrNull { start in it.names && (it.kinds.isEmpty() || kind in it.kinds) }?.let { return it }
    }
    return null
}

private val paths = HashMap<Brand, Path>()

/** The logo in a square of 24. */
internal fun Brand.shape(): Path = paths.getOrPut(this) { PathParser().parsePathString(path).toPath() }

/** Its colour on white; a pale one is darkened to stay readable. */
internal val Brand.ink: Color get() = Color(color).let { if (it.luminance() > 0.6f) androidx.compose.ui.graphics.lerp(it, Color.Black, 0.45f) else it }
