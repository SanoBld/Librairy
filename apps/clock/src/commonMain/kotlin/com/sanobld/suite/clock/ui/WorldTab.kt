package com.sanobld.suite.clock.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.clock.ClockEngine
import com.sanobld.suite.clock.ClockPrefs
import com.sanobld.suite.clock.ClockTime
import com.sanobld.suite.clock.model.Alarm
import com.sanobld.suite.clock.model.Bedtime
import com.sanobld.suite.clock.model.CityBook
import com.sanobld.suite.clock.model.SavedCity
import com.sanobld.suite.clock.model.localDate
import com.sanobld.suite.clock.model.nextAlarm
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.TabPage
import com.sanobld.suite.ui.navigation.LocalBottomBarSpace
import com.sanobld.suite.ui.navigation.currentNav
import com.sanobld.suite.ui.theme.AppTooltip
import com.sanobld.suite.ui.theme.m3Clickable
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** The city list, once it is read. */
@Composable
fun useCityBook(): CityBook? {
    val book by produceState(CityBook.now) { value = CityBook.get() }
    return book
}

@Composable
fun WorldTab() {
    FollowTabRequests()
    val nav = currentNav()
    TabPage(
        tx("clock_tab_world"),
        actions = {
            AppTooltip(tx("clock_night")) {
                IconButton({ nav.push("night") { NightPage(it) } }) { Icon(Icons.Rounded.Bedtime, tx("clock_night")) }
            }
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= 760.dp) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(24.dp), contentAlignment = Alignment.TopCenter) { MainClock(Modifier.widthIn(max = 460.dp)) }
                    CityList(Modifier.weight(1f), header = null)
                }
            } else {
                CityList(Modifier.fillMaxWidth()) { MainClock(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp)) }
            }
            ClockFab(Icons.Rounded.Add, tx("clock_add_city")) { nav.push("cities") { CityPage(it) { c -> ClockEngine.addCity(SavedCity(c.id, c.zone)) } } }
        }
    }
}

/** The time here, big. */
@Composable
private fun MainClock(modifier: Modifier) {
    val settings = SuiteContainer.instance.settings
    val face by settings.collectAsState(ClockPrefs.face)
    val seconds by settings.collectAsState(ClockPrefs.seconds)
    val data by ClockEngine.data.collectAsState()
    val now by rememberNow(if (seconds) 1000 else 60_000)
    val zone = ClockTime.zone()
    val t = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone)
    val s = MaterialTheme.colorScheme
    Column(
        modifier.semantics(mergeDescendants = true) { }.m3Clickable({ settings.put(ClockPrefs.face, if (face == "analog") "digital" else "analog") }, shape = MaterialTheme.shapes.extraLarge)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AnimatedContent(face, transitionSpec = { faceChange() }, contentAlignment = Alignment.Center, label = "face") { f ->
            if (f == "analog") AnalogClock(now, zone, seconds, Modifier.widthIn(max = 300.dp).fillMaxWidth().padding(8.dp))
            else DigitalFace(t.hour, t.minute, if (seconds) t.second else -1)
        }
        Text(dateText(t.date), style = MaterialTheme.typography.titleMedium, color = s.onSurfaceVariant)
        val next = data.nextAlarm()
        if (next != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Alarm, tx("clock_alarm"), Modifier.size(18.dp), tint = s.primary)
            Text(whenText(next.ringsAt, now), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
        }
    }
}

/** "07:00", or "Ven 07:00" when it is not within a day. */
internal fun whenText(at: Long, now: Long): String {
    val zone = ClockTime.zone()
    return (if (at - now > 86_400_000) dateText(localDate(at, zone), short = true) + " " else "") + timeText(at, zone)
}

private fun faceChange() = (fadeIn(tween(260)) + scaleIn(tween(300), 0.92f)) togetherWith (fadeOut(tween(140)) + scaleOut(tween(200), 0.96f))

/** Material You: one line. Nothing: the hours above the minutes, as on its widgets. */
@Composable
private fun DigitalFace(hour: Int, minute: Int, second: Int) {
    val s = MaterialTheme.colorScheme
    val h24 = use24()
    val base = MaterialTheme.typography.displayLarge
    val text = digits(hour, minute, h24)
    if (nothing) {
        val big = base.copy(fontSize = 148.sp, lineHeight = 132.sp)
        Box(Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            if (second >= 0) SecondDots(second)
            val size = if (second >= 0) 80.sp else 120.sp
            // A line lower than the font cuts its dots off: full lines, drawn closer together
            val closer = with(LocalDensity.current) { size.toDp() } * -0.22f
            Column(Modifier.clearAndSetSemantics { this.text = AnnotatedString(timeText(hour, minute, h24)) }, Arrangement.spacedBy(closer), Alignment.CenterHorizontally) {
                val style = big.copy(fontSize = size, lineHeight = size * 1.15f)
                ClockDigits(text.substringBefore(':').padStart(2, if (h24) '0' else ' '), style)
                ClockDigits(text.substringAfter(':'), style)
                if (!h24) Text(halfDay(hour), style = MaterialTheme.typography.labelLarge, color = s.onSurfaceVariant)
            }
        }
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ClockDigits(text + if (second >= 0) ":" + second.toString().padStart(2, '0') else "", base.copy(fontSize = 104.sp, lineHeight = 112.sp), color = s.primary, fit = true)
            if (!h24) Text(halfDay(hour), style = MaterialTheme.typography.titleLarge, color = s.primary)
        }
    }
}

@Composable
private fun SecondDots(second: Int) = TimeRing((second + 1) / 60f, true, Modifier.fillMaxSize()) { }

// ── Cities ───────────────────────────────────────────────────────────────────

/** Name and time zone of a card, for a saved city or for home. */
private class Place(val key: String, val name: String, val country: String, val zone: TimeZone, val home: Boolean)

@Composable
private fun CityList(modifier: Modifier, header: (@Composable () -> Unit)?) {
    val settings = SuiteContainer.instance.settings
    val data by ClockEngine.data.collectAsState()
    val book = useCityBook()
    val language by LocaleManager.code.collectAsState()
    val showHome by settings.collectAsState(ClockPrefs.homeClock)
    val homeCity by settings.collectAsState(ClockPrefs.homeCity)
    val homeZone by settings.collectAsState(ClockPrefs.homeZone)
    val now by rememberNow(60_000)
    /** Minutes added to every city by the slider, to plan a call. */
    var ahead by rememberSaveable { mutableIntStateOf(0) }
    val here = ClockTime.zone()

    // While a card is dragged the list on screen is ahead of the saved one
    var order by remember { mutableStateOf<List<SavedCity>?>(null) }
    val cities = order ?: data.cities
    fun place(id: String, zone: String, home: Boolean): Place? {
        val c = book?.city(id) ?: if (home) book?.ofZone(zone) else null
        val tz = runCatching { TimeZone.of(c?.zone ?: zone) }.getOrNull() ?: return null
        return Place(if (home) "home" else id, c?.let { book?.name(it, language) } ?: zone.substringAfterLast('/').replace('_', ' '), c?.let { book?.country(it, language) }.orEmpty(), tz, home)
    }
    val (hId, hZone) = if ('|' in homeCity) homeCity.substringBefore('|') to homeCity.substringAfter('|') else "" to homeZone
    val home = if (showHome && hZone.isNotEmpty()) place(hId, hZone, true)?.takeIf { offsetMinutes(now, it.zone) != offsetMinutes(now, here) } else null
    val list = rememberLazyListState()
    val drag = remember { DragState(list) }
    drag.onMove = { from, to -> order = (order ?: ClockEngine.data.value.cities).toMutableList().apply { val f = indexOfFirst { it.id == from }; val t = indexOfFirst { it.id == to }; if (f >= 0 && t >= 0) add(t, removeAt(f)) } }
    drag.onDone = { order?.let { ClockEngine.setCities(it) }; order = null }

    LazyColumn(modifier, list, contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, LocalBottomBarSpace.current + 116.dp), verticalArrangement = Arrangement.spacedBy(if (nothing) 4.dp else 8.dp)) {
        if (header != null) item(key = "clock") { header() }
        if (home != null) item(key = "home") { CityCard(home, now, ahead, here, Modifier.animateItem()) }
        items(cities, key = { it.id }) { c ->
            val p = remember(c, book, language) { place(c.id, c.zone, false) }
            val moving = drag.key == c.id
            Box((if (moving) Modifier.zIndex(1f).graphicsLayer { translationY = drag.offset } else Modifier.animateItem()).fillMaxWidth()) {
                if (p != null) Dismissible({
                    val before = ClockEngine.data.value.cities
                    ClockEngine.removeCity(c.id)
                    undo(tx("clock_city_removed", mapOf("city" to p.name))) { ClockEngine.setCities(before) }
                }) {
                    CityCard(
                        p, now, ahead, here,
                        Modifier.semantics {
                            customActions = listOf(
                                CustomAccessibilityAction(tx("clock_move_up")) { move(c.id, -1) },
                                CustomAccessibilityAction(tx("clock_move_down")) { move(c.id, 1) },
                                CustomAccessibilityAction(tx("clock_delete")) { ClockEngine.removeCity(c.id); true },
                            )
                        },
                        handle = if (cities.size < 2) null else Modifier.pointerInput(c.id) {
                            detectDragGestures({ drag.start(c.id) }, { drag.end() }, { drag.end() }) { change, d -> change.consume(); drag.by(d.y) }
                        },
                    )
                }
            }
        }
        if (cities.isEmpty()) item(key = "none") {
            Text(tx("clock_no_city"), Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (cities.isNotEmpty() || home != null) item(key = "ahead") { AheadSlider(ahead, now, here) { ahead = it } }
    }
}

private fun move(id: String, by: Int): Boolean {
    val list = ClockEngine.data.value.cities.toMutableList()
    val from = list.indexOfFirst { it.id == id }
    val to = from + by
    if (from < 0 || to !in list.indices) return false
    list.add(to, list.removeAt(from))
    ClockEngine.setCities(list)
    return true
}

/** Moves the other cities out of the way of the card under the finger. */
private class DragState(private val list: LazyListState) {
    var key by mutableStateOf<String?>(null)
    var offset by mutableFloatStateOf(0f)
    var onMove: (String, String) -> Unit = { _, _ -> }
    var onDone: () -> Unit = {}

    fun start(id: String) {
        key = id
        offset = 0f
    }

    fun by(dy: Float) {
        val id = key ?: return
        offset += dy
        val items = list.layoutInfo.visibleItemsInfo
        val me = items.firstOrNull { it.key == id } ?: return
        val middle = me.offset + offset + me.size / 2f
        val other = items.firstOrNull { it.key != id && it.key !in FIXED && middle > it.offset && middle < it.offset + it.size } ?: return
        // Only once past its middle, or the two would swap back and forth
        if (other.offset > me.offset && middle < other.offset + other.size / 2f) return
        if (other.offset < me.offset && middle > other.offset + other.size / 2f) return
        onMove(id, other.key as String)
        offset -= other.offset - me.offset
    }

    fun end() {
        key = null
        offset = 0f
        onDone()
    }

    private companion object {
        val FIXED = setOf<Any>("clock", "home", "ahead", "none")
    }
}

@Composable
internal fun Dismissible(onGone: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    val s = MaterialTheme.colorScheme
    // The list saves this state under the item's key: without this, Undo would bring the card back still swiped away
    LaunchedEffect(Unit) { state.snapTo(SwipeToDismissBoxValue.Settled) }
    SwipeToDismissBox(
        state,
        backgroundContent = {
            // Nothing behind a card at rest: its red would show around the rounded corners
            if (state.dismissDirection != SwipeToDismissBoxValue.Settled) Box(Modifier.fillMaxSize().clip(MaterialTheme.shapes.large).background(s.errorContainer).padding(horizontal = 24.dp)) {
                val start = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                Icon(Icons.Rounded.Delete, null, Modifier.align(if (start) Alignment.CenterStart else Alignment.CenterEnd), tint = s.onErrorContainer)
            }
        },
        onDismiss = { onGone() },
    ) { content() }
}

@Composable
private fun CityCard(p: Place, now: Long, ahead: Int, here: TimeZone, modifier: Modifier = Modifier, handle: Modifier? = null) {
    val s = MaterialTheme.colorScheme
    val at = now + ahead * 60_000L
    val t = Instant.fromEpochMilliseconds(at).toLocalDateTime(p.zone)
    val away = t.date.toEpochDays() - localDate(at, here).toEpochDays()
    val day = when {
        away < 0 -> tx("clock_yesterday")
        away > 0 -> tx("clock_tomorrow")
        else -> tx("clock_today")
    }
    val difference = offsetMinutes(at, p.zone) - offsetMinutes(at, here)
    Row(
        modifier.fillMaxWidth().clip(if (nothing) RoundedCornerShape(16.dp) else MaterialTheme.shapes.large).background(if (p.home && !nothing) s.secondaryContainer else s.surfaceContainer).padding(start = 18.dp, top = 14.dp, end = if (handle == null) 18.dp else 6.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val night = t.hour < 6 || t.hour >= 20
        Icon(if (p.home) Icons.Rounded.Home else if (night) Icons.Rounded.DarkMode else Icons.Rounded.LightMode, null, Modifier.size(20.dp), tint = s.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(day, differenceText(difference)).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = s.onSurfaceVariant, maxLines = 2)
        }
        val base = MaterialTheme.typography.headlineLarge
        TimeLabel(t.hour, t.minute, if (nothing) MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp, lineHeight = 40.sp) else base)
        if (handle != null) Box(handle.size(44.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.DragIndicator, tx("clock_reorder"), tint = s.onSurfaceVariant) }
    }
}

/** Moves every clock of the list together: "when it is 18:00 here, what time is it there?" */
@Composable
private fun AheadSlider(value: Int, now: Long, here: TimeZone, onChange: (Int) -> Unit) {
    val s = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (value == 0) tx("clock_ahead") else tx("clock_ahead_at", mapOf("time" to timeText(now + value * 60_000L, here), "gap" to differenceText(value))),
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant,
            )
            if (value != 0) IconButton({ onChange(0) }) { Icon(Icons.Rounded.Restore, tx("clock_ahead_reset")) }
        }
        Slider(
            value / 30f, { onChange(it.roundToInt() * 30) }, Modifier.semantics { contentDescription = tx("clock_ahead") },
            valueRange = -24f..24f,
        )
    }
}
