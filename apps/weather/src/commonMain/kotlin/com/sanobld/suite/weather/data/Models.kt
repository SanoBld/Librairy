package com.sanobld.suite.weather.data

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A place the person saved. [id] "here" is the position of the device. */
@Serializable
data class Place(
    val id: String,
    val name: String,
    val region: String = "",
    val country: String = "",
    val countryCode: String = "",
    val lat: Double,
    val lon: Double,
    val timezone: String = "",
    /** Names of the areas around it in the language of the country, to find its official warnings. */
    val areas: List<String> = emptyList(),
    /** Language [areas] were asked in, empty when they never were. */
    val areasIn: String = "",
) {
    val here: Boolean get() = id == HERE

    companion object {
        const val HERE = "here"
    }
}

// ── Answers of Open-Meteo. Always asked in °C, km/h, mm and hPa: the units are changed on screen. ──

@Serializable
data class ForecastDto(
    @SerialName("utc_offset_seconds") val offset: Int = 0,
    val timezone: String = "",
    val elevation: Double? = null,
    val current: CurrentDto? = null,
    val hourly: HourlyDto = HourlyDto(),
    val daily: DailyDto = DailyDto(),
    @SerialName("minutely_15") val quarters: QuarterDto? = null,
)

@Serializable
data class CurrentDto(
    val time: String,
    @SerialName("temperature_2m") val temp: Double? = null,
    @SerialName("apparent_temperature") val feels: Double? = null,
    @SerialName("relative_humidity_2m") val humidity: Double? = null,
    @SerialName("is_day") val isDay: Int? = null,
    @SerialName("weather_code") val code: Int? = null,
    @SerialName("pressure_msl") val pressure: Double? = null,
    @SerialName("wind_speed_10m") val wind: Double? = null,
    @SerialName("wind_direction_10m") val windFrom: Double? = null,
    @SerialName("wind_gusts_10m") val gusts: Double? = null,
)

@Serializable
data class HourlyDto(
    val time: List<String> = emptyList(),
    @SerialName("temperature_2m") val temp: List<Double?> = emptyList(),
    @SerialName("apparent_temperature") val feels: List<Double?> = emptyList(),
    @SerialName("relative_humidity_2m") val humidity: List<Double?> = emptyList(),
    @SerialName("dew_point_2m") val dewPoint: List<Double?> = emptyList(),
    @SerialName("precipitation_probability") val rainChance: List<Double?> = emptyList(),
    @SerialName("precipitation") val rain: List<Double?> = emptyList(),
    @SerialName("weather_code") val code: List<Int?> = emptyList(),
    @SerialName("is_day") val isDay: List<Int?> = emptyList(),
    @SerialName("pressure_msl") val pressure: List<Double?> = emptyList(),
    @SerialName("visibility") val visibility: List<Double?> = emptyList(),
    @SerialName("uv_index") val uv: List<Double?> = emptyList(),
    @SerialName("wind_speed_10m") val wind: List<Double?> = emptyList(),
    @SerialName("wind_direction_10m") val windFrom: List<Double?> = emptyList(),
    @SerialName("wind_gusts_10m") val gusts: List<Double?> = emptyList(),
)

@Serializable
data class DailyDto(
    val time: List<String> = emptyList(),
    @SerialName("weather_code") val code: List<Int?> = emptyList(),
    @SerialName("temperature_2m_max") val max: List<Double?> = emptyList(),
    @SerialName("temperature_2m_min") val min: List<Double?> = emptyList(),
    val sunrise: List<String?> = emptyList(),
    val sunset: List<String?> = emptyList(),
    @SerialName("uv_index_max") val uv: List<Double?> = emptyList(),
    @SerialName("precipitation_sum") val rain: List<Double?> = emptyList(),
    @SerialName("precipitation_probability_max") val rainChance: List<Double?> = emptyList(),
    @SerialName("wind_speed_10m_max") val wind: List<Double?> = emptyList(),
)

@Serializable
data class QuarterDto(
    val time: List<String> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
)

@Serializable
data class AirDto(val current: AirNowDto? = null, val hourly: PollenDto = PollenDto())

@Serializable
data class AirNowDto(
    @SerialName("european_aqi") val european: Double? = null,
    @SerialName("us_aqi") val us: Double? = null,
    val pm10: Double? = null,
    @SerialName("pm2_5") val pm25: Double? = null,
    val ozone: Double? = null,
    @SerialName("nitrogen_dioxide") val no2: Double? = null,
    @SerialName("sulphur_dioxide") val so2: Double? = null,
)

/** Grains per cubic metre, Europe only: null elsewhere. */
@Serializable
data class PollenDto(
    val time: List<String> = emptyList(),
    @SerialName("alder_pollen") val alder: List<Double?> = emptyList(),
    @SerialName("birch_pollen") val birch: List<Double?> = emptyList(),
    @SerialName("grass_pollen") val grass: List<Double?> = emptyList(),
    @SerialName("mugwort_pollen") val mugwort: List<Double?> = emptyList(),
    @SerialName("olive_pollen") val olive: List<Double?> = emptyList(),
    @SerialName("ragweed_pollen") val ragweed: List<Double?> = emptyList(),
)

/** An official warning. [level] 1 yellow, 2 orange, 3 red. */
@Serializable
data class WeatherAlert(
    val id: String,
    val kind: AlertKind,
    val level: Int,
    /** Title written by the weather service. */
    val title: String,
    val area: String,
    /** Seconds since 1970. */
    val start: Long,
    val end: Long,
    val issued: Long,
    val source: String,
    val web: String,
    /** Address of the full text, asked when the warning is opened. */
    val detail: String = "",
    val text: String = "",
    val advice: String = "",
)

@Serializable
enum class AlertKind { Wind, Snow, Thunder, Fog, Heat, Cold, Coast, Fire, Avalanche, Rain, Flood, Other }

/** Everything known about one place, as kept on the device. Times in milliseconds since 1970. */
@Serializable
data class SavedWeather(
    val at: Long,
    val forecast: ForecastDto,
    val airAt: Long = 0,
    val air: AirDto? = null,
    val alertsAt: Long = 0,
    val alerts: List<WeatherAlert> = emptyList(),
)

// ── What the screens read ──

data class Hour(
    val time: LocalDateTime,
    val temp: Double,
    val feels: Double?,
    val code: Int,
    val day: Boolean,
    val rainChance: Int?,
    val rain: Double,
    val humidity: Double?,
    val dewPoint: Double?,
    val pressure: Double?,
    val visibility: Double?,
    val uv: Double?,
    val wind: Double?,
    val windFrom: Double?,
    val gusts: Double?,
)

data class Day(
    val date: LocalDate,
    val code: Int,
    val min: Double,
    val max: Double,
    val sunrise: LocalDateTime?,
    val sunset: LocalDateTime?,
    val uv: Double?,
    val rain: Double,
    val rainChance: Int?,
    val wind: Double?,
)

data class Pollen(val key: String, val grains: Double)
