package com.sanobld.suite.weather.data

import com.sanobld.suite.core.AppJson
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.data.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/** Why the last update failed. The saved forecast stays on screen. */
enum class WeatherError { Quota, Offline, Service }

/** What a screen shows of a place. */
data class PlaceState(val forecast: Forecast? = null, val loading: Boolean = false, val error: WeatherError? = null)

/**
 * The saved places and their weather.
 *
 * The free service counts its calls by internet address, shared on mobile networks. So: one update an hour at
 * most without being asked, every answer kept on the device, and after a refusal no new call until the quota is back.
 */
class WeatherRepository(
    private val settings: SettingsStore,
    private val source: WeatherSource,
    directory: String,
    private val clock: () -> Long,
) {
    private val folder: Path = directory.toPath() / "weather"
    private val files = FileSystem.SYSTEM

    private val _places = MutableStateFlow(readPlaces())
    val places: StateFlow<List<Place>> = _places

    private val _states = MutableStateFlow<Map<String, PlaceState>>(emptyMap())
    val states: StateFlow<Map<String, PlaceState>> = _states

    private val _selected = MutableStateFlow(settings.get(WeatherPrefs.selected))
    /** Id of the place on screen. */
    val selected: StateFlow<String> = _selected

    private val locks = mutableMapOf<String, Mutex>()
    private var pausedUntil = 0L
    private val failedAt = mutableMapOf<String, Long>()

    fun now(): Long = clock()

    // ── Places ──

    private fun readPlaces(): List<Place> = runCatching {
        AppJson.decodeFromString(ListSerializer(Place.serializer()), settings.get(WeatherPrefs.places))
    }.getOrDefault(emptyList())

    private fun savePlaces(list: List<Place>) {
        _places.value = list
        settings.put(WeatherPrefs.places, AppJson.encodeToString(ListSerializer(Place.serializer()), list))
    }

    fun select(id: String) {
        _selected.value = id
        settings.put(WeatherPrefs.selected, id)
    }

    /** Adds [place] at the end, or replaces the one with the same id. The position of the device goes first. */
    fun add(place: Place) {
        val list = _places.value
        val old = list.indexOfFirst { it.id == place.id }
        if (old >= 0 && (list[old].lat != place.lat || list[old].lon != place.lon)) forget(place.id)
        savePlaces(
            when {
                old >= 0 -> list.toMutableList().also { it[old] = place }
                place.here -> listOf(place) + list
                else -> list + place
            },
        )
        select(place.id)
    }

    /** Keeps the places of [ids], in this order. */
    fun arrange(ids: List<String>) {
        val list = _places.value
        for (p in list) if (p.id !in ids) forget(p.id)
        val kept = ids.mapNotNull { id -> list.firstOrNull { it.id == id } }
        savePlaces(kept)
        if (_selected.value !in ids) select(kept.firstOrNull()?.id.orEmpty())
    }

    private fun forget(id: String) {
        _states.update { it - id }
        failedAt.remove(id)
        runCatching { files.delete(file(id)) }
    }

    suspend fun search(name: String): List<Place> = withContext(IoDispatcher) { source.search(name.trim(), LocaleManager.code.value) }

    // ── Weather ──

    private fun file(id: String) = folder / (id.filter { it.isLetterOrDigit() } + ".json")

    private fun set(id: String, change: (PlaceState) -> PlaceState) = _states.update { it + (id to change(it[id] ?: PlaceState())) }

    /** Reads what the device kept. Quick, and needs no network. */
    suspend fun loadSaved(id: String) {
        if (_states.value[id]?.forecast != null) return
        val saved = withContext(IoDispatcher) {
            runCatching { AppJson.decodeFromString<SavedWeather>(files.read(file(id)) { readUtf8() }) }.getOrNull()?.let(::Forecast)
        } ?: return
        set(id) { if (it.forecast == null) it.copy(forecast = saved) else it }
    }

    /** Updates a place when it is time to. [asked]: the person pulled or pressed the button. */
    suspend fun refresh(id: String, asked: Boolean = false) = locks.getOrPut(id) { Mutex() }.withLock {
        val place = _places.value.firstOrNull { it.id == id } ?: return@withLock
        loadSaved(id)
        val now = clock()
        val old = _states.value[id]?.forecast?.saved
        val age = now - (old?.at ?: 0)
        // A clock put back gives a negative age: update too
        if (old != null && age in 0 until (if (asked) ASKED_MS else AUTO_MS)) return@withLock
        if (now < pausedUntil) {
            set(id) { it.copy(error = WeatherError.Quota) }
            return@withLock
        }
        if (!asked && now - (failedAt[id] ?: 0) in 0 until RETRY_MS) return@withLock
        set(id) { it.copy(loading = true) }
        try {
            val next = withContext(IoDispatcher) { fetch(place, old, now) }
            withContext(IoDispatcher) { save(id, next.saved) }
            failedAt.remove(id)
            set(id) { PlaceState(next) }
        } catch (e: CancellationException) {
            set(id) { it.copy(loading = false) }
            throw e
        } catch (e: Exception) {
            failedAt[id] = now
            if (e is QuotaException) pausedUntil = quotaEnd(e.reason, now)
            val error = when (e) {
                is QuotaException -> WeatherError.Quota
                is ServiceException, is kotlinx.serialization.SerializationException, is IllegalArgumentException -> WeatherError.Service
                else -> WeatherError.Offline
            }
            set(id) { it.copy(loading = false, error = error) }
        }
    }

    /** The forecast is needed; the air and the warnings are extras that must not hide it when they fail. */
    private suspend fun fetch(place: Place, old: SavedWeather?, now: Long): Forecast = coroutineScope {
        val forecast = async { source.forecast(place) }
        val air = async { extra { source.air(place) } }
        val alerts = async { extra { source.alerts(place.withAreas(), now / 1000) } }
        val main = forecast.await()
        val a = air.await()
        val w = alerts.await()
        Forecast(
            SavedWeather(
                at = now, forecast = main,
                airAt = if (a != null) now else old?.airAt ?: 0, air = a ?: old?.air?.takeIf { now - old.airAt < DAY_MS },
                alertsAt = if (w != null) now else old?.alertsAt ?: 0, alerts = w ?: old?.alerts.orEmpty(),
            ),
        )
    }

    private suspend fun <T> extra(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Warnings name the areas in the language of the country: ask them once and keep them. */
    private suspend fun Place.withAreas(): Place {
        if (here || countryCode !in MeteoAlarmFeeds) return this
        val language = areaLanguage(countryCode)
        if (language == areasIn) return this
        val full = copy(areas = (areas + source.areas(id, language)).distinct(), areasIn = language)
        savePlaces(_places.value.map { if (it.id == id) full else it })
        return full
    }

    /** Reads the full text of a warning and keeps it. */
    suspend fun openAlert(id: String, alert: WeatherAlert): WeatherAlert {
        if (alert.text.isNotEmpty() || alert.detail.isEmpty()) return alert
        val country = _places.value.firstOrNull { it.id == id }?.countryCode.orEmpty()
        return withContext(IoDispatcher) { source.alertText(alert, LocaleManager.code.value, areaLanguage(country)) }
    }

    private fun save(id: String, saved: SavedWeather) {
        runCatching {
            files.createDirectories(folder)
            // Written next to it, then moved: a stopped app never leaves half a file
            val tmp = folder / "$id.tmp"
            files.write(tmp) { writeUtf8(AppJson.encodeToString(SavedWeather.serializer(), saved)) }
            files.atomicMove(tmp, file(id))
        }
    }

    suspend fun radar(): List<RadarFrame> = withContext(IoDispatcher) { source.radar() }

    suspend fun tile(url: String): ByteArray? = withContext(IoDispatcher) { source.tile(url) }

    companion object {
        const val AUTO_MS = 60 * 60_000L
        const val ASKED_MS = 60_000L
        const val RETRY_MS = 5 * 60_000L
        private const val DAY_MS = 24 * 60 * 60_000L

        /** When to try again after a refusal. The counters of the service restart each minute, hour or day (UTC). */
        fun quotaEnd(reason: String, now: Long): Long {
            val r = reason.lowercase()
            return when {
                "minute" in r -> now + 70_000
                "hour" in r -> now - now % AUTO_MS + AUTO_MS + 60_000
                "daily" in r || "day" in r -> minOf(now - now % DAY_MS + DAY_MS + 5 * 60_000, now + 3 * AUTO_MS)
                else -> now + 30 * 60_000
            }
        }
    }
}

