package com.sanobld.suite.ui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/** The two designs of the suite. An app can leave out Nothing (SuiteApp.styles). */
enum class DesignStyle(val key: String) {
    Material("material"),
    Nothing("nothing");

    companion object {
        fun of(key: String): DesignStyle = entries.firstOrNull { it.key == key } ?: Material
    }
}

/** Design in use. A screen reads it to draw a part of its own differently (a dial, a big number). */
val LocalDesignStyle = staticCompositionLocalOf { DesignStyle.Material }

/** How a design moves. Colours, texts and shapes come from MaterialTheme, as usual. */
@Immutable
data class StyleMotion(
    /** Springs overshoot a little. */
    val bouncy: Boolean = true,
    /** Plain motion: a fade and a short slide, no zoom, no rounding of the page, no blur. */
    val plain: Boolean = false,
    val pageInMs: Int = 450,
    val pageOutMs: Int = 350,
    /** How far below a page starts, in dp. Only for plain motion. */
    val pageShift: Float = 0f,
    /** Curve of plain motion. */
    val easing: Easing = LinearEasing,
) {
    /** [t] from 0 to 1, on the curve of plain motion. */
    fun curve(t: Float): Float = easing.transform(t.coerceIn(0f, 1f))
}

val MaterialStyleMotion = StyleMotion()

val LocalStyleMotion = staticCompositionLocalOf { MaterialStyleMotion }

/** Fonts of the Nothing design, for a screen that needs the dots or the fixed width one by name. */
val LocalNothingFonts = staticCompositionLocalOf<NothingFonts> { error("SuiteTheme is missing") }
