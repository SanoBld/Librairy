package com.sanobld.suite.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.core.systemDotFont
import com.sanobld.suite.data.NothingFontStore
import com.sanobld.suite.data.NothingSerifStore
import com.sanobld.suite.resources.Res
import com.sanobld.suite.resources.besley_400
import com.sanobld.suite.resources.besley_500
import com.sanobld.suite.resources.geist
import com.sanobld.suite.resources.geist_mono
import com.sanobld.suite.resources.librairy_dot
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.FontResource

/**
 * Everything that makes the Nothing design, in one file: colours, texts, shapes, motion.
 *
 * The values come from the design study of the project (docs/design-nothing.md). Only the black, the white
 * and the red are published ones: the other colours, the sizes and the durations are estimates, made to be
 * adjusted here.
 */
object NothingStyle {
    val Red = Color(0xFFD71921)

    /** Dark pages: black with cards in #1C1C1C, as measured on the screenshots of Nothing X and Nothing Gallery. */
    val Page = Color(0xFF000000)

    /** Pages: a fade and a 24 dp slide in 300 ms, on one sober curve. */
    val motion = StyleMotion(bouncy = false, plain = true, pageInMs = 300, pageOutMs = 180, pageShift = 24f, easing = M3Motion.Standard)

    val shapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(24.dp),
    )

    /** [accent] marks a state (running, now, main action), once per screen. In the scheme it is "tertiary". */
    fun colors(dark: Boolean, accent: Color = Red, onAccent: Color = Color.White): ColorScheme =
        if (dark) dark(accent, onAccent) else light(accent, onAccent)

    private fun dark(accent: Color, onAccent: Color) = darkColorScheme(
        primary = Color.White, onPrimary = Color.Black,
        primaryContainer = Color(0xFF303030), onPrimaryContainer = Color.White,
        inversePrimary = Color.Black,
        secondary = Color(0xFFC8C8C8), onSecondary = Color.Black,
        secondaryContainer = Color(0xFF2A2A2A), onSecondaryContainer = Color.White,
        tertiary = accent, onTertiary = onAccent,
        tertiaryContainer = Color(0xFF2A2A2A), onTertiaryContainer = Color.White,
        background = Page, onBackground = Color.White,
        surface = Page, onSurface = Color.White,
        surfaceVariant = Color(0xFF1C1C1C), onSurfaceVariant = Color(0xFF9E9E9E),
        surfaceTint = Color.Transparent,
        inverseSurface = Color.White, inverseOnSurface = Color.Black,
        // Small red texts need a lighter red on black (the brand red only has a contrast of 4)
        error = Color(0xFFFF5A60), onError = Color.Black,
        errorContainer = Red, onErrorContainer = Color.White,
        outline = Color(0xFF4A4A4A), outlineVariant = Color(0xFF333333),
        scrim = Color.Black,
        surfaceBright = Color(0xFF303030), surfaceDim = Page,
        surfaceContainerLowest = Color(0xFF0C0C0C), surfaceContainerLow = Color(0xFF121212),
        surfaceContainer = Color(0xFF1C1C1C), surfaceContainerHigh = Color(0xFF262626),
        surfaceContainerHighest = Color(0xFF303030),
    )

    private fun light(accent: Color, onAccent: Color) = lightColorScheme(
        primary = Color.Black, onPrimary = Color.White,
        primaryContainer = Color(0xFFE2E2E2), onPrimaryContainer = Color.Black,
        inversePrimary = Color.White,
        secondary = Color(0xFF3A3A3A), onSecondary = Color.White,
        secondaryContainer = Color(0xFFE2E2E2), onSecondaryContainer = Color.Black,
        tertiary = accent, onTertiary = onAccent,
        tertiaryContainer = Color(0xFFE2E2E2), onTertiaryContainer = Color.Black,
        background = Color(0xFFF2F2F2), onBackground = Color.Black,
        surface = Color(0xFFF2F2F2), onSurface = Color.Black,
        surfaceVariant = Color.White, onSurfaceVariant = Color(0xFF616161),
        surfaceTint = Color.Transparent,
        inverseSurface = Color.Black, inverseOnSurface = Color.White,
        error = Red, onError = Color.White,
        errorContainer = Red, onErrorContainer = Color.White,
        outline = Color(0xFFC8C8C8), outlineVariant = Color(0xFFE2E2E2),
        scrim = Color.Black,
        surfaceBright = Color.White, surfaceDim = Color(0xFFE2E2E2),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
        surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
        surfaceContainerHighest = Color(0xFFE8E8E8),
    )

    /**
     * Display styles: dots (or the serif), for one big number or a few words per screen (36 sp or more).
     * Headlines, titles and body: Geist, or the serif for headlines and large titles. Labels: Geist Mono, for
     * units and small captions.
     */
    fun typography(fonts: NothingFonts, figures: NothingFigures, serifTitles: Boolean): Typography {
        val d = Typography()
        val big = when (figures) {
            NothingFigures.Dots -> fonts.dots
            NothingFigures.Serif -> fonts.serif
            NothingFigures.Plain -> fonts.text
        }
        val title = if (serifTitles) fonts.serif else fonts.text
        fun TextStyle.of(family: FontFamily, size: Float, line: Float, weight: Int = 400, spacing: Float = 0f) =
            copy(fontFamily = family, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp, fontSynthesis = FontSynthesis.None)
        return d.copy(
            displayLarge = d.displayLarge.of(big, 72f, 72f),
            displayMedium = d.displayMedium.of(big, 48f, 50f),
            displaySmall = d.displaySmall.of(big, 40f, 44f),
            headlineLarge = d.headlineLarge.of(title, 30f, 34f, spacing = -0.6f),
            headlineMedium = d.headlineMedium.of(title, 26f, 31f, spacing = -0.5f),
            headlineSmall = d.headlineSmall.of(title, 24f, 29f, spacing = -0.4f),
            titleLarge = d.titleLarge.of(title, 20f, 26f, 500),
            titleMedium = d.titleMedium.of(fonts.text, 17f, 22f, 500),
            titleSmall = d.titleSmall.of(fonts.text, 14f, 19f, 500),
            bodyLarge = d.bodyLarge.of(fonts.text, 16f, 22f),
            bodyMedium = d.bodyMedium.of(fonts.text, 14f, 19f),
            bodySmall = d.bodySmall.of(fonts.text, 13f, 18f),
            labelLarge = d.labelLarge.of(fonts.text, 14f, 19f, 500),
            labelMedium = d.labelMedium.of(fonts.mono, 12f, 16f, 500, 0.8f),
            labelSmall = d.labelSmall.of(fonts.mono, 11f, 15f, 500, 0.8f),
        )
    }

    /** What follows a finger is a firm spring; the rest is short, on one curve, without overshoot. */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val motionScheme: MotionScheme = object : MotionScheme {
        override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.9f, stiffness = 500f)
        override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = tween(180, easing = M3Motion.Standard)
        override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = tween(300, easing = M3Motion.Standard)
        override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = tween(180, easing = M3Motion.Standard)
        override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = tween(90, easing = M3Motion.Standard)
        override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = tween(300, easing = M3Motion.Standard)
    }
}

/** How big numbers are written. */
enum class NothingFigures(val key: String) {
    Dots("dots"), Serif("serif"), Plain("plain");

    companion object {
        /** [saved] is the chosen key; before there was one, the setting was only "dots, on or off". */
        fun of(saved: String, dotsBefore: Boolean): NothingFigures = entries.firstOrNull { it.key == saved } ?: if (dotsBefore) Dots else Plain
    }
}

/**
 * Fonts of the Nothing design: [dots] or [serif] for big numbers and titles, [text] to read, [mono] for units,
 * values and sums.
 */
class NothingFonts(val dots: FontFamily, val text: FontFamily, val mono: FontFamily, val serif: FontFamily)

private val weights = listOf(400, 500, 600, 700, 800, 900)

/** One file declared at every weight. With FontSynthesis.None in the styles, a bold request never draws a fake bold on top. */
@Composable
private fun variableFamily(font: FontResource, axes: (Int) -> FontVariation.Settings): FontFamily {
    val fonts = weights.map { w -> Font(font, FontWeight(w), variationSettings = axes(w)) }
    return remember(fonts) { FontFamily(fonts) }
}

/**
 * Geist and Geist Mono (SIL Open Font License), and the dot font of the suite (tools/dotfont.py). Nothing's own dot
 * font may not be shared, so it is never in the app: the dots come from the file the person imported, else from the
 * system of a Nothing phone, else from ours. This is the only place that picks them.
 */
@Composable
fun rememberNothingFonts(): NothingFonts {
    val imported by NothingFontStore.family.collectAsState()
    val system = remember { systemDotFont() }
    val own = Font(Res.font.librairy_dot)
    val dots = imported ?: system ?: remember(own) { FontFamily(own) }
    // The design only has two weights: regular, and medium for anything heavier
    val text = variableFamily(Res.font.geist) { FontVariation.Settings(FontVariation.weight(if (it > 400) 500 else 400)) }
    val mono = variableFamily(Res.font.geist_mono) { FontVariation.Settings(FontVariation.weight(if (it > 400) 500 else 400)) }
    // Besley, a free serif close to the one of Nothing (NType 82, which may not be shared)
    val regular = Font(Res.font.besley_400, FontWeight.Normal)
    val medium = Font(Res.font.besley_500, FontWeight.Medium)
    val importedSerif by NothingSerifStore.family.collectAsState()
    val serif = importedSerif ?: remember(regular, medium) { FontFamily(regular, medium) }
    return remember(dots, text, mono, serif) { NothingFonts(dots, text, mono, serif) }
}
