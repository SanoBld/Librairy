package com.sanobld.suite.maps.ui

import kotlinx.coroutines.launch
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.maps.map.mapColors
import com.sanobld.suite.maps.map.Overlay
import com.sanobld.suite.maps.map.MapMode
import com.sanobld.suite.maps.map.MapLook
import com.sanobld.suite.maps.map.MapColors
import com.sanobld.suite.maps.map.Camera
import com.sanobld.suite.maps.data.tilesOf
import com.sanobld.suite.maps.data.OfflineMaps
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.material3.Surface
import androidx.compose.material.icons.rounded.Add
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import androidx.compose.runtime.collectAsState
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.data.OfflineArea
import com.sanobld.suite.maps.data.OfflinePref
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.settings.SettingsNote
import com.sanobld.suite.ui.settings.SettingsPageFrame

private fun size(bytes: Long) = "${(bytes / 100_000) / 10.0} " + tx("maps_megabytes")

/** Starts a download, and says how it ended. */
internal fun fetchArea(area: OfflineArea) = Maps.navigator.offline.fetch(area) { problem ->
    M3Overlay.toast(tx(problem ?: "maps_offline_done"))
    Maps.navigator.tiles.forget()
}

/** The download under way: how far it is, and the way to stop it. */
@Composable
internal fun DownloadProgress() {
    val download by Maps.navigator.offline.download.collectAsState()
    Column(Modifier.animateContentSize()) {
        val d = download ?: return@Column
        val done by animateFloatAsState(d.done / d.total.coerceAtLeast(1).toFloat())
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(d.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                LinearWavyProgressIndicator(progress = { done }, Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            RoundButton(Icons.Rounded.Close, tx("maps_cancel"), onClick = Maps.navigator.offline::cancel)
        }
    }
}

/** The settings page of the downloaded areas. */
@Composable
fun OfflinePage(nav: NavController) {
    var choosing by remember { mutableStateOf(false) }
    if (choosing) return AreaPicker { choosing = false }
    val navigator = Maps.navigator
    val lines by navigator.settings.collectAsState(OfflinePref)
    val areas = lines.mapNotNull(OfflineArea::read)
    SettingsPageFrame(nav, tx("maps_offline_maps")) {
        SettingsNote(Icons.Rounded.Info, tx("maps_offline_how"), tone = 1)
        M3LabelButton(tx("maps_offline_add"), { choosing = true }, icon = Icons.Rounded.Add, expand = true)
        DownloadProgress()
        if (areas.isEmpty()) Note(tx("maps_offline_none"))
        else Group {
            for (area in areas) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Mark(Icons.Rounded.Download, MaterialTheme.colorScheme.primary, 36)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(area.name, maxLines = 2)
                    Text(
                        size(area.bytes) + if (area.old()) " · " + tx("maps_offline_old") else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (area.old()) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RoundButton(Icons.Rounded.Refresh, tx("maps_offline_update")) { fetchArea(area) }
                RoundButton(Icons.Rounded.Delete, tx("maps_offline_delete")) {
                    navigator.offline.delete(area)
                    navigator.tiles.forget()
                }
            }
        }
    }
}

/** The map with a frame on it: move it until the wanted country is inside, then download. */
@Composable
private fun AreaPicker(onClose: () -> Unit) {
    val navigator = Maps.navigator
    val map = remember { MapState(Camera(navigator.lastKnown() ?: LatLon(46.6, 2.4), if (navigator.lastKnown() != null) 11.0 else 5.5)) }
    val scheme = MaterialTheme.colorScheme
    val colors = mapColors(isSystemInDarkTheme(), scheme, MapMode.Standard, MapLook("accent", "accent", true))
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val download by navigator.offline.download.collectAsState()
    PlatformBackHandler(true, onClose)

    // The frame, in from the edges to leave room for the words above and the button below
    fun corners(): List<LatLon> {
        val s = map.size
        val (l, t, r, b) = listOf(24f * density, 130f * density, s.width - 24f * density, s.height - 170f * density)
        return listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).map { map.camera.toPoint(it, s, density) }
    }
    // Worked out again only when the map has moved
    val fits by remember {
        derivedStateOf {
            map.camera
            if (map.size.height < 320f * density) false
            else corners().let { c -> tilesOf(c.minOf { it.lat }, c.minOf { it.lon }, c.maxOf { it.lat }, c.maxOf { it.lon }).size <= OfflineMaps.MOST_TILES }
        }
    }
    Box(Modifier.fillMaxSize()) {
        MapView(map, navigator.tiles, colors, Overlay(), buildings = false, onTap = {}, onLongPress = {}, modifier = Modifier.fillMaxSize(), marks = false)
        val frame by animateColorAsState(if (fits) scheme.primary else scheme.error)
        Box(
            Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 130.dp, bottom = 170.dp)
                .border(3.dp, frame, RoundedCornerShape(24.dp)),
        )
        Surface(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp), color = scheme.surfaceContainerHigh, shadowElevation = 4.dp,
        ) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Rounded.Close, tx("maps_close"), onClick = onClose)
                Text(tx(if (fits) "maps_offline_move" else "maps_offline_too_big"), Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
            if (download != null) Surface(shape = RoundedCornerShape(24.dp), color = scheme.surfaceContainerHigh) {
                Box(Modifier.padding(horizontal = 14.dp)) { DownloadProgress() }
            } else M3LabelButton(
                tx("maps_offline_download"), {
                    if (fits) scope.launch {
                        val c = corners()
                        val centre = map.camera.center
                        val name = navigator.backend.reverse(centre)?.let { it.detail.ifEmpty { it.name } }
                            ?: "${(centre.lat * 100).toInt() / 100.0}, ${(centre.lon * 100).toInt() / 100.0}"
                        fetchArea(OfflineArea(name, c.minOf { it.lat }, c.minOf { it.lon }, c.maxOf { it.lat }, c.maxOf { it.lon }, 0, 0))
                        onClose()
                    } else M3Overlay.toast(tx("maps_offline_too_big"))
                },
                icon = Icons.Rounded.Download, expand = true,
            )
        }
    }
}
