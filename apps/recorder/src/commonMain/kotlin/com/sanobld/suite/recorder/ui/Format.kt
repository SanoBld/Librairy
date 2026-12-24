package com.sanobld.suite.recorder.ui

import com.sanobld.suite.ui.settings.is24Hours
import com.sanobld.suite.core.tx
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

private fun two(n: Long) = n.toString().padStart(2, '0')

/** "0:07", "12:30", "1:02:03". */
fun clock(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "${s / 3600}:${two(s / 60 % 60)}:${two(s % 60)}" else "${s / 60}:${two(s % 60)}"
}

/** Same with tenths, for a cut. */
fun clockTenths(ms: Long): String = clock(ms) + "." + ms / 100 % 10

/** "23 December · 18:53", with the year when it is not this one. */
fun dateText(ms: Long): String {
    val zone = TimeZone.currentSystemDefault()
    val d = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone)
    val month = tx("yr_months_full").split(',').getOrElse(d.month.number - 1) { d.month.number.toString() }
    val day = tx("recorder_date", mapOf("day" to d.day.toString(), "month" to month))
    val year = if (d.year == Clock.System.now().toLocalDateTime(zone).year) "" else " ${d.year}"
    val time = if (is24Hours()) "${two(d.hour.toLong())}:${two(d.minute.toLong())}"
    else "${(d.hour + 11) % 12 + 1}:${two(d.minute.toLong())} ${if (d.hour < 12) "AM" else "PM"}"
    return "$day$year · $time"
}

/** "60" for 59 707 625 bytes. */
fun megabytes(bytes: Long): String = ((bytes + 500_000) / 1_000_000).toString()
