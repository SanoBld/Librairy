package com.sanobld.suite.maps.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** How long a mark takes to come or to go. */
internal const val FADE_MS = 260

/**
 * Marks of the map that come and go softly: given what should be seen at each frame, it answers what to draw
 * and how strongly, keeping for a moment what has just left.
 */
internal class Fader<T>(private val key: (T) -> Any) {
    private val born = HashMap<Any, TimeMark>()
    private val shown = LinkedHashMap<Any, T>()
    private val gone = LinkedHashMap<Any, Pair<T, TimeMark>>()

    /** Something is still coming or going: draw again. */
    var fading = false
        private set

    fun frame(items: List<T>): List<Pair<T, Float>> {
        val now = TimeSource.Monotonic.markNow()
        val present = items.associateBy(key)
        for ((k, item) in shown) if (k !in present) gone[k] = item to now
        shown.clear()
        shown.putAll(present)
        born.keys.retainAll(present.keys)
        fading = false
        val out = ArrayList<Pair<T, Float>>(present.size + gone.size)
        val leaving = gone.entries.iterator()
        while (leaving.hasNext()) {
            val (k, value) = leaving.next()
            val age = value.second.elapsedNow().inWholeMilliseconds
            if (k in present || age >= FADE_MS) leaving.remove() else {
                out += value.first to 1f - age / FADE_MS.toFloat()
                fading = true
            }
        }
        for ((k, item) in present) {
            val age = born.getOrPut(k) { now }.elapsedNow().inWholeMilliseconds
            if (age < FADE_MS) fading = true
            out += item to (age / FADE_MS.toFloat()).coerceIn(0.05f, 1f)
        }
        return out
    }
}

/** Draws [block], about [at], with the whole of it let through by [alpha]. */
internal fun DrawScope.faded(alpha: Float, at: Offset, reach: Float, block: DrawScope.() -> Unit) {
    if (alpha >= 1f) block() else {
        drawIntoCanvas { it.saveLayer(Rect(at.x - reach, at.y - reach, at.x + reach, at.y + reach), Paint().apply { this.alpha = alpha }) }
        block()
        drawIntoCanvas { it.restore() }
    }
}
