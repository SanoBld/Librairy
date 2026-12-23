package com.sanobld.suite.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.core.L
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3CookieBadge
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.M3SegmentTile
import com.sanobld.suite.ui.components.M3ShapeMorph
import com.sanobld.suite.ui.theme.ColorMath
import com.sanobld.suite.ui.theme.colorToHex
import com.sanobld.suite.ui.theme.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ── Constants ────────────────────────────────────────────────────────────────

/** Accent colours of the colour picker row: colour, key, string key. */
data class AccentOption(val color: Color, val key: String, val labelKey: String)

val SettingsAccentOptions = listOf(
    AccentOption(Color(0xFF7C3AED), "purple", "accent_purple"),
    AccentOption(Color(0xFF1D4ED8), "blue", "accent_blue"),
    AccentOption(Color(0xFF059669), "green", "accent_green"),
    AccentOption(Color(0xFFDC2626), "red", "accent_red"),
    AccentOption(Color(0xFFD97706), "orange", "accent_orange"),
    AccentOption(Color(0xFFDB2777), "pink", "accent_pink"),
    AccentOption(Color(0xFF0F766E), "teal", "accent_teal"),
    AccentOption(Color(0xFF607D8B), "neutral", "accent_neutral"),
)

// ── Section ──────────────────────────────────────────────────────────────────

/** Collects the rows of a [SettingsSection]. */
class SettingsSectionScope {
    internal val rows = mutableListOf<@Composable () -> Unit>()

    /** One row of the group. */
    fun row(content: @Composable () -> Unit) {
        rows.add(content)
    }
}

/** A titled group of rows with joined rounded corners. It slides in the first time it shows. */
@Composable
fun SettingsSection(
    label: String,
    modifier: Modifier = Modifier,
    footer: String? = null,
    content: SettingsSectionScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = SettingsSectionScope().apply(content)
    val reduce = LocalReducedMotion.current
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduce) progress.animateTo(1f, tween(320)) }
    val density = LocalDensity.current
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = progress.value.coerceIn(0f, 1f)
                translationY = (1f - progress.value) * 16f * density.density
            },
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = scheme.primary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 32.dp, bottom = 12.dp),
        )
        scope.rows.forEachIndexed { i, r ->
            M3SegmentTile(index = i, count = scope.rows.size) { r() }
        }
        // A short note under the group: plain text on the page, not a card of its own
        if (!footer.isNullOrEmpty()) {
            Text(
                footer,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 4.dp),
            )
        }
    }
}

/** Big card that shows a feature as on or off. */
@Composable
fun SettingsStatusCard(
    on: Boolean,
    title: String,
    subtitle: String,
    iconOn: ImageVector,
    iconOff: ImageVector,
    modifier: Modifier = Modifier,
    pill: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberHaptics()
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(on) {
        if (first) first = false else haptic(M3Haptic.Medium)
    }
    val fg = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    M3ShapeMorph(
        radius = M3Corners.all(if (on) 36.dp else 24.dp),
        color = if (on) scheme.primaryContainer else scheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
        padding = androidx.compose.foundation.layout.PaddingValues(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            M3CookieBadge(color = if (on) scheme.primary else scheme.surfaceContainerHighest, size = 60.dp) {
                AnimatedContent(targetState = on, label = "statusIcon") { v ->
                    Icon(
                        if (v) iconOn else iconOff,
                        null,
                        tint = if (v) scheme.onPrimary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = fg)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = fg.copy(alpha = 0.8f))
            }
            if (pill != null) {
                Text(
                    pill,
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSecondaryContainer,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(scheme.secondaryContainer)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

// ── Colour picker ────────────────────────────────────────────────────────────

private val QuickPresets = listOf(
    Color(0xFF7C3AED), Color(0xFF1D4ED8), Color(0xFF059669), Color(0xFFDC2626),
    Color(0xFFD97706), Color(0xFFDB2777), Color(0xFF0F766E), Color(0xFFEA580C),
    Color(0xFF0284C7), Color(0xFF16A34A), Color(0xFF000000), Color(0xFFFFFFFF),
)

private fun hslOf(c: Color): FloatArray {
    val out = FloatArray(3)
    ColorMath.colorToHSL(c.toArgb(), out)
    return out
}

private fun colorOf(h: Float, s: Float, l: Float): Color =
    Color(ColorMath.HSLToColor(floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))))

/** Reads "#RRGGBB" or "RRGGBB". Returns null when it is not a colour. */
fun parseHexColor(raw: String): Color? {
    val hex = raw.trim().removePrefix("#")
    if (hex.length != 6) return null
    val v = hex.toLongOrNull(16) ?: return null
    return Color((0xFF000000L or v).toInt())
}

@Composable
private fun GradientSlider(fraction: Float, colors: List<Color>, onChange: (Float) -> Unit, height: Int = 24) {
    var width by remember { mutableStateOf(1) }
    val density = LocalDensity.current
    val knob = 20.dp
    Box(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) { detectTapGestures { o -> onChange((o.x / width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onChange((change.position.x / width).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.horizontalGradient(colors)),
        )
        val knobPx = with(density) { knob.toPx() }
        val x = (fraction * width - knobPx / 2).coerceIn(0f, (width - knobPx).coerceAtLeast(0f))
        Box(
            Modifier
                .offset { IntOffset(x.roundToInt(), 0) }
                .size(width = knob, height = 32.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White)
                .border(1.5.dp, Color.Black.copy(alpha = 0.26f), RoundedCornerShape(6.dp)),
        )
    }
}

/** Dialog to pick any colour with hue, saturation, brightness and a hex field. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerDialog(initial: Color, onApply: (Color) -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val start = remember { hslOf(initial) }
    var h by remember { mutableStateOf(start[0]) }
    var s by remember { mutableStateOf(start[1]) }
    var l by remember { mutableStateOf(start[2]) }
    val color = colorOf(h, s, l)
    var hex by remember { mutableStateOf(colorToHex(color)) }
    var hexError by remember { mutableStateOf(false) }

    fun syncHex() {
        hex = colorToHex(colorOf(h, s, l))
        hexError = false
    }

    val hueColors = remember {
        listOf(0xFFFF0000, 0xFFFF8000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000)
            .map { Color(it) }
    }
    val pure = colorOf(h, 1f, 0.5f)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.colorPickerTitle) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(color)
                            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(16.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                    OutlinedTextField(
                        value = hex,
                        onValueChange = { v ->
                            hex = v
                            val c = parseHexColor(v)
                            if (c == null) hexError = true else {
                                val a = hslOf(c)
                                h = a[0]; s = a[1]; l = a[2]
                                hexError = false
                            }
                        },
                        label = { Text("HEX") },
                        isError = hexError,
                        supportingText = if (hexError) ({ Text(L.colorPickerInvalid) }) else null,
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(L.colorPickerHue, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                GradientSlider(h / 360f, hueColors, { h = it * 360f; syncHex() })
                Spacer(Modifier.height(14.dp))
                Text(L.colorPickerSaturation, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                GradientSlider(s, listOf(Color(0xFFBDBDBD), pure), { s = it; syncHex() }, height = 20)
                Spacer(Modifier.height(14.dp))
                Text(L.colorPickerBrightness, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                GradientSlider(l, listOf(Color.Black, pure, Color.White), { l = it; syncHex() }, height = 20)
                Spacer(Modifier.height(16.dp))
                Text(L.colorPickerQuickColors, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickPresets.forEach { c ->
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(1.dp, scheme.outlineVariant, CircleShape)
                                .pointerInput(c) {
                                    detectTapGestures {
                                        val a = hslOf(c)
                                        h = a[0]; s = a[1]; l = a[2]
                                        syncHex()
                                    }
                                },
                        )
                    }
                }
            }
        },
        confirmButton = {
            com.sanobld.suite.ui.components.M3DialogButtons(
                dismissLabel = L.commonCancel,
                onDismiss = onDismiss,
                confirmLabel = L.commonApply,
                onConfirm = { onApply(color) },
            )
        },
    )
}

// ── Page frame ───────────────────────────────────────────────────────────────

/** Top bar and a scrolling column. Every settings sub page starts with it. */
@Composable
fun SettingsPageFrame(
    nav: com.sanobld.suite.ui.navigation.NavController,
    title: String,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    /** How many buttons [actions] holds (glued to the back button). */
    actionCount: Int = 0,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    com.sanobld.suite.ui.components.PageScaffold(title = title, onBack = { nav.pop() }, actions = actions, actionCount = actionCount) { pad ->
        // Whole width scrolls (mouse wheel anywhere), content stays at a readable width on big screens
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState()),
            contentAlignment = androidx.compose.ui.Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .padding(20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )
        }
    }
}

/** Soft rounded note with a small icon. [tone] 0 = tertiary, 1 = neutral. */
@Composable
fun SettingsNote(icon: ImageVector, text: String, modifier: Modifier = Modifier, tone: Int = 0) {
    val scheme = MaterialTheme.colorScheme
    // Solid colours: the see-through tint gave dark text on a dark pink (hard to read)
    val bg = if (tone == 0) scheme.secondaryContainer else scheme.surfaceContainerHigh
    val fg = if (tone == 0) scheme.onSecondaryContainer else scheme.onSurfaceVariant
    Row(
        modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(bg)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(28.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = fg)
    }
}

/** 24 hour time picker in a dialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(hour: Int, minute: Int, onDismiss: () -> Unit, onPicked: (Int, Int) -> Unit) {
    val state = androidx.compose.material3.rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { androidx.compose.material3.TimePicker(state = state) },
        confirmButton = {
            com.sanobld.suite.ui.components.M3DialogButtons(
                dismissLabel = L.commonCancel,
                onDismiss = onDismiss,
                confirmLabel = L.commonApply,
                onConfirm = { onPicked(state.hour, state.minute) },
            )
        },
    )
}
