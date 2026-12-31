@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.sanobld.suite.maps.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.background
import org.jetbrains.compose.resources.decodeToImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.material.icons.rounded.Person
import com.sanobld.suite.maps.data.answers
import com.sanobld.suite.maps.data.folded
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.distance
import com.sanobld.suite.maps.map.color
import com.sanobld.suite.maps.map.icon
import com.sanobld.suite.maps.nav.Navigator
import com.sanobld.suite.ui.navigation.SettingsButton
import com.sanobld.suite.ui.theme.m3Clickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal val defaultPlaceIcon get() = Icons.Rounded.Place

/** The kinds offered at once, in the order one needs them on the road. */
internal val AroundKinds = listOf(
    PlaceKind.Fuel, PlaceKind.Parking, PlaceKind.Charging, PlaceKind.Restaurant,
    PlaceKind.Supermarket, PlaceKind.Bakery, PlaceKind.Cafe, PlaceKind.Pharmacy,
    PlaceKind.Hotel, PlaceKind.Bank, PlaceKind.Train, PlaceKind.Rest,
)

/** The search field as a button: the first thing under the finger. */
@Composable
internal fun SearchBar(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(Modifier.weight(1f).m3Clickable(onClick, shape = RoundedCornerShape(16.dp), bounce = false), shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainerHighest) {
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, null, tint = scheme.onSurfaceVariant)
                Text(tx("maps_search"), Modifier.padding(start = 10.dp), color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(4.dp))
        SettingsButton()
    }
}

/** What was kept: home, work, the car, the favourites. Under them, what is around and what was asked before. */
@Composable
internal fun HomeContent(
    home: Poi?,
    work: Poi?,
    parked: Poi?,
    favorites: List<Poi>,
    recent: List<Poi>,
    units: String,
    from: com.sanobld.suite.maps.data.LatLon?,
    onPlace: (Poi) -> Unit,
    onGo: (Poi) -> Unit,
    onSet: (Picking) -> Unit,
    onAround: (PlaceKind) -> Unit,
    onPark: () -> Unit,
    /** The buttons as the hand arranged them. */
    order: List<String> = emptyList(),
    onOrder: (List<String>) -> Unit = {},
    /** Kinds pinned before the buttons could be moved: they still come first. */
    pinned: List<String> = emptyList(),
    /** What stands below the places. */
    more: @Composable () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    // One grid, in the order chosen by hand: hold a button and slide it
    val places = listOf("home", "work", "park", "favorite")
    val ids = arranged(order, places + pinned + AroundKinds.map { it.key }.filter { it !in pinned })
    val label = MaterialTheme.typography.labelMedium.lineHeight
    val cell = 78.dp + with(LocalDensity.current) { label.toDp() }
    ReorderGrid(ids, 4, cell, onOrder, onHold = { if (it == "home") onSet(Picking.Home) else if (it == "work") onSet(Picking.Work) }) { id, modifier ->
        when (id) {
            "home" -> MarkTile(Icons.Rounded.Home, Color(0xFF2F77D1), tx("maps_home"), modifier) { if (home != null) onGo(home) else onSet(Picking.Home) }
            "work" -> MarkTile(Icons.Rounded.Work, Color(0xFF8C6A4F), tx("maps_work"), modifier) { if (work != null) onGo(work) else onSet(Picking.Work) }
            "park" -> MarkTile(Icons.Rounded.LocalParking, Color(0xFF3D8BE0), tx(if (parked != null) "maps_my_car" else "maps_park"), modifier) {
                if (parked != null) onPlace(parked) else onPark()
            }
            "favorite" -> MarkTile(Icons.Rounded.Star, Color(0xFFE3A400), tx("maps_add_favorite"), modifier) { onSet(Picking.Favorite) }
            else -> AroundKinds.firstOrNull { it.key == id }?.let { kind ->
                MarkTile(kind.icon(), kind.color(), tx("maps_kind_${kind.key}"), modifier) { onAround(kind) }
            }
        }
    }
    Text(tx("maps_reorder_hint"), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    if (favorites.isNotEmpty()) {
        Heading(tx("maps_favorites"))
        Group { for (p in favorites) PlaceRow(p, PlaceMarks.icon(p.mark), from?.let { distance(it, p.point) }, units) { onPlace(p) } }
    }
    if (recent.isNotEmpty()) {
        Heading(tx("maps_history"))
        Group { for (p in recent) PlaceRow(p, Icons.Rounded.History, from?.let { distance(it, p.point) }, units) { onPlace(p) } }
    }
    more()
    Spacer(Modifier.size(8.dp))
    Text(
        "© OpenStreetMap · OpenMapTiles · OpenFreeMap",
        Modifier.m3Clickable({ com.sanobld.suite.ui.components.M3Overlay.openUrl("https://www.openstreetmap.org/copyright") }, bounce = false).padding(4.dp),
        style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
    )
}

/** What a search is for. */
internal enum class Picking { Destination, Stop, Start, Home, Work, Favorite }

private sealed interface Found {
    data object Idle : Found
    data object Busy : Found
    class Places(val list: List<Poi>) : Found
    data object Offline : Found
}

@Composable
internal fun SearchField(query: String, onQuery: (String) -> Unit, picking: Picking, focus: FocusRequester, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val hint = tx(when (picking) {
        Picking.Home -> "maps_search_home"
        Picking.Work -> "maps_search_work"
        Picking.Start -> "maps_search_start"
        Picking.Stop -> "maps_add_stop"
        Picking.Favorite -> "maps_add_favorite"
        Picking.Destination -> "maps_search"
    })
    // The bar of LastStats: one pill, the way back at its head, and a single cross that empties what was typed
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp))
            .background(lerp(scheme.surfaceContainerHigh, scheme.primaryContainer, 0.5f)).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, tx("maps_back"), tint = scheme.primary, color = Color.Transparent, onClick = onClose)
        Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            if (query.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                query, onQuery, Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(scheme.primary),
            )
        }
        if (query.isNotEmpty()) RoundButton(Icons.Rounded.Close, tx("maps_clear"), tint = scheme.primary, color = Color.Transparent) { onQuery("") }
    }
}

@Composable
internal fun SearchResults(query: String, navigator: Navigator, saved: List<Pair<Poi, Int>>, units: String, onPick: (Poi) -> Unit, onAround: (PlaceKind) -> Unit) {
    var found by remember { mutableStateOf<Found>(Found.Idle) }
    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            found = Found.Idle
            return@LaunchedEffect
        }
        // One request when the typing stops, not one for each letter
        delay(400)
        found = Found.Busy
        found = try {
            Found.Places(navigator.backend.search(query.trim(), navigator.lastKnown(), LocaleManager.code.value))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Found.Offline
        }
    }
    val from = navigator.lastKnown()
    // Pictures of the first places found, as they come
    var pictures by remember { mutableStateOf(emptyMap<com.sanobld.suite.maps.data.LatLon, ImageBitmap>()) }
    LaunchedEffect(found) {
        val list = (found as? Found.Places)?.list ?: return@LaunchedEffect
        for (p in list.take(5)) {
            val bytes = navigator.backend.thumbnail(p, LocaleManager.code.value) ?: continue
            runCatching { bytes.decodeToImageBitmap() }.getOrNull()?.let { pictures = pictures + (p.point to it) }
        }
    }
    // Kinds of places whose name starts with what is typed
    val typed = query.trim()
    val kinds = if (typed.length < 3) emptyList() else PlaceKind.entries.filter { folded(tx("maps_kind_${it.key}")).startsWith(folded(typed)) }
    // One's own places answer first, at once and without a network
    // "Domicile" and "Travail" answer too, though their place bears the name of its street
    val words = listOf(tx("maps_home"), tx("maps_work"))
    val own = if (typed.length < 2) emptyList() else saved.distinctBy { it.first.point }.filter { (p, type) ->
        answers(p.name, typed) || answers(p.detail, typed) || (type < 2 && answers(words[type], typed))
    }.take(4)
    if (own.isNotEmpty()) Group(Modifier.padding(bottom = 8.dp)) { for ((p, type) in own) PlaceRow(p, savedIcon(p, type), from?.let { distance(it, p.point) }, units) { onPick(p) } }
    for (kind in kinds.take(2)) Group(Modifier.padding(bottom = 8.dp)) {
        PlaceRow(Poi(tx("maps_kind_${kind.key}"), tx("maps_around"), from ?: com.sanobld.suite.maps.data.LatLon(0.0, 0.0), kind.key)) { onAround(kind) }
    }
    when (val f = found) {
        Found.Idle -> {
            if (saved.isNotEmpty()) Group {
                for ((p, type) in saved.distinctBy { it.first.point }) {
                    PlaceRow(p, savedIcon(p, type)) { onPick(p) }
                }
            }
        }
        Found.Busy -> Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { LoadingIndicator(Modifier.size(48.dp)) }
        Found.Offline -> Note(tx("maps_offline"))
        is Found.Places -> if (f.list.isEmpty() && own.isEmpty()) Note(tx("maps_nothing"))
        else if (f.list.isNotEmpty()) Group { for (p in f.list.filter { p -> own.none { it.first.point == p.point } }) PlaceRow(p, metres = from?.let { distance(it, p.point) }, units = units, picture = pictures[p.point]) { onPick(p) } }
    }
}

/** The sign of a place already known: home, work, the one chosen for a kept place, or the clock of a past search. */
private fun savedIcon(p: Poi, type: Int) = when (type) {
    0 -> Icons.Rounded.Home
    1 -> Icons.Rounded.Work
    2 -> PlaceMarks.icon(p.mark)
    4 -> Icons.Rounded.Person
    else -> Icons.Rounded.History
}
