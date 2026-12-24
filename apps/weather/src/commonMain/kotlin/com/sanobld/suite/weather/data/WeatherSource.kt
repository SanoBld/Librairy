package com.sanobld.suite.weather.data

import com.sanobld.suite.core.AppJson
import com.sanobld.suite.core.SUITE_VERSION
import com.sanobld.suite.core.get
import com.sanobld.suite.core.parseJson
import com.sanobld.suite.core.text
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlin.math.round

/** The service asks to wait. [reason] is its own message ("Daily API request limit exceeded..."). */
class QuotaException(val reason: String) : Exception(reason)

class ServiceException(val status: Int, message: String) : Exception(message)

/** Where the data comes from. The tests give their own. */
interface WeatherSource {
    suspend fun forecast(place: Place): ForecastDto
    suspend fun air(place: Place): AirDto
    suspend fun search(name: String, language: String): List<Place>
    /** Names of the areas around the town [id], in [language]. */
    suspend fun areas(id: String, language: String): List<String>
    suspend fun alerts(place: Place, now: Long): List<WeatherAlert>
    suspend fun alertText(alert: WeatherAlert, language: String, native: String): WeatherAlert
    suspend fun radar(): List<RadarFrame>
    /** One picture of the rain map, or null when there is none. */
    suspend fun tile(url: String): ByteArray?
}

/** Internet client of this system. */
internal expect fun platformHttpClient(): HttpClient

/**
 * The real services, all free and without a key: Open-Meteo (forecast, air, towns), MeteoAlarm and the National
 * Weather Service (warnings), RainViewer (rain map). They get a position rounded to about one kilometre.
 */
class OnlineSource : WeatherSource {
    private val client by lazy {
        platformHttpClient().config {
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = 40_000
            }
        }
    }

    /** Feeds are for a whole country: two places of the same one share the answer for a while. */
    private val feeds = mutableMapOf<String, Pair<Long, String>>()

    private suspend fun call(url: String, vararg params: Pair<String, Any>): HttpResponse {
        val r = client.get(url) {
            header(HttpHeaders.UserAgent, "Meteo/$SUITE_VERSION")
            for ((k, v) in params) parameter(k, v)
        }
        if (r.status.isSuccess()) return r
        val body = r.bodyAsText()
        val reason = parseJson(body)["reason"].text()
        if (r.status.value == 429) throw QuotaException(reason)
        throw ServiceException(r.status.value, reason.ifEmpty { "HTTP ${r.status.value}" })
    }

    private fun near(v: Double) = round(v * 100) / 100

    override suspend fun forecast(place: Place): ForecastDto = AppJson.decodeFromString(
        call(
            "https://api.open-meteo.com/v1/forecast",
            "latitude" to near(place.lat), "longitude" to near(place.lon), "timezone" to "auto", "forecast_days" to 16,
            "current" to "temperature_2m,apparent_temperature,relative_humidity_2m,is_day,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m",
            "hourly" to "temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation_probability,precipitation,weather_code,is_day,pressure_msl,visibility,uv_index,wind_speed_10m,wind_direction_10m,wind_gusts_10m",
            "daily" to "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_sum,precipitation_probability_max,wind_speed_10m_max",
            // A little more than two hours, so the card stays right until the next update
            "minutely_15" to "precipitation", "forecast_minutely_15" to 16,
        ).bodyAsText(),
    )

    override suspend fun air(place: Place): AirDto = AppJson.decodeFromString(
        call(
            "https://air-quality-api.open-meteo.com/v1/air-quality",
            "latitude" to near(place.lat), "longitude" to near(place.lon), "timezone" to "auto", "forecast_days" to 2,
            "current" to "european_aqi,us_aqi,pm10,pm2_5,ozone,nitrogen_dioxide,sulphur_dioxide",
            "hourly" to "alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen",
        ).bodyAsText(),
    )

    override suspend fun search(name: String, language: String): List<Place> =
        parsePlaces(call("https://geocoding-api.open-meteo.com/v1/search", "name" to name, "count" to 12, "language" to language).bodyAsText())

    override suspend fun areas(id: String, language: String): List<String> =
        parseAreas(call("https://geocoding-api.open-meteo.com/v1/get", "id" to id, "language" to language).bodyAsText())

    override suspend fun alerts(place: Place, now: Long): List<WeatherAlert> {
        if (place.countryCode == "US") {
            return parseNws(call("https://api.weather.gov/alerts/active", "point" to "${near(place.lat)},${near(place.lon)}").bodyAsText(), now)
        }
        val feed = MeteoAlarmFeeds[place.countryCode] ?: return emptyList()
        val known = feeds[feed]?.takeIf { now - it.first in 0..600 }
        val xml = known?.second ?: call("https://feeds.meteoalarm.org/feeds/meteoalarm-legacy-atom-$feed").bodyAsText()
        if (known == null) {
            // One feed at a time: the one of Germany weighs 2 MB
            feeds.clear()
            feeds[feed] = now to xml
        }
        return parseMeteoAlarm(xml, place, now)
    }

    override suspend fun alertText(alert: WeatherAlert, language: String, native: String): WeatherAlert {
        if (!alert.detail.startsWith("https://feeds.meteoalarm.org/")) return alert
        return readCapDetail(call(alert.detail).bodyAsText(), alert, language, native)
    }

    override suspend fun radar(): List<RadarFrame> = parseRadar(call("https://api.rainviewer.com/public/weather-maps.json").bodyAsText())

    override suspend fun tile(url: String): ByteArray? = try {
        call(url).readRawBytes()
    } catch (e: ServiceException) {
        if (e.status == 404) null else throw e
    }
}
