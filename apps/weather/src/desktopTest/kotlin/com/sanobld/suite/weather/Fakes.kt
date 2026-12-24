@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.weather

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.SuiteRoot
import com.sanobld.suite.core.AppJson
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.weather.data.AirDto
import com.sanobld.suite.weather.data.AlertKind
import com.sanobld.suite.weather.data.CurrentDto
import com.sanobld.suite.weather.data.DailyDto
import com.sanobld.suite.weather.data.ForecastDto
import com.sanobld.suite.weather.data.HourlyDto
import com.sanobld.suite.weather.data.Place
import com.sanobld.suite.weather.data.QuarterDto
import com.sanobld.suite.weather.data.RadarFrame
import com.sanobld.suite.weather.data.WeatherAlert
import com.sanobld.suite.weather.data.WeatherRepository
import com.sanobld.suite.weather.data.WeatherSource
import com.sanobld.suite.weather.data.parsePlaces
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos

/** 23 December 2026, 14:20 in Paris. */
const val NOW = 1_798_032_000_000L

fun resource(name: String): String = checkNotNull(object {}.javaClass.getResource("/$name")) { name }.readText()

val Paris = Place("2988507", "Paris", "Île-de-France", "France", "FR", 48.853, 2.349, "Europe/Paris", listOf("Île-de-France", "Paris"))
val Tokyo = Place("1850147", "Tokyo", "Tokyo", "Japon", "JP", 35.689, 139.692, "Asia/Tokyo")
val NewYork = Place("5128581", "New York", "New York", "États-Unis", "US", 40.714, -74.006, "America/New_York")

/** Sixteen plausible days, shaped like the answers of the service. */
fun demoForecast(code: Int = 2, night: Boolean = false, zone: String = "Europe/Paris", offset: Int = 3600, warm: Double = 9.0, rain: List<Double> = List(16) { 0.0 }): ForecastDto {
    val first = LocalDate(2026, 12, 23)
    val days = List(16) { first.plus(it, DateTimeUnit.DAY) }
    val codes = listOf(code, 3, 61, 63, 80, 71, 73, 0, 1, 45, 95, 2, 3, 0, 51, 65)
    fun temp(h: Int) = warm - 3.5 * cos((h % 24 - 3) * PI / 12) + (h / 24) % 5 - 2
    val hours = List(16 * 24) { it }
    return ForecastDto(
        offset = offset, timezone = zone,
        current = CurrentDto("2026-12-23T14:15", warm + 1.3, warm - 1.0, 71.0, if (night) 0 else 1, code, 1018.4, 22.0, 240.0, 41.0),
        hourly = HourlyDto(
            time = hours.map { "${days[it / 24]}T${(it % 24).toString().padStart(2, '0')}:00" },
            temp = hours.map { temp(it) }, feels = hours.map { temp(it) - 2 },
            humidity = hours.map { 60.0 + it % 30 }, dewPoint = hours.map { 4.0 },
            rainChance = hours.map { (((it * 7) % 100) * (if (codes[it / 24] >= 51) 1.0 else 0.25)).toInt().toDouble() },
            rain = hours.map { if (codes[it / 24] >= 51 && it % 5 < 2) 0.7 else 0.0 },
            code = hours.map { codes[it / 24] }, isDay = hours.map { if (it % 24 in 9..16) 1 else 0 },
            pressure = hours.map { 1018.0 - it % 24 * 0.6 }, visibility = hours.map { 18_400.0 },
            uv = hours.map { if (it % 24 in 9..16) 1.2 else 0.0 }, wind = hours.map { 12.0 + it % 17 }, windFrom = hours.map { (it * 11 % 360).toDouble() },
            gusts = hours.map { 30.0 },
        ),
        daily = DailyDto(
            time = days.map { it.toString() }, code = codes, max = days.indices.map { warm + 3.5 + it % 5 - 2 }, min = days.indices.map { warm - 3.5 + it % 5 - 2 },
            sunrise = days.map { "${it}T08:42" }, sunset = days.map { "${it}T16:56" }, uv = days.map { 1.4 },
            rain = days.indices.map { if (codes[it] >= 51) 6.3 else 0.0 }, rainChance = days.indices.map { if (codes[it] >= 51) 80.0 else 10.0 }, wind = days.map { 28.0 },
        ),
        quarters = QuarterDto(List(16) { "2026-12-23T${(14 + (it + 2) / 4).toString().padStart(2, '0')}:${((it + 2) % 4 * 15).toString().padStart(2, '0')}" }, rain),
    )
}

/** Answers at once, without a network. */
class FakeSource(var forecast: (Place) -> ForecastDto = { demoForecast() }) : WeatherSource {
    var calls = 0
    var fail: Exception? = null
    var alerts: List<WeatherAlert> = emptyList()

    override suspend fun forecast(place: Place): ForecastDto {
        calls++
        fail?.let { throw it }
        return forecast.invoke(place)
    }

    override suspend fun air(place: Place): AirDto = AppJson.decodeFromString(resource("air-paris.json"))
    override suspend fun search(name: String, language: String): List<Place> = if (name.startsWith("Bord")) parsePlaces(resource("search-bordeaux.json")) else emptyList()
    override suspend fun areas(id: String, language: String) = listOf("Île-de-France", "Paris")
    override suspend fun alerts(place: Place, now: Long) = if (place.countryCode == "FR") alerts else emptyList()
    override suspend fun alertText(alert: WeatherAlert, language: String, native: String) =
        com.sanobld.suite.weather.data.readCapDetail(resource("meteoalarm-detail.xml"), alert, language, native)
    override suspend fun radar(): List<RadarFrame> = List(13) { RadarFrame(NOW / 1000 - (12 - it) * 600, "https://example.org/$it") }
    override suspend fun tile(url: String): ByteArray? = null
}

val DemoAlert = WeatherAlert("a1", AlertKind.Wind, 2, "Severe wind warning", "Paris", NOW / 1000 + 3600, NOW / 1000 + 12 * 3600, NOW / 1000 - 600, "MeteoAlarm", "https://meteoalarm.org", "https://feeds.meteoalarm.org/x")

fun freshSettings(): SettingsStore {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val file = File(Files.createTempDirectory("weather").toFile(), "s.preferences_pb").toOkioPath()
    return runBlocking { SettingsStore.create(PreferenceDataStoreFactory.createWithPath(scope = scope) { file }, scope) }
}

/** The whole app with [places] and the answers of [source], at the size of a phone unless told otherwise. */
fun weatherTest(
    source: FakeSource = FakeSource(),
    places: List<Place> = listOf(Paris),
    style: DesignStyle = DesignStyle.Material,
    dark: Boolean = false,
    width: Int = 411,
    height: Int = 891,
    clock: () -> Long = { NOW },
    before: (SettingsStore) -> Unit = {},
    test: DesktopComposeUiTest.(WeatherRepository) -> Unit,
) {
    val settings = freshSettings()
    settings.put(Prefs.locale, "fr")
    settings.put(Prefs.accent, "blue")
    settings.put(Prefs.useDynamicColor, false)
    settings.put(Prefs.liteMode, "off")
    settings.put(Prefs.designStyle, style.key)
    settings.put(Prefs.theme, if (dark) "dark" else "light")
    before(settings)
    SuiteBootstrap.start(WeatherApp, settings, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    val repo = WeatherRepository(settings, source, Files.createTempDirectory("weather").toString(), clock)
    for (p in places.reversed()) repo.add(p)
    repo.arrange(places.map { it.id })
    places.firstOrNull()?.let { repo.select(it.id) }
    runBlocking { for (p in places) repo.refresh(p.id) }
    Weather.install(repo)
    runDesktopComposeUiTest(width = width, height = height) {
        mainClock.autoAdvance = false
        setContent { CompositionLocalProvider(LocalDensity provides Density(1f)) { SuiteRoot() } }
        settle()
        test(repo)
    }
}

/** The sky never stops moving, so "wait until idle" would never end: time goes by steps. */
fun DesktopComposeUiTest.settle(ms: Long = 1500) {
    repeat(3) {
        mainClock.advanceTimeBy(ms / 3)
        Thread.sleep(40) // Files and parsing run on other threads
    }
    mainClock.advanceTimeBy(100)
}

fun DesktopComposeUiTest.screen() = onAllNodes(isRoot())[0].captureToImage()

/** Saves what is on screen as [name].png when the build has -Pshots=<folder>. */
fun DesktopComposeUiTest.shot(name: String) {
    val folder = System.getProperty("suite.shots") ?: return
    val file = File(folder, "weather/$name.png").apply { parentFile.mkdirs() }
    ImageIO.write(screen().toAwtImage(), "png", file)
}
