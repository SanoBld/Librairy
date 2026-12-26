package com.sanobld.suite.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.ui.theme.M3Transitions
import com.sanobld.suite.ui.theme.M3Origin
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.blockPointerInput
import com.sanobld.suite.ui.theme.LocalPageActive
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.sanobld.suite.ui.theme.softBlur
import com.sanobld.suite.ui.theme.LocalStyleMotion
import com.sanobld.suite.ui.theme.StyleMotion
import com.sanobld.suite.update.shownTabs

/** Tabs of the app with a stack of pages above them. */
@Composable
fun SuiteNavigation(nav: NavController) {
    val tabs = SuiteContainer.instance.app.shownTabs
    val still = LocalReducedMotion.current || LocalStyleMotion.current.plain
    CompositionLocalProvider(LocalNavController provides nav) {
        Box(Modifier.fillMaxSize()) {
            // Under an opaque page the tabs are neither drawn nor animated (saves GPU and battery).
            val covered = nav.coverIndex >= 0
            val under = nav.canPop
            Box(Modifier.fillMaxSize().hiddenFromReaders(under).tabsMotion(nav, still).drawWithContent { if (!covered) drawContent() }) {
                CompositionLocalProvider(LocalPageActive provides (!covered && LocalPageActive.current)) {
                    AdaptiveScaffold(
                        tabs = tabs,
                        selectedIndex = nav.selectedTab.coerceIn(0, tabs.size - 1),
                        onSelect = { nav.selectTab(it) },
                        onEscape = { nav.pop() },
                        onWideChange = { nav.wideLayout = it },
                        onSettings = { nav.openSettings() },
                    ) { index -> tabs[index].content() }
                }
            }
            PageStack(nav)
        }
    }
    PlatformPredictiveBackHandler(
        enabled = nav.canPop,
        onProgress = { p, left -> nav.backProgress(p, left) },
        onCancel = { nav.backCancelled() },
        onBack = { nav.pop() },
    )
}

/** Opens the settings above the tabs. */
fun NavController.openSettings() {
    push("settings") { n -> com.sanobld.suite.ui.settings.SettingsPage(n) }
}

/**
 * Pages pushed above the tabs, with the motion of the original app:
 *  - rise (detail pages): grows from the tapped item, corners flatten, sharpens from a blur;
 *  - other pages: grow from where they were opened with a springy overshoot (Metrolist).
 * The page below drifts (slide) or shrinks a little (rise) and dims. A popped page plays its
 * exit and only then leaves the stack. Reduced motion: a plain fade.
 */
@Composable
private fun PageStack(nav: NavController) {
    val reduced = LocalReducedMotion.current
    val none = com.sanobld.suite.ui.theme.LocalNoAnimations.current
    val blurOn = com.sanobld.suite.ui.theme.LocalBlurEnabled.current && !reduced
    val density = androidx.compose.ui.platform.LocalDensity.current
    val motion = LocalStyleMotion.current
    val cover = nav.coverIndex
    val stack = nav.stack
    for ((index, entry) in stack.withIndex()) {
        key(entry.id) {
            val hidden = index < cover
            // Where a rise grows from: the tap that opened it, fixed for the life of the page.
            val fromItem = remember { M3Origin.fresh() }
            val origin = remember { if (fromItem) M3Origin.transformOrigin() else TransformOrigin.Center }
            val startScale = if (fromItem) 0.84f else 0.93f
            val above = stack.getOrNull(index + 1)
            LaunchedEffect(entry.closing) {
                val linear = androidx.compose.animation.core.LinearEasing
                if (!entry.closing) {
                    val ms = if (none) 1 else if (reduced) 200 else if (motion.plain) motion.pageInMs else if (entry.rise) 480 else 450
                    entry.raw.animateTo(1f, androidx.compose.animation.core.tween((ms * (1f - entry.raw.value)).toInt().coerceAtLeast(1), easing = linear))
                    entry.settled = true
                } else {
                    entry.settled = false
                    val ms = if (none) 1 else if (reduced) 150 else if (motion.plain) motion.pageOutMs else if (entry.rise) 380 else 350
                    entry.raw.animateTo(0f, androidx.compose.animation.core.tween((ms * entry.raw.value).toInt().coerceAtLeast(1), easing = linear))
                    nav.remove(entry.id)
                }
            }
            // An abandoned back gesture: the page springs back into place
            LaunchedEffect(entry.backDragging) {
                if (entry.backDragging || entry.closing || entry.back <= 0f) return@LaunchedEffect
                androidx.compose.animation.core.animate(entry.back, 0f, animationSpec = androidx.compose.animation.core.spring(stiffness = 600f)) { v, _ ->
                    if (!entry.closing) entry.back = v
                }
            }
            Box(
                Modifier.fillMaxSize()
                    .hiddenFromReaders(entry.closing || stack.any { !it.closing && it.id > entry.id })
                    .backPeek(entry, density.density)
                    .pageMotion(entry, above, reduced, blurOn, origin, startScale, density.density, motion)
                    .drawWithContent { if (!hidden) drawContent() },
            ) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    CompositionLocalProvider(LocalPageActive provides (!hidden && !entry.closing && LocalPageActive.current)) {
                        entry.route.content(nav)
                    }
                }
                // A closing page no longer takes taps (no double action while it leaves).
                if (entry.closing) Box(Modifier.fillMaxSize().blockPointerInput())
            }
        }
    }
}

/**
 * Transform of one page: [entry] coming in or going out, pushed back by [above] while that one
 * covers it. All values are read in the draw phase, so animating never recomposes the page.
 */
private fun Modifier.pageMotion(
    entry: NavController.Entry,
    above: NavController.Entry?,
    reduced: Boolean,
    blurOn: Boolean,
    origin: TransformOrigin,
    startScale: Float,
    density: Float,
    motion: StyleMotion,
): Modifier = this
    .graphicsLayer {
        val raw = entry.raw.value.coerceIn(0f, 1f)
        if (reduced) {
            alpha = raw
            return@graphicsLayer
        }
        if (motion.plain) {
            // Nothing: the page fades in, sliding up a little. No zoom, no rounding, no blur.
            val s = motion.curve(raw)
            alpha = s
            translationY = motion.pageShift * density * (1f - s)
            return@graphicsLayer
        }
        val t = entry.eased()
        val u = above?.coverOf() ?: 0f
        // Material shared axis: the page that leaves fades out first, the new one fades in after,
        // so the two pages never show on top of each other (the rise keeps its container transform).
        alpha = if (entry.rise) {
            com.sanobld.suite.ui.theme.interval(raw, 0f, 0.4f)
        } else {
            com.sanobld.suite.ui.theme.interval(raw, 0.12f, 0.55f)
        }
        if (above != null && !above.rise && !above.peeking) {
            alpha *= 1f - com.sanobld.suite.ui.theme.interval(above.raw.value.coerceIn(0f, 1f), 0f, 0.35f)
        }
        if (entry.rise) {
            val sc = (startScale + (1f - startScale) * t) * (1f - 0.06f * u)
            scaleX = sc
            scaleY = sc
            transformOrigin = origin
            translationY = 0.08f * size.height * (1f - t)
            val r = maxOf(40f * (1f - t), 28f * u) * density
            if (r > 0.5f) {
                shape = androidx.compose.foundation.shape.RoundedCornerShape(r)
                clip = true
            }
        } else {
            // Metrolist's expressive navigation: the page grows from where it was opened (or the
            // centre) with a light springy overshoot, and shrinks back there when it closes.
            val k = if (entry.closing) t else ExpressiveOvershoot.transform(raw)
            val from = if (startScale < 0.9f) 0.8f else 0.9f
            val sc = (from + (1f - from) * k) * (1f - 0.04f * u)
            scaleX = sc
            scaleY = sc
            transformOrigin = origin
            val r = 28f * (1f - t).coerceIn(0f, 1f) * density
            if (r > 0.5f) {
                shape = androidx.compose.foundation.shape.RoundedCornerShape(r)
                clip = true
            }
        }
        if (blurOn) softBlur((if (entry.rise) 8f else 6f) * density * (1f - t))
    }
    .drawWithContent {
        drawContent()
        val u = above?.coverOf() ?: 0f
        if (!reduced && !motion.plain && u > 0.001f) {
            drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = (if (entry.rise) 0.26f else 0.16f) * u))
        }
    }

/** What is under a page stays alive, but screen readers and the Tab key must not find it. */
internal fun Modifier.hiddenFromReaders(hidden: Boolean): Modifier =
    if (hidden) this.clearAndSetSemantics {}.focusProperties { canFocus = false } else this

/** How much [this] page pushes back and dims the one below: less and less as a back gesture pulls it. */
private fun NavController.Entry.coverOf(): Float = eased() * (1f - back.coerceIn(0f, 1f))

/**
 * Android's predictive back, as Material 3 draws it: the page pulled by the gesture shrinks to 90 %, drifts
 * toward the edge the swipe started from and rounds its corners, showing the page below. Read in the draw
 * phase only, so following the finger never recomposes the page.
 */
private fun Modifier.backPeek(entry: NavController.Entry, density: Float): Modifier = this.graphicsLayer {
    val b = entry.back.coerceIn(0f, 1f)
    if (b <= 0f) return@graphicsLayer
    val sc = 1f - 0.1f * b
    scaleX = sc
    scaleY = sc
    translationX = (if (entry.backFromLeft) 1f else -1f) * b * (size.width / 20f - 8f * density).coerceAtLeast(0f)
    shape = androidx.compose.foundation.shape.RoundedCornerShape(28f * density * (b * 4f).coerceAtMost(1f))
    clip = true
}

/** Springy curve of Material 3 Expressive (a small overshoot, then it settles). */
private val ExpressiveOvershoot = androidx.compose.animation.core.CubicBezierEasing(0.3f, 1.3f, 0.5f, 1f)

/** The tabs under the first page: they drift to the left and dim while it opens (slide style). */
private fun Modifier.tabsMotion(nav: NavController, still: Boolean): Modifier = this
    .graphicsLayer {
        if (still) return@graphicsLayer
        val first = nav.stack.firstOrNull() ?: return@graphicsLayer
        // Metrolist style: the tabs shrink back a little instead of sliding away
        val sc = 1f - 0.04f * first.coverOf()
        scaleX = sc
        scaleY = sc
        // Shared axis: the tabs fade out while a sliding page comes in (no overlap).
        if (!first.rise && !first.peeking) alpha = 1f - com.sanobld.suite.ui.theme.interval(first.raw.value.coerceIn(0f, 1f), 0f, 0.35f)
    }
    .drawWithContent {
        drawContent()
        val first = nav.stack.firstOrNull()
        if (!still && first != null) {
            val u = first.coverOf()
            if (u > 0.001f) drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.16f * u))
        }
    }


/** Opens the settings. Every tab puts it in its header; on wide screens the rail already has one, so it hides. */
@Composable
fun SettingsButton(modifier: Modifier = Modifier) {
    val nav = currentNav()
    if (nav.wideLayout) return
    com.sanobld.suite.ui.theme.AppTooltip(com.sanobld.suite.core.L.settingsTitle, modifier) {
        androidx.compose.material3.IconButton(onClick = { nav.openSettings() }) {
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Rounded.Settings,
                contentDescription = com.sanobld.suite.core.L.settingsTitle,
            )
        }
    }
}
