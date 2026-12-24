package com.sanobld.suite.weather.data

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.time.Instant

/** Turns the lists of the service into hours and days, and answers "what is it like now" at any moment. */
class Forecast(val saved: SavedWeather) {
    private val dto = saved.forecast

    /** Clock of the place, not of the device. */
    val zone: TimeZone = runCatching { TimeZone.of(dto.timezone) }.getOrNull() ?: UtcOffset(seconds = dto.offset).asTimeZone()

    val hours: List<Hour> = dto.hourly.run {
        time.mapIndexedNotNull { i, t ->
            // The last hours can be empty: a model does not always reach the end of the period
            val temp = temp.getOrNull(i) ?: return@mapIndexedNotNull null
            val at = localTime(t) ?: return@mapIndexedNotNull null
            Hour(
                time = at, temp = temp, feels = feels.getOrNull(i),
                code = code.getOrNull(i) ?: 0, day = isDay.getOrNull(i) != 0,
                rainChance = rainChance.getOrNull(i)?.toInt(), rain = rain.getOrNull(i) ?: 0.0,
                humidity = humidity.getOrNull(i), dewPoint = dewPoint.getOrNull(i),
                pressure = pressure.getOrNull(i), visibility = visibility.getOrNull(i), uv = uv.getOrNull(i),
                wind = wind.getOrNull(i), windFrom = windFrom.getOrNull(i), gusts = gusts.getOrNull(i),
            )
        }
    }

    val days: List<Day> = dto.daily.run {
        time.mapIndexedNotNull { i, t ->
            val lo = min.getOrNull(i) ?: return@mapIndexedNotNull null
            val hi = max.getOrNull(i) ?: return@mapIndexedNotNull null
            val date = runCatching { kotlinx.datetime.LocalDate.parse(t) }.getOrNull() ?: return@mapIndexedNotNull null
            Day(
                date, code.getOrNull(i) ?: 0, lo, hi,
                sunrise.getOrNull(i)?.takeIf { it != sunset.getOrNull(i) }?.let(::localTime), sunset.getOrNull(i)?.takeIf { it != sunrise.getOrNull(i) }?.let(::localTime),
                uv.getOrNull(i), rain.getOrNull(i) ?: 0.0, rainChance.getOrNull(i)?.toInt(), wind.getOrNull(i),
            )
        }
    }

    fun local(ms: Long): LocalDateTime = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone)

    fun epoch(t: LocalDateTime): Long = t.toInstant(zone).toEpochMilliseconds()

    /** The hour [ms] falls in, or the closest one. Null once the saved forecast is over. */
    fun hourAt(ms: Long): Hour? {
        val now = local(ms)
        val i = hours.indexOfLast { it.time <= now }
        if (i < 0) return hours.firstOrNull()
        return hours[i].takeIf { ms - epoch(it.time) < 2 * HOUR_MS }
    }

    /**
     * Conditions at [ms]. The measured ones while they are fresh, else the hour of the saved forecast:
     * without a network the app still tells the weather of now, not the one of the last update.
     */
    fun now(ms: Long): Hour? {
        val hour = hourAt(ms) ?: return null
        val c = dto.current ?: return hour
        val at = localTime(c.time) ?: return hour
        if (abs(ms - epoch(at)) > FRESH_MS) return hour
        return hour.copy(
            temp = c.temp ?: hour.temp, feels = c.feels ?: hour.feels, code = c.code ?: hour.code,
            day = c.isDay?.let { it != 0 } ?: hour.day, humidity = c.humidity ?: hour.humidity,
            pressure = c.pressure ?: hour.pressure, wind = c.wind ?: hour.wind,
            windFrom = c.windFrom ?: hour.windFrom, gusts = c.gusts ?: hour.gusts,
        )
    }

    /** The current hour, then the [count] - 1 next ones. */
    fun nextHours(ms: Long, count: Int): List<Hour> {
        val first = hourAt(ms) ?: return emptyList()
        return hours.asSequence().filter { it.time >= first.time }.take(count).toList()
    }

    /** Today in the place, then the days after it. */
    fun nextDays(ms: Long): List<Day> = local(ms).date.let { today -> days.filter { it.date >= today } }

    fun today(ms: Long): Day? = local(ms).date.let { d -> days.firstOrNull { it.date == d } }

    /** Rain of the two next hours in quarters of an hour (minutes from now to mm), empty when it stays dry. */
    fun rainSoon(ms: Long): List<Pair<Int, Double>> {
        val q = dto.quarters ?: return emptyList()
        val next = q.time.mapIndexedNotNull { i, t ->
            // The amount is the one of the quarter that ends at this time
            val end = localTime(t)?.let(::epoch) ?: return@mapIndexedNotNull null
            val minutes = ((end - ms) / 60_000).toInt()
            if (minutes in 0..120) (minutes - 15).coerceAtLeast(0) to (q.precipitation.getOrNull(i) ?: 0.0) else null
        }
        return if (next.any { it.second >= 0.1 }) next else emptyList()
    }

    /** Pollens of the current hour. Empty where the service has none. */
    fun pollens(ms: Long): List<Pollen> {
        val p = saved.air?.hourly ?: return emptyList()
        val now = local(ms)
        val i = p.time.indexOfLast { t -> localTime(t)?.let { it <= now } == true }
        if (i < 0) return emptyList()
        return listOf("alder" to p.alder, "birch" to p.birch, "grass" to p.grass, "mugwort" to p.mugwort, "olive" to p.olive, "ragweed" to p.ragweed)
            .mapNotNull { (k, v) -> v.getOrNull(i)?.let { Pollen(k, it) } }
    }

    /** Warnings that are not over. */
    fun alerts(ms: Long): List<WeatherAlert> = saved.alerts.filter { it.end * 1000 > ms }.sortedWith(compareByDescending<WeatherAlert> { it.level }.thenBy { it.start })

    companion object {
        const val HOUR_MS = 3_600_000L
        private const val FRESH_MS = 75 * 60_000L
    }
}

internal fun localTime(text: String): LocalDateTime? = runCatching { LocalDateTime.parse(text) }.getOrNull()
