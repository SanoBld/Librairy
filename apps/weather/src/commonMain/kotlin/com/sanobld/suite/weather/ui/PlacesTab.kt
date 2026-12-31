package com.sanobld.suite.weather.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.core.tx
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3EmptyState
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3Loader
import com.sanobld.suite.ui.components.M3PressCard
import com.sanobld.suite.ui.components.M3SearchField
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.settings.PickItem
import com.sanobld.suite.ui.settings.PickSortSheet
import com.sanobld.suite.ui.theme.AppTooltip
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.weather.Weather
import com.sanobld.suite.weather.data.Place
import com.sanobld.suite.weather.data.PlaceState
import com.sanobld.suite.weather.data.QuotaException
import com.sanobld.suite.weather.data.ServiceException
import com.sanobld.suite.weather.data.WeatherError
import com.sanobld.suite.weather.data.skyName
import com.sanobld.suite.weather.map.placeName
import com.sanobld.suite.weather.rememberUnits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Answer to a search. */
private sealed interface Found {
    data object Busy : Found
    class Towns(val list: List<Place>) : Found
    class Failed(val error: WeatherError) : Found
}

@Composable
fun PlacesTab() {
    val repo = Weather.repository
    val nav = currentNav()
    val places by repo.places.collectAsState()
    val states by repo.states.collectAsState()
    val selected by repo.selected.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<Found?>(null) }
    var sorting by remember { mutableStateOf(false) }
    val nothing = isNothing()
    // The field keeps its own text: a new one is made to empty it
    var field by rememberSaveable { mutableIntStateOf(0) }

    fun open(p: Place) {
        repo.select(p.id)
        query = ""
        found = null
        field++
        nav.selectTab(0)
    }
    val locate = rememberLocate { open(places.firstOrNull { it.here } ?: return@rememberLocate) }

    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            found = null
            return@LaunchedEffect
        }
        // One request when the typing stops, not one for each letter
        delay(350)
        found = Found.Busy
        found = try {
            Found.Towns(repo.search(query))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Found.Failed(if (e is QuotaException) WeatherError.Quota else if (e is ServiceException) WeatherError.Service else WeatherError.Offline)
        }
    }
    val active = LocalPageActive.current
    // With no town yet there is one thing to do here, so the search field is ready to type
    val search = remember { FocusRequester() }
    LaunchedEffect(active) { if (active && places.isEmpty()) search.requestFocus() }
    LaunchedEffect(places, active) {
        for (p in places) repo.loadSaved(p.id)
        if (active) {
            AppVisibility.awaitVisible()
            for (p in places) repo.refresh(p.id)
        }
    }

    WeatherSurface {
    TabPage(
        tx("weather_tab_places"),
        actions = {
            if (places.isNotEmpty()) AppTooltip(tx("weather_edit_places")) {
                IconButton(onClick = { sorting = true }) { Icon(Icons.Rounded.Edit, contentDescription = tx("weather_edit_places")) }
            }
        },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                key(field) { M3SearchField(tx("weather_search"), { query = it }, Modifier.focusRequester(search), initial = query) }
                val end = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp + LocalBottomBarSpace.current)
                when (val f = found) {
                    null -> LazyColumn(Modifier.fillMaxSize(), contentPadding = end, verticalArrangement = Arrangement.spacedBy(if (nothing) 2.dp else 10.dp)) {
                        if (locate != null && places.none { it.here }) item("locate") {
                            M3LabelButton(tx("weather_use_position"), locate.start, kind = M3ButtonKind.Tonal, icon = Icons.Rounded.MyLocation, loading = locate.busy, expand = true)
                        }
                        items(places, key = { it.id }) { p -> PlaceCard(p, states[p.id] ?: PlaceState(), p.id == selected, Modifier.animateItem()) { open(p) } }
                        if (places.isEmpty()) item("empty") { M3EmptyState(Icons.Rounded.Place, tx("weather_no_place")) }
                    }
                    Found.Busy -> M3Loader(Modifier.fillMaxWidth().padding(top = 48.dp))
                    is Found.Failed -> M3EmptyState(Icons.Rounded.SearchOff, errorText(f.error))
                    is Found.Towns -> if (f.list.isEmpty()) M3EmptyState(Icons.Rounded.SearchOff, tx("weather_not_found")) else LazyColumn(Modifier.fillMaxSize(), contentPadding = end, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(f.list, key = { it.id }) { p ->
                            M3PressCard(radius = 20.dp, onClick = {
                                if (places.none { it.id == p.id }) repo.add(p)
                                open(p)
                            }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                                        Text((p.areas.take(2) + p.country).filter { it.isNotEmpty() && it != p.name }.distinct().joinToString(", "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (places.none { it.id == p.id }) Icon(Icons.Rounded.Add, contentDescription = tx("weather_add"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
    if (sorting) PickSortSheet(
        tx("weather_edit_places"),
        places.map { PickItem(it.id, placeName(it), icon = if (it.here) Icons.Rounded.MyLocation else Icons.Rounded.Place) },
        places.map { it.id },
        onSave = {
            repo.arrange(it.selected)
            sorting = false
        },
        onDismiss = { sorting = false },
        note = tx("weather_edit_places_note"),
    )
}

@Composable
private fun PlaceCard(place: Place, state: PlaceState, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val units = rememberUnits()
    val now = minuteNow()
    val hour = remember(state.forecast, now) { state.forecast?.now(now) }
    val today = remember(state.forecast, now) { state.forecast?.today(now) }
    val ink = if (selected) scheme.onPrimaryContainer else scheme.onSurface
    val soft = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    val nothing = isNothing()
    M3PressCard(modifier, color = if (selected) scheme.primaryContainer else scheme.surfaceContainer, radius = if (nothing) 12.dp else 24.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (nothing && hour != null) WeatherIcon(hour.code, hour.day, size = 24.dp, described = false)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(placeName(place), Modifier.weight(1f, fill = false), style = type.titleLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (place.here) Icon(Icons.Rounded.MyLocation, contentDescription = tx("weather_here"), Modifier.size(16.dp), tint = soft)
                }
                Text(
                    listOfNotNull(state.forecast?.local(now)?.let(units::time), hour?.let { skyName(it.code, it.day) } ?: state.error?.let { errorText(it) }).joinToString("  ·  "),
                    style = type.bodyMedium, color = soft,
                )
            }
            if (hour != null) {
                if (!nothing) WeatherIcon(hour.code, hour.day, size = 36.dp, described = false)
                Column(horizontalAlignment = Alignment.End) {
                    Text(units.temp(hour.temp), style = if (nothing) type.displaySmall else type.headlineLarge, color = ink, maxLines = 1, softWrap = false)
                    if (today != null) Text("${units.temp(today.max)} / ${units.temp(today.min)}", style = type.bodySmall, color = soft, maxLines = 1, softWrap = false)
                }
            } else if (state.loading) {
                M3Loader(size = 32.dp, shrink = true)
            }
        }
    }
}
