package com.sanobld.suite.weather

import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import com.sanobld.suite.core.AppJson
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.weather.data.AirDto
import com.sanobld.suite.weather.data.AlertKind
import com.sanobld.suite.weather.data.Forecast
import com.sanobld.suite.weather.data.Place
import com.sanobld.suite.weather.data.QuotaException
import com.sanobld.suite.weather.data.SavedWeather
import com.sanobld.suite.weather.data.Units
import com.sanobld.suite.weather.data.WeatherError
import com.sanobld.suite.weather.data.WeatherRepository
import com.sanobld.suite.weather.data.alertKind
import com.sanobld.suite.weather.data.inPolygon
import com.sanobld.suite.weather.data.moonLight
import com.sanobld.suite.weather.data.moonPhase
import com.sanobld.suite.weather.data.parseMeteoAlarm
import com.sanobld.suite.weather.data.parseNws
import com.sanobld.suite.weather.data.parsePlaces
import com.sanobld.suite.weather.data.readCapDetail
import com.sanobld.suite.weather.data.sameArea
import com.sanobld.suite.weather.glance
import com.sanobld.suite.weather.newNotices
import com.sanobld.suite.weather.map.WorldMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.data.Prefs
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogicTest {
    private val hour = 3_600_000L
    private fun saved(at: Long = NOW) = Forecast(SavedWeather(at, demoForecast(rain = List(16) { if (it == 3) 1.0 else 0.0 })))

    @Test
    fun nowIsMeasuredThenForecast() {
        val f = saved()
        assertEquals(10.3, f.now(NOW)!!.temp, 0.001)
        // Five hours without a network: the hour of the forecast, not the old measure
        val later = f.now(NOW + 5 * hour)!!
        assertEquals(19, later.time.hour)
        assertEquals(f.hours[19].temp, later.temp, 0.001)
        assertEquals(false, later.day)
        // After the sixteen days, nothing is better than something false
        assertNull(f.now(NOW + 20 * 24 * hour))
    }

    @Test
    fun hoursFollowThePlaceNotTheDevice() {
        val f = Forecast(SavedWeather(NOW, demoForecast(zone = "Asia/Tokyo", offset = 32_400)))
        assertEquals(22, f.local(NOW).hour)
        assertEquals(22, f.nextHours(NOW, 3).first().time.hour)
        assertEquals(24, f.nextDays(NOW + 3 * hour).first().date.day)
    }

    @Test
    fun rainOfTheNextTwoHours() {
        val soon = saved().rainSoon(NOW)
        assertEquals(1, soon.count { it.second > 0 })
        // The third next quarter ends at 15:15: it starts 40 minutes from 14:20
        assertEquals(40, soon.first { it.second > 0 }.first)
        assertTrue(Forecast(SavedWeather(NOW, demoForecast())).rainSoon(NOW).isEmpty())
    }

    @Test
    fun missingValuesDoNotBreak() {
        val d = demoForecast()
        val holes = d.copy(current = null, hourly = d.hourly.copy(temp = d.hourly.temp.take(100) + List(284) { null }, uv = emptyList(), visibility = emptyList()), quarters = null)
        val f = Forecast(SavedWeather(NOW, holes))
        assertEquals(100, f.hours.size)
        assertNotNull(f.now(NOW))
        assertTrue(f.rainSoon(NOW).isEmpty())
    }

    @Test
    fun realAnswersAreRead() {
        val air = AppJson.decodeFromString<AirDto>(resource("air-paris.json"))
        assertNotNull(air.current?.european)
        assertEquals(48, air.hourly.time.size)
        val towns = parsePlaces(resource("search-bordeaux.json"))
        assertEquals("Bordeaux", towns.first().name)
        assertEquals("FR", towns.first().countryCode)
    }

    @Test
    fun warningsOfTheRightAreaOnly() {
        val xml = resource("meteoalarm-france.xml")
        val before = 1_798_000_000L
        val savoie = Place("1", "Chambéry", "Auvergne-Rhône-Alpes", "France", "FR", 45.56, 5.92, areas = listOf("Auvergne-Rhône-Alpes", "Savoie", "Chambéry"))
        val found = parseMeteoAlarm(xml, savoie, before)
        assertTrue(found.isNotEmpty())
        assertTrue(found.all { it.area == "Savoie" }, found.map { it.area }.toString())
        assertTrue(parseMeteoAlarm(xml, Paris, before).isEmpty())
        assertTrue(parseMeteoAlarm(xml, savoie, before + 30L * 86_400).isEmpty(), "over")
        val full = readCapDetail(resource("meteoalarm-detail.xml"), DemoAlert, "ja", "fr")
        assertEquals("METEO-FRANCE", full.source)
        assertTrue(full.text.isNotEmpty())
    }

    @Test
    fun areaNames() {
        fun p(country: String, vararg areas: String) = Place("1", "X", "", "", country, 0.0, 0.0, areas = areas.toList())
        assertTrue(sameArea("Kreis Göppingen", p("DE", "Baden-Württemberg", "Landkreis Göppingen")))
        assertTrue(sameArea("Côtes d'Armor", p("FR", "Bretagne", "Côtes-d'Armor")))
        assertTrue(sameArea("Emilia e Romagna", p("IT", "Emilia-Romagna")))
        assertTrue(sameArea("Meseta de Soria", p("ES", "Castilla y León", "Provincia de Soria")))
        assertTrue(!sameArea("Haute-Savoie", p("FR", "Savoie")))
        assertTrue(!sameArea("Haute-Garonne", p("FR", "Lot-et-Garonne")))
    }

    @Test
    fun polygonsAndKinds() {
        val square = "10,10 10,20 20,20 20,10 10,10"
        assertTrue(inPolygon(square, 15.0, 15.0))
        assertTrue(!inPolygon(square, 25.0, 15.0))
        assertEquals(AlertKind.Snow, alertKind("Moderate snow-ice warning"))
        assertEquals(AlertKind.Flood, alertKind("Moderate rain-flood warning"))
        assertEquals(AlertKind.Snow, alertKind("Winter Storm Warning"))
        assertEquals(AlertKind.Coast, alertKind("Moderate coastalevent warning"))
        assertEquals(AlertKind.Heat, alertKind("Severe high-temperature warning"))
    }

    @Test
    fun americanWarnings() {
        val json = """{"features":[{"properties":{"id":"x","areaDesc":"Kings","status":"Actual","messageType":"Alert","severity":"Severe","event":"Winter Storm Warning","onset":"2026-12-23T12:00:00-05:00","expires":"2026-12-24T12:00:00-05:00","ends":null,"senderName":"NWS New York NY","description":"Snow","instruction":null}}]}"""
        val a = parseNws(json, NOW / 1000).single()
        assertEquals(2, a.level)
        assertEquals("NWS New York NY", a.source)
        assertEquals("", a.advice)
    }

    @Test
    fun units() {
        LocaleManager.init("fr")
        val u = Units()
        assertEquals("−5°", u.temp(-5.4))
        assertEquals("0°", u.temp(-0.3))
        assertEquals("1,5", u.rainValue(1.5))
        assertEquals("23°", Units(temp = "f").temp(-5.0))
        assertEquals("6", Units(wind = "bft").windValue(45.0))
        assertEquals("12:00 AM", Units(hour12 = true).clock(0, 0))
        assertEquals("12:30 PM", Units(hour12 = true).clock(12, 30))
        LocaleManager.init("en")
        assertEquals("29.92", Units(pressure = "inhg").pressureValue(1013.25))
        LocaleManager.init("fr")
    }

    @Test
    fun moon() {
        // Full moon of 24 December 2026 (01:28 UTC), new moon of 9 December 2026 (00:52 UTC)
        assertEquals(0.5, moonPhase(1_798_075_680_000), 0.03)
        assertTrue(moonLight(moonPhase(1_796_777_520_000)) < 0.02)
    }

    @Test
    fun oneCallAnHourAndNoneWhileRefused() = runBlocking {
        var now = NOW
        val source = FakeSource()
        val folder = Files.createTempDirectory("weather").toString()
        val settings = freshSettings()
        val repo = WeatherRepository(settings, source, folder) { now }
        repo.add(Paris)
        repo.refresh(Paris.id)
        now += 30 * 60_000
        repo.refresh(Paris.id)
        assertEquals(1, source.calls)
        repo.refresh(Paris.id, asked = true)
        assertEquals(2, source.calls)
        now += 61 * 60_000
        source.fail = QuotaException("Hourly API request limit exceeded.")
        repo.refresh(Paris.id)
        assertEquals(3, source.calls)
        assertEquals(WeatherError.Quota, repo.states.value.getValue(Paris.id).error)
        repo.refresh(Paris.id, asked = true)
        assertEquals(3, source.calls)
        source.fail = null
        now += 62 * 60_000
        repo.refresh(Paris.id)
        assertEquals(4, source.calls)
        assertNull(repo.states.value.getValue(Paris.id).error)

        // The next launch reads the file, with no call
        val again = WeatherRepository(settings, source, folder) { now }
        assertEquals("Paris", again.places.value.single().name)
        again.loadSaved(Paris.id)
        assertNotNull(again.states.value.getValue(Paris.id).forecast)
        assertEquals(4, source.calls)
        again.arrange(emptyList())
        assertTrue(File(folder, "weather").list().orEmpty().isEmpty(), "the forecast of a removed place stays on the disk")
    }

    @Test
    fun warningsAreToldOnce() {
        // The words of the app are loaded when it starts
        val settings = freshSettings()
        settings.put(Prefs.locale, "fr")
        SuiteBootstrap.start(WeatherApp, settings, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val f = Forecast(SavedWeather(NOW, demoForecast(rain = List(16) { if (it == 3) 1.0 else 0.0 }), alerts = listOf(DemoAlert)))
        val (first, told) = newNotices(Paris, f, NOW, Units(), emptyList(), alerts = true, rain = true)
        assertEquals(listOf(false, true), first.map { it.rain })
        assertEquals("Vent violent · Paris", first[0].title)
        assertEquals("Pluie dans 40 min", first[1].text)
        assertTrue(newNotices(Paris, f, NOW + 60_000, Units(), told, alerts = true, rain = true).first.isEmpty())
        // A warning that gets worse is told again
        val worse = Forecast(f.saved.copy(alerts = listOf(DemoAlert.copy(level = 3))))
        assertEquals(1, newNotices(Paris, worse, NOW, Units(), told, alerts = true, rain = true).first.size)
        assertTrue(newNotices(Paris, f, NOW, Units(), emptyList(), alerts = false, rain = false).first.isEmpty())
        assertEquals("10°", glance(Paris, f, NOW, Units())!!.temp)
        // The day is told once each morning, and not in the evening
        val midnight = Instant.fromEpochMilliseconds(NOW).toLocalDateTime(f.zone).date.atStartOfDayIn(f.zone).toEpochMilliseconds()
        val eight = midnight + 8 * Forecast.HOUR_MS
        val (morning, known) = newNotices(Paris, f, eight, Units(), emptyList(), alerts = false, rain = false, morning = true)
        assertEquals(1, morning.size)
        assertTrue(newNotices(Paris, f, eight + Forecast.HOUR_MS, Units(), known, alerts = false, rain = false, morning = true).first.isEmpty())
        assertTrue(newNotices(Paris, f, midnight + 20 * Forecast.HOUR_MS, Units(), emptyList(), alerts = false, rain = false, morning = true).first.isEmpty())
    }

    /** Answer of the service for Svalbard in December: the same instant twice. */
    @Test
    fun polarNightHasNoSunrise() {
        val d = demoForecast()
        val dark = d.copy(daily = d.daily.copy(sunrise = d.daily.time.map { "${it}T00:00" }, sunset = d.daily.time.map { "${it}T00:00" }))
        val today = Forecast(SavedWeather(NOW, dark)).today(NOW)!!
        assertNull(today.sunrise)
        assertNull(today.sunset)
    }

    @Test
    fun worldMapIsRight() {
        val map = WorldMap.read(File("src/commonMain/composeResources/files/map.bin").readBytes())
        assertTrue(map.fine.countries.size > map.coarse.countries.size)
        val paris = map.cities.first { it.name == "Paris" }
        val (x, y) = WorldMap.project(Paris.lat, Paris.lon)
        assertEquals(x * WorldMap.SIZE, paris.at.x.toDouble(), 60.0)
        assertEquals(y * WorldMap.SIZE, paris.at.y.toDouble(), 60.0)
    }
}
