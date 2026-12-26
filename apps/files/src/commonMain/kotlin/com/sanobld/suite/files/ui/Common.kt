package com.sanobld.suite.files.ui

import kotlinx.coroutines.Job
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.AnimationSpec
import com.sanobld.suite.ui.settings.is24Hours
import com.sanobld.suite.ui.components.M3BubbleMenu
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.loadPicture
import com.sanobld.suite.ui.components.M3CookieBadge
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalNoAnimations
import com.sanobld.suite.ui.theme.LocalReducedMotion
import com.sanobld.suite.ui.theme.LocalStyleMotion
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Instant

val nothing: Boolean
    @Composable get() = LocalDesignStyle.current == DesignStyle.Nothing

fun iconOf(kind: Kind, filled: Boolean): ImageVector = when (kind) {
    Kind.Folder -> if (filled) Icons.Rounded.Folder else Icons.Outlined.Folder
    Kind.Image -> if (filled) Icons.Rounded.Image else Icons.Outlined.Image
    Kind.Video -> if (filled) Icons.Rounded.Movie else Icons.Outlined.Movie
    Kind.Audio -> if (filled) Icons.Rounded.MusicNote else Icons.Outlined.MusicNote
    Kind.Document -> if (filled) Icons.Rounded.Description else Icons.Outlined.Description
    Kind.Text -> if (filled) Icons.Rounded.Notes else Icons.Outlined.Notes
    Kind.Archive -> if (filled) Icons.Rounded.FolderZip else Icons.Outlined.FolderZip
    Kind.Apk -> if (filled) Icons.Rounded.Android else Icons.Outlined.Android
    Kind.Other -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

/** Short date: day.month.year, with the time for today's files. */
fun dateText(millis: Long, now: Long = kotlin.time.Clock.System.now().toEpochMilliseconds()): String {
    if (millis <= 0) return ""
    val zone = TimeZone.currentSystemDefault()
    val d = Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)
    val today = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone)
    fun two(n: Int) = n.toString().padStart(2, '0')
    if (d.date == today.date) {
        // The hour format chosen for the whole suite
        return if (is24Hours()) "${two(d.hour)}:${two(d.minute)}" else "${(d.hour + 11) % 12 + 1}:${two(d.minute)} ${if (d.hour < 12) "AM" else "PM"}"
    }
    return when (LocaleManager.code.value) {
        "en" -> "${two(d.monthNumber)}/${two(d.dayOfMonth)}/${d.year}"
        "zh", "ja" -> "${d.year}/${two(d.monthNumber)}/${two(d.dayOfMonth)}"
        "de", "ru" -> "${two(d.dayOfMonth)}.${two(d.monthNumber)}.${d.year}"
        else -> "${two(d.dayOfMonth)}/${two(d.monthNumber)}/${d.year}"
    }
}

// Pictures are read a few at a time, and the last ones are kept
private val decoding = Semaphore(3)
private val cache = LinkedHashMap<String, ImageBitmap?>()

@Composable
fun rememberPicture(path: String, kind: Kind, modified: Long, px: Int): ImageBitmap? {
    val key = "$path|$modified|$px"
    val picture by produceState(cache[key], key) {
        if (kind != Kind.Image && kind != Kind.Video && kind != Kind.Audio && kind != Kind.Apk) return@produceState
        if (cache.containsKey(key)) {
            value = cache[key]
            return@produceState
        }
        val loaded = decoding.withPermit { withContext(IoDispatcher) { loadPicture(path, kind, px) } }
        cache[key] = loaded
        while (cache.size > 160) cache.remove(cache.keys.first())
        value = loaded
    }
    return picture
}

/**
 * The picture of a file in a list. Material: folders in a cookie shape, the rest in a soft square.
 * Nothing: a thin ring and a line icon; only a selected item turns solid.
 */
@Composable
fun FileBadge(entry: Entry, size: Dp = 48.dp, selected: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val dots = nothing
    val shape = if (dots) CircleShape else RoundedCornerShape(size / 3.4f)
    // The badge turns over when the item is picked
    val still = LocalReducedMotion.current
    val turn by animateFloatAsState(if (selected) 180f else 0f, if (still) tween(0) else MaterialTheme.motionScheme.defaultSpatialSpec(), label = "pick")
    Box(Modifier.size(size).graphicsLayer { rotationY = turn; cameraDistance = 12 * density }, contentAlignment = Alignment.Center) {
        if (turn > 90f) {
            Box(Modifier.fillMaxSize().clip(shape).background(scheme.primary).graphicsLayer { rotationY = 180f }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = scheme.onPrimary, modifier = Modifier.size(size / 2))
            }
            return@Box
        }
        val picture = rememberPicture(entry.path, entry.kind, entry.modified, 192)
        if (picture != null) {
            Image(picture, null, Modifier.fillMaxSize().clip(RoundedCornerShape(if (dots) size / 6 else size / 3.4f)), contentScale = ContentScale.Crop)
            return@Box
        }
        val icon = iconOf(entry.kind, !dots)
        when {
            dots -> Box(Modifier.fillMaxSize().border(1.dp, scheme.outline, shape), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = if (entry.dir) scheme.onSurface else scheme.onSurfaceVariant, modifier = Modifier.size(size / 2))
                // A folder carries one dot of the accent
                if (entry.dir) Box(Modifier.align(Alignment.TopEnd).padding(size / 9).size(size / 9).clip(CircleShape).background(scheme.onSurface))
            }
            entry.dir -> M3CookieBadge(color = scheme.primaryContainer, size = size) {
                Icon(icon, null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(size / 2))
            }
            else -> Box(Modifier.fillMaxSize().clip(shape).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(size / 2))
            }
        }
    }
}

/** One side of a swipe: what shows under the finger, and what letting go past the line does. */
class SwipeAction(val icon: ImageVector, val label: String, val destructive: Boolean = false, val leaves: Boolean = false, val run: () -> Unit)

/**
 * A row that follows the finger. Under it, the icon and the name of what will happen; once far enough the colour
 * turns full and the phone ticks. Letting go before that, or bringing the finger back, does nothing.
 * [start] is what a swipe toward the start does (left, in French), [end] the other way.
 */
@Composable
fun SwipeRow(
    enabled: Boolean,
    start: SwipeAction?,
    end: SwipeAction?,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptics()
    val scheme = MaterialTheme.colorScheme
    val dots = nothing
    val motion = LocalStyleMotion.current
    val still = LocalNoAnimations.current || LocalReducedMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Negative is toward the start, whatever the writing direction. Read and written at once: the finger is followed exactly
    var offset by remember { mutableFloatStateOf(0f) }
    val height = remember { Animatable(1f) }
    var width by remember { mutableStateOf(1) }
    var armed by remember { mutableStateOf(false) }
    var settling by remember { mutableStateOf<Job?>(null) }
    val line = width * 0.4f
    val drag = rememberDraggableState { delta ->
        val low = if (start != null) -width.toFloat() else 0f
        val high = if (end != null) width.toFloat() else 0f
        offset = (offset + if (rtl) -delta else delta).coerceIn(low, high)
        val past = abs(offset) > line
        if (past != armed) {
            armed = past
            haptic(M3Haptic.Medium)
        }
    }
    suspend fun slide(to: Float, spec: AnimationSpec<Float>) = animate(offset, to, animationSpec = spec) { value, _ -> offset = value }
    Box(
        Modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .graphicsLayer { alpha = height.value }
            .collapse { height.value }
            .semantics {
                if (enabled) customActions = listOfNotNull(start, end).map { a -> CustomAccessibilityAction(a.label) { a.run(); true } }
            }
            .draggable(
                drag,
                Orientation.Horizontal,
                enabled = enabled,
                onDragStarted = { settling?.cancel() },
                onDragStopped = { velocity ->
                    val speed = if (rtl) -velocity else velocity
                    val action = if (offset < 0) start else end
                    // A quick flick counts too, but only well on its way and in the same direction
                    val flicked = abs(speed) > 2200 && speed * offset > 0 && abs(offset) > width * 0.2f
                    val done = action != null && (abs(offset) > line || flicked)
                    armed = false
                    settling = scope.launch {
                        if (done && action!!.leaves) {
                            slide(if (offset < 0) -width.toFloat() else width.toFloat(), tween(if (still) 0 else 180, easing = motion.easing))
                            height.animateTo(0f, tween(if (still) 0 else 220, easing = motion.easing))
                            action.run()
                            // The row comes back when the file could not be deleted
                            kotlinx.coroutines.delay(1500)
                            offset = 0f
                            height.snapTo(1f)
                        } else {
                            if (done) action!!.run()
                            slide(0f, if (still) tween(0) else spring(if (dots) 0.9f else 0.75f, 500f))
                        }
                    }
                },
            ),
    ) {
        val open = abs(offset)
        val action = if (offset < 0) start else end
        if (open > 1f && action != null) {
            // The side the row uncovers, on the screen
            val atRight = (offset < 0) != rtl
            val full = if (action.destructive) scheme.error else scheme.primary
            val soft = if (action.destructive) scheme.errorContainer else scheme.secondaryContainer
            val on = when {
                armed -> if (action.destructive) scheme.onError else scheme.onPrimary
                else -> if (action.destructive) scheme.onErrorContainer else scheme.onSecondaryContainer
            }
            Box(
                Modifier.matchParentSize().padding(horizontal = 8.dp, vertical = 2.dp).drawBehind {
                    val w = open.coerceAtMost(size.width)
                    val x = if (atRight) size.width - w else 0f
                    val radius = androidx.compose.ui.geometry.CornerRadius(if (dots) size.height / 2 else 20.dp.toPx())
                    drawRoundRect(if (armed) full else soft, Offset(x, 0f), androidx.compose.ui.geometry.Size(w, size.height), radius)
                },
                contentAlignment = androidx.compose.ui.AbsoluteAlignment.run { if (atRight) CenterRight else CenterLeft },
            ) {
                val grow by animateFloatAsState(if (armed) 1.2f else 1f, label = "swipe")
                Column(Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(action.icon, null, tint = on, modifier = Modifier.graphicsLayer { scaleX = grow; scaleY = grow })
                    if (open > width * 0.22f) Text(action.label, color = on, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
        Box(Modifier.offset { IntOffset((if (rtl) -offset else offset).roundToInt(), 0) }) { content() }
    }
}

/** Shrinks the height of the content, from all of it (1) to nothing (0). */
private fun Modifier.collapse(fraction: () -> Float): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val placed = measurable.measure(constraints)
        layout(placed.width, (placed.height * fraction()).roundToInt()) { placed.place(0, 0) }
    },
)

/**
 * How full a storage is. Material: a thick rounded bar. Nothing: a row of dots, the last lit one red.
 * It fills from empty when the screen opens.
 */
@Composable
fun SpaceBar(used: Float, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val scheme = MaterialTheme.colorScheme
    val dots = nothing
    val still = LocalReducedMotion.current || LocalNoAnimations.current
    val shown = remember { Animatable(if (still) used else 0f) }
    LaunchedEffect(used, still) { if (still) shown.snapTo(used) else shown.animateTo(used, tween(700, easing = com.sanobld.suite.ui.theme.M3Motion.Standard)) }
    val track = if (dots) scheme.onSurface.copy(alpha = 0.13f) else scheme.surfaceContainerHighest
    val fill = scheme.primary
    val accent = scheme.tertiary
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (dots) {
            val step = size.height * 1.25f
            val count = ((size.width + step - size.height) / step).toInt().coerceAtLeast(1)
            val lit = (count * shown.value).roundToInt()
            for (i in 0 until count) {
                val x = size.height / 2 + i * step
                drawCircle(
                    when {
                        i >= lit -> track
                        i == lit - 1 -> accent
                        else -> fill
                    },
                    size.height / 2,
                    Offset(if (rtl) size.width - x else x, size.height / 2),
                )
            }
        } else {
            val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = radius)
            val w = (size.width * shown.value).coerceAtLeast(if (used > 0f) size.height else 0f)
            drawRoundRect(if (used > 0.9f) scheme.error else fill, Offset(if (rtl) size.width - w else 0f, 0f), androidx.compose.ui.geometry.Size(w, size.height), radius)
        }
    }
}

/** A dot matrix that fills from the middle, shown while something is read. Material keeps its spinner. */
@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (!nothing || LocalReducedMotion.current) {
            com.sanobld.suite.ui.components.M3Spinner()
        } else {
            val color = MaterialTheme.colorScheme.onSurface
            val turn = com.sanobld.suite.ui.theme.rememberLoop(900)
            Canvas(Modifier.size(56.dp)) {
                val step = size.width / 5
                for (x in 0 until 5) for (y in 0 until 5) {
                    val distance = (abs(x - 2) + abs(y - 2)) / 4f
                    val wave = 1f - abs(((turn.value - distance * 0.6f + 1f) % 1f) * 2f - 1f)
                    drawCircle(color.copy(alpha = 0.13f + 0.87f * wave), step * 0.3f, Offset(step * (x + 0.5f), step * (y + 0.5f)))
                }
            }
        }
    }
}

/** A title over a group of rows. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (nothing) text.uppercase() else text,
            Modifier.weight(1f),
            style = if (nothing) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
            color = if (nothing) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        action()
    }
}

/** One line of a menu. */
class MenuAction(val label: String, val icon: ImageVector, val checked: Boolean = false, val run: () -> Unit)

/** The menu of the suite, hung from whatever stands beside it in the same box. */
@Composable
fun ActionMenu(open: Boolean, onDismiss: () -> Unit, actions: List<MenuAction>) {
    M3BubbleMenu(
        open, onDismiss, actions, actions.firstOrNull { it.checked }, { onDismiss(); it.run() },
        label = { it.label },
        icon = { Icon(it.icon, null) },
    )
}

/** An icon button whose shape answers the press, for the headers and the rows. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActionIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color? = null, onClick: () -> Unit) {
    IconButton(onClick, IconButtonDefaults.shapes(), modifier, enabled) {
        Icon(icon, label, tint = tint ?: LocalContentColor.current)
    }
}
