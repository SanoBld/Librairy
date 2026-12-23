package com.sanobld.suite.ui.components

import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.CarouselItemDrawInfo
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor

/** Corners of the pictures in a carousel: one clean rounded mask (Material 3 carousel), never a second shape on top. */
val CarouselCorner = 20.dp

/** Rounded ends of the carousel's window (Metrolist CarouselItemCornerRadius). */
private val CarouselEdgeCorner = 12.dp

/**
 * Material 3 "multi-browse" carousel (as in Metrolist): one large item, then smaller ones, the last one peeking.
 * Items grow and shrink as they slide. A hard swipe moves a few items, then snaps.
 *
 * [itemWidth] is the size of the large item. With [infinite], the list starts again after its last item.
 * In [content], clip the picture with `Modifier.maskClip(...)` (or use [CarouselCover]) and put texts in [CarouselCaption].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> M3BrowseCarousel(
    items: List<T>,
    itemWidth: Dp,
    modifier: Modifier = Modifier,
    infinite: Boolean = false,
    itemSpacing: Dp = 6.dp,
    /** Gap between the screen edges and the carousel: the items slide inside it, never to the glass (as in Metrolist). */
    sideMargin: Dp = 16.dp,
    content: @Composable CarouselItemScope.(item: T, index: Int) -> Unit,
) {
    if (items.isEmpty()) return
    val n = items.size
    // "Infinite": many rounds of the list, starting in the middle so it scrolls both ways
    val rounds = if (infinite && n > 1) INFINITE_ROUNDS else 1
    val start = if (rounds > 1) (rounds / 2) * n else 0
    val state = rememberCarouselState(initialItem = start) { n * rounds }
    val fling = rememberCappedFling(CarouselDefaults.multiBrowseFlingBehavior(state))
    // Metrolist (HomeContent / StatisticsScreen): no content padding, the carousel itself is inset and its
    // ends are rounded, so the first and last items stop at a margin like on a web page instead of touching the edge.
    HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = itemWidth,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = sideMargin)
            .clip(RoundedCornerShape(CarouselEdgeCorner)),
        itemSpacing = itemSpacing,
        flingBehavior = fling,
        contentPadding = PaddingValues(0.dp),
    ) { i ->
        val k = i % n
        content(items[k], k)
    }
}

/**
 * Texts under a carousel picture. They stay under the visible part of the picture and fade out
 * when the item gets small, so a peeking item shows no cut words.
 */
@Composable
fun CarouselItemScope.CarouselCaption(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Side and bottom margins: the item's rounded corners no longer cut the first letters of the last line
    Box(modifier.padding(top = 8.dp).followMask(carouselItemDrawInfo).padding(start = 6.dp, end = 6.dp, bottom = 8.dp)) { content() }
}

/** Places the content under the item's visible part (its mask), at least half the item wide, fading when narrow. */
private fun Modifier.followMask(info: CarouselItemDrawInfo): Modifier = layout { measurable, constraints ->
    val full = constraints.maxWidth
    val mask = info.maskRect
    val left = ceil(mask.left).toInt().coerceIn(0, full)
    val right = floor(mask.right).toInt().coerceIn(left, full)
    val visible = right - left
    val width = maxOf(visible, full / 2).coerceAtMost(full)
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    // Fully shown from 100 % down to 50 % of the item, gone below
    val alpha = if (full > 0) ((visible.toFloat() / full - 0.5f) * 2f).coerceIn(0f, 1f) else 0f
    layout(full, placeable.height) {
        // The mask is in physical coordinates, in right-to-left layouts too
        placeable.placeWithLayer(left.coerceAtMost(full - width), 0) { this.alpha = alpha }
    }
}

/** Caps the speed of a fling: a hard swipe goes a few items further instead of to the end of the list. */
@Composable
private fun rememberCappedFling(base: TargetedFlingBehavior): TargetedFlingBehavior {
    val max = with(LocalDensity.current) { MAX_FLING.toPx() }
    return remember(base, max) {
        object : TargetedFlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float, onRemainingDistanceUpdated: (Float) -> Unit): Float =
                with(base) { performFling(initialVelocity.coerceIn(-max, max), onRemainingDistanceUpdated) }
        }
    }
}

/** Fling speed limit, per second: about three or four items. */
private val MAX_FLING = 1500.dp

private const val INFINITE_ROUNDS = 400
