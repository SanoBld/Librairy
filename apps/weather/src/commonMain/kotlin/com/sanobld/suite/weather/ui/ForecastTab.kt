package com.sanobld.suite.weather.ui

import com.sanobld.suite.ui.navigation.SettingsButton
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.AppVisibility
import com.sanobld.suite.core.launchSafely
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.M3ButtonKind
import com.sanobld.suite.ui.components.M3ErrorState
import com.sanobld.suite.ui.components.M3FilterGroup
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3LoadingIndicator
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.components.M3Refresh
import com.sanobld.suite.ui.components.SkeletonBlock
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.theme.AppTooltip
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalPageActive
import com.sanobld.suite.ui.theme.M3Switcher
import com.sanobld.suite.weather.Located
import com.sanobld.suite.weather.Weather
import com.sanobld.suite.weather.data.Forecast
import com.sanobld.suite.weather.data.Hour
import com.sanobld.suite.weather.data.Place
import com.sanobld.suite.weather.data.PlaceState
import com.sanobld.suite.weather.data.Units
import com.sanobld.suite.weather.data.WeatherError
import com.sanobld.suite.weather.data.WeatherPrefs
import com.sanobld.suite.weather.data.skyName
import com.sanobld.suite.weather.map.placeName
import com.sanobld.suite.weather.quietPosition
import com.sanobld.suite.weather.rememberLocator
import com.sanobld.suite.weather.rememberUnits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

internal const val TAB_MAP = 1
internal const val TAB_PLACES = 2

/** Now, read again every minute while the app is shown. */
@Composable
internal fun minuteNow(vararg also: Any?): Long {
    val tick by SuiteContainer.instance.state.minuteTick.collectAsState()
    val visible by AppVisibility.visible.collectAsState()
    return remember(tick, visible, *also) { Weather.repository.now() }
}

@Composable
fun ForecastTab() {
    val repo = Weather.repository
    val places by repo.places.collectAsState()
    if (places.isEmpty()) {
        TabPage(tx("weather_app")) { Welcome() }
        return
    }
    val selected by repo.selected.collectAsState()
    val states by repo.states.collectAsState()
    val scope = rememberCoroutineScope()
    val at = places.indexOfFirst { it.id == selected }.coerceAtLeast(0)
    val place = places[at]
    val pager = rememberPagerState(at) { places.size }
    // The place chosen in the list moves the pages, and a swipe chooses the place
    // While the list moves them, the pages on the way are not a choice
    var led by remember { mutableStateOf(false) }
    LaunchedEffect(at, places.size) {
        led = true
        try {
            if (pager.currentPage != at) pager.animateScrollToPage(at)
        } catch (_: CancellationException) {
            // Another place was chosen: that one leads now. Otherwise a finger stopped the pages, and it chooses.
            currentCoroutineContext().ensureActive()
        }
        led = false
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { page -> if (!led) repo.places.value.getOrNull(page)?.let { if (it.id != repo.selected.value) repo.select(it.id) } }
    }
    val state = states[place.id]
    val refresh: @Composable () -> Unit = {
        AppTooltip(tx("weather_refresh")) {
            IconButton(enabled = state?.loading != true, onClick = { scope.launch { update(place, asked = true) } }) {
                if (state?.loading == true) M3LoadingIndicator(size = 28.dp, color = MaterialTheme.colorScheme.primary)
                else Icon(Icons.Rounded.Refresh, contentDescription = tx("weather_refresh"))
            }
        }
    }
    val pages: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize()) {
            if (places.size > 1) {
                if (currentNav().wideLayout) M3FilterGroup(places, place, { repo.select(it.id) }, { placeName(it) }, Modifier.padding(vertical = 4.dp))
                else PageDots(places.size, pager.currentPage)
            }
            HorizontalPager(pager, Modifier.weight(1f), key = { places.getOrNull(it)?.id ?: it }) { page ->
                places.getOrNull(page)?.let { PlacePage(it, states[it.id] ?: PlaceState(), shown = page == pager.currentPage) }
            }
        }
    }
    if (isNothing()) WeatherSurface {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            NothingHeader(place, refresh)
            Box(Modifier.weight(1f).fillMaxWidth()) { pages() }
        }
    } else TabPage(placeName(place), actions = { refresh() }) { pages() }
}

/** The places on one side, the name of this one in the middle, as in Nothing Weather. */
@Composable
private fun NothingHeader(place: Place, refresh: @Composable () -> Unit) {
    val nav = currentNav()
    Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 4.dp)) {
        if (!nav.wideLayout) AppTooltip(tx("weather_tab_places"), Modifier.align(Alignment.CenterStart)) {
            IconButton(onClick = { nav.selectTab(TAB_PLACES) }) { Icon(Icons.Rounded.Menu, contentDescription = tx("weather_tab_places")) }
        }
        Row(Modifier.align(Alignment.Center).padding(horizontal = 100.dp).semantics { heading() }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (place.here) Icon(Icons.Rounded.NearMe, contentDescription = null, Modifier.size(16.dp))
            Text(placeName(place), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.align(Alignment.CenterEnd)) {
            refresh()
            SettingsButton()
        }
    }
}

@Composable
private fun PageDots(count: Int, at: Int) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        for (i in 0 until count) Spacer(Modifier.size(6.dp).background(if (i == at) scheme.primary else scheme.outlineVariant, CircleShape))
    }
}

/** The position of the device is read again before its weather. Nothing is asked: without the permission the last one stays. */
private suspend fun update(place: Place, asked: Boolean) {
    val repo = Weather.repository
    if (place.here && asked) quietPosition()?.let { new ->
        // The same town: keep the forecast. The coordinates of a phone on a table move all the time.
        if (kotlin.math.abs(new.lat - place.lat) > 0.02 || kotlin.math.abs(new.lon - place.lon) > 0.02) repo.add(new.copy(name = new.name.ifEmpty { place.name }))
    }
    repo.refresh(place.id, asked)
}

@Composable
private fun Welcome() {
    val nav = currentNav()
    val locate = rememberLocate()
    EmptyState(Icons.Rounded.WbSunny, tx("weather_welcome"), tx("weather_welcome_s"), Modifier.verticalScroll(rememberScrollState())) {
        M3LabelButton(tx("weather_search"), { nav.selectTab(TAB_PLACES) }, icon = Icons.Rounded.Search)
        if (locate != null) M3LabelButton(tx("weather_use_position"), locate.start, kind = M3ButtonKind.Tonal, icon = Icons.Rounded.MyLocation, loading = locate.busy)
    }
}

internal class LocateAction(val busy: Boolean, val start: () -> Unit)

/** Adds the position of the device to the places. Null where the system has none. */
@Composable
internal fun rememberLocate(onAdded: () -> Unit = {}): LocateAction? {
    var busy by remember { mutableStateOf(false) }
    val start = rememberLocator { r ->
        busy = false
        when (r) {
            is Located.Found -> {
                Weather.repository.add(r.place)
                onAdded()
            }
            Located.Denied -> M3Overlay.toast(tx("weather_position_denied"))
            Located.Failed -> M3Overlay.toast(tx("weather_position_failed"))
        }
    } ?: return null
    return LocateAction(busy) {
        busy = true
        start()
    }
}

@Composable
private fun PlacePage(place: Place, state: PlaceState, shown: Boolean) {
    val repo = Weather.repository
    val scope = rememberCoroutineScope()
    val active = shown && LocalPageActive.current
    LaunchedEffect(place.id) { repo.loadSaved(place.id) }
    // The repository decides when it is time: here, only "still looking at it"
    LaunchedEffect(place, active) {
        while (active) {
            AppVisibility.awaitVisible()
            repo.refresh(place.id)
            delay(60_000)
        }
    }
    val forecast = state.forecast
    val now = minuteNow(state)
    val hour = remember(forecast, now) { forecast?.now(now) }
    if (forecast == null || hour == null) {
        // Nothing yet, or a saved forecast that is over
        if (state.error != null && !state.loading) M3ErrorState(errorText(state.error), onRetry = { scope.launchSafely { update(place, asked = true) } })
        else Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SkeletonBlock(height = 300.dp, radius = 32.dp)
            SkeletonBlock(height = 160.dp, radius = 28.dp)
            SkeletonBlock(height = 220.dp, radius = 28.dp)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = maxWidth
        if (room >= 860.dp) {
            // Wide window: the sky stays in sight, the details scroll next to it
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.width((room * 0.36f).coerceIn(320.dp, 440.dp)).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Hero(place, forecast, hour, now, Modifier.heightIn(min = 420.dp))
                    Notices(place, forecast, state, now)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Blocks(place, forecast, hour, now, if (room >= 1200.dp) 3 else 2)
                    if (isNothing()) NothingSource()
                }
            }
        } else M3Refresh(onRefresh = { update(place, asked = true) }) {
            val nothing = isNothing()
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = if (nothing) 12.dp else 16.dp).padding(bottom = 24.dp + LocalBottomBarSpace.current),
                verticalArrangement = Arrangement.spacedBy(if (nothing) 4.dp else 12.dp),
            ) {
                Hero(place, forecast, hour, now, Modifier.heightIn(min = 300.dp))
                Notices(place, forecast, state, now)
                Blocks(place, forecast, hour, now, if (room >= 600.dp) 3 else 2)
                if (nothing) NothingSource()
            }
        }
    }
}

internal fun errorText(e: WeatherError): String = tx(
    when (e) {
        WeatherError.Quota -> "weather_error_quota"
        WeatherError.Offline -> "weather_error_offline"
        WeatherError.Service -> "weather_error_service"
    },
)

/** The sky, the temperature and the words of now. */
@Composable
private fun Hero(place: Place, forecast: Forecast, hour: Hour, now: Long, modifier: Modifier) {
    val units = rememberUnits()
    val scheme = MaterialTheme.colorScheme
    val today = remember(forecast, now) { forecast.today(now) }
    if (isNothing()) {
        val temp = units.temp(hour.temp)
        val feels = hour.feels?.let { tx("weather_feels", mapOf("t" to units.temp(it))) }.orEmpty()
        NothingHero(temp, if (units.temp == "f") "F" else "C", hour.code, hour.day, hour.wind ?: 0.0, today, hour, units, feels, modifier)
    } else {
        Box(modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(scheme.primaryContainer)) {
            SkyScene(hour.code, hour.day, hour.wind ?: 0.0, Modifier.matchParentSize())
            Column(Modifier.align(Alignment.BottomStart).padding(24.dp)) { HeroWords(place, hour, today, units, scheme.onPrimaryContainer, scheme.onPrimaryContainer, 104) }
        }
    }
}

@Composable
private fun HeroWords(place: Place, hour: Hour, today: com.sanobld.suite.weather.data.Day?, units: Units, ink: Color, soft: Color, size: Int) {
    val type = MaterialTheme.typography
    val area = listOf(place.region, place.country).filter { it.isNotEmpty() && it != place.name }.distinct().joinToString(", ")
    // A number that changes comes with the motion of the design, not at once
    M3Switcher(units.temp(hour.temp), label = "temperature") {
        Text(it, style = type.displayLarge.copy(fontSize = size.sp, lineHeight = (size * 1.05f).sp), color = ink, maxLines = 1, softWrap = false)
    }
    Text(skyName(hour.code, hour.day), style = type.headlineSmall, color = ink)
    Spacer(Modifier.height(4.dp))
    val feels = hour.feels?.let { tx("weather_feels", mapOf("t" to units.temp(it))) }
    val range = today?.let { tx("weather_high_low", mapOf("max" to units.temp(maxOf(it.max, hour.temp)), "min" to units.temp(minOf(it.min, hour.temp)))) }
    Text(listOfNotNull(feels, range).joinToString("  ·  "), style = type.bodyLarge, color = soft)
    if (area.isNotEmpty()) Text(area, style = type.bodyMedium, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** What matters before the details: warnings, rain to come, and how old the data is when an update failed. */
@Composable
private fun Notices(place: Place, forecast: Forecast, state: PlaceState, now: Long) {
    val scheme = MaterialTheme.colorScheme
    val units = rememberUnits()
    for (a in forecast.alerts(now).take(4)) AlertCard(place, forecast, a)
    val rain = remember(forecast, now) { forecast.rainSoon(now) }
    if (rain.isNotEmpty()) RainSoonCard(rain, units)
    val minutes = ((now - forecast.saved.at) / 60_000).coerceAtLeast(0)
    val age = when {
        minutes < 1 -> tx("weather_updated_now")
        minutes < 60 -> tx("weather_updated_min", mapOf("n" to minutes.toString()))
        minutes < 24 * 60 -> tx("weather_updated_hours", mapOf("n" to (minutes / 60).toString()))
        else -> tx("weather_updated_days", mapOf("n" to (minutes / 1440).toString()))
    }
    if (state.error != null) {
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(scheme.secondaryContainer).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.CloudOff, null, tint = scheme.onSecondaryContainer)
            Column {
                Text(errorText(state.error), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = scheme.onSecondaryContainer)
                Text(age, style = MaterialTheme.typography.bodySmall, color = scheme.onSecondaryContainer)
            }
        }
    } else {
        Text(age, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

/** The blocks the person kept, in their order. Small ones share a row; a lone one takes it whole. */
@Composable
private fun Blocks(place: Place, forecast: Forecast, hour: Hour, now: Long, columns: Int) {
    val order by SuiteContainer.instance.settings.collectAsState(WeatherPrefs.blocks)
    val data = BlockData(place, forecast, hour, now, rememberUnits())
    val nothing = isNothing()
    val row = mutableListOf<String>()

    @Composable
    fun flush() {
        for (part in row.chunked(columns)) {
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(if (nothing) 4.dp else 12.dp)) {
                for (id in part) Box(Modifier.weight(1f).fillMaxHeight()) { SmallBlock(id, data) }
                if (nothing) repeat(columns - part.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        row.clear()
    }
    for (id in order) {
        when (id) {
            in WideBlocks -> {
                flush()
                WideBlock(id, data)
            }
            in SmallBlocks -> if (hasBlock(id, data)) row += id
        }
    }
    flush()
}

/** All a block reads. */
internal class BlockData(val place: Place, val forecast: Forecast, val hour: Hour, val now: Long, val units: Units)
