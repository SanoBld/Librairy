package com.sanobld.suite.weather.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3LoadingIndicator
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.theme.AppTooltip
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.m3Clickable
import com.sanobld.suite.weather.Weather
import com.sanobld.suite.weather.data.RadarFrame
import com.sanobld.suite.weather.rememberUnits
import com.sanobld.suite.weather.ui.minuteNow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Colours of the rain pictures, from light to very heavy (palette "Universal Blue" of RainViewer). */
private val RainScale = listOf(0xFF88DDEE, 0xFF0099CC, 0xFF005588, 0xFFFFEE00, 0xFFFF7700, 0xFFEE0000, 0xFF990000).map { Color(it) }

/** The list of pictures, asked again when it is ten minutes old. Null while it was never received. */
@Composable
internal fun rememberRadarFrames(): Pair<List<RadarFrame>?, Boolean> {
    var frames by remember { mutableStateOf<List<RadarFrame>?>(null) }
    var failed by remember { mutableStateOf(false) }
    val active = LocalPageActive.current
    LaunchedEffect(active) {
        while (active) {
            AppVisibility.awaitVisible()
            val last = frames?.lastOrNull()?.time ?: 0
            if (Weather.repository.now() / 1000 - last > 12 * 60) try {
                frames = Weather.repository.radar()
                failed = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
            delay(if (failed) 30_000 else 120_000)
        }
    }
    return frames to failed
}

@Composable
fun RadarTab() {
    val repo = Weather.repository
    val places by repo.places.collectAsState()
    val selected by repo.selected.collectAsState()
    val place = places.firstOrNull { it.id == selected } ?: places.firstOrNull()
    val density = LocalDensity.current.density
    val scheme = MaterialTheme.colorScheme
    val units = rememberUnits()

    // Without a place: the whole of Europe and a little more
    val view = remember { MapView(place?.lat ?: 47.0, place?.lon ?: 8.0, if (place == null) 3.2 else 5.8) }
    var centred by remember { mutableStateOf(place?.id) }
    LaunchedEffect(place?.id) {
        if (place != null && centred != place.id) {
            centred = place.id
            view.moveTo(place.lat, place.lon, 5.8)
        }
    }
    val tiles = remember { RadarTiles() }
    val (all, failed) = rememberRadarFrames()
    // One picture out of two: enough to see the rain move, half the requests
    val frames = remember(all) { all.orEmpty().let { l -> l.filterIndexed { i, _ -> (l.size - 1 - i) % 2 == 0 } } }
    var index by remember(frames) { mutableIntStateOf((frames.size - 1).coerceAtLeast(0)) }
    var playing by remember { mutableStateOf(false) }
    var ready by remember(frames) { mutableFloatStateOf(0f) }
    val active = LocalPageActive.current
    val visible by AppVisibility.visible.collectAsState()
    LaunchedEffect(playing, ready >= 1f, active && visible, frames) {
        if (!playing || !active || !visible || ready < 1f || frames.isEmpty()) return@LaunchedEffect
        while (true) {
            // Longer on the last one: it is the weather of now
            delay(if (index == frames.lastIndex) 1200 else 450)
            index = (index + 1) % frames.size
        }
    }

    TabPage(tx("weather_tab_map")) {
        Box(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 12.dp).clip(MaterialTheme.shapes.extraLarge)) {
            val about = tx("weather_map_a11y")
            RadarMap(
                view, tiles, frames.getOrNull(index), place?.let { it.lat to it.lon },
                Modifier.fillMaxSize().semantics { contentDescription = about },
                ahead = if (playing) frames else emptyList(), onReady = { ready = it },
            )
            Column(Modifier.align(Alignment.TopEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val middle = Offset(view.size.width / 2f, view.size.height / 2f)
                MapButton(Icons.Rounded.Add, tx("weather_map_in")) { view.zoomBy(1.0, middle, density) }
                MapButton(Icons.Rounded.Remove, tx("weather_map_out")) { view.zoomBy(-1.0, middle, density) }
                if (place != null) MapButton(Icons.Rounded.MyLocation, tx("weather_map_centre", mapOf("place" to placeName(place)))) { view.moveTo(place.lat, place.lon) }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).padding(12.dp).padding(bottom = LocalBottomBarSpace.current).widthIn(max = 560.dp).fillMaxWidth()
                    .clip(MaterialTheme.shapes.large).background(scheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                val frame = frames.getOrNull(index)
                if (frame == null) {
                    Text(if (failed) tx("weather_map_failed") else tx("weather_map_loading"), style = MaterialTheme.typography.bodyMedium)
                } else {
                    val now = minuteNow()
                    val minutes = ((now / 1000 - frame.time) / 60).toInt().coerceAtLeast(0)
                    val at = Instant.fromEpochSeconds(frame.time).toLocalDateTime(TimeZone.currentSystemDefault())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (playing && ready < 1f) {
                            Box(Modifier.width(48.dp).height(48.dp), contentAlignment = Alignment.Center) { M3LoadingIndicator(progress = null, size = 40.dp) }
                        } else {
                            MapButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tx(if (playing) "weather_map_pause" else "weather_map_play")) { playing = !playing }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(units.time(at), style = MaterialTheme.typography.titleMedium)
                            Text(if (minutes < 1) tx("weather_now") else tx("weather_minutes_ago", mapOf("n" to minutes.toString())), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    val label = tx("weather_map_time")
                    if (frames.size > 1) Slider(
                        value = index.toFloat(), onValueChange = { playing = false; index = it.toInt().coerceIn(frames.indices) },
                        valueRange = 0f..frames.lastIndex.toFloat(), steps = (frames.size - 2).coerceAtLeast(0),
                        modifier = Modifier.semantics { contentDescription = label },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tx("weather_map_light"), style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(RainScale)))
                        Text(tx("weather_map_heavy"), style = MaterialTheme.typography.labelMedium)
                    }
                    // Asked by the service: its name with a link, on the map
                    Text(
                        tx("weather_map_credit"), Modifier.padding(top = 6.dp).m3Clickable(onClick = { M3Overlay.openUrl("https://www.rainviewer.com") }).padding(vertical = 6.dp),
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun placeName(p: com.sanobld.suite.weather.data.Place): String = p.name.ifEmpty { tx("weather_here") }

@Composable
private fun MapButton(icon: ImageVector, text: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    AppTooltip(text) {
        Box(
            Modifier.width(48.dp).height(48.dp).m3Clickable(onClick = onClick, shape = RoundedCornerShape(50)).background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = text, tint = scheme.onPrimaryContainer) }
    }
}
