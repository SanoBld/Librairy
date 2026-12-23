package com.sanobld.suite.calculator.dates

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.periodUntil
import kotlinx.datetime.plus

/** The days the calendar of the app offers. */
val FIRST_DAY = LocalDate(1900, 1, 1)
val LAST_DAY = LocalDate(2100, 12, 31)

/** What separates two days, whichever comes first. [workdays] counts Monday to Friday after the first, up to the last. */
data class Gap(val years: Int, val months: Int, val days: Int, val totalDays: Int, val workdays: Int) {
    val weeks: Int get() = totalDays / 7
    val restDays: Int get() = totalDays % 7
}

fun gap(a: LocalDate, b: LocalDate): Gap {
    val from = minOf(a, b)
    val to = maxOf(a, b)
    val period = from.periodUntil(to)
    val total = from.daysUntil(to)
    var work = total / 7 * 5
    val start = from.dayOfWeek.isoDayNumber
    for (i in 1..total % 7) if ((start - 1 + i) % 7 < 5) work++
    return Gap(period.years, period.months, period.days, total, work)
}

/**
 * The day reached from [start]: first the years and months (31 January plus one month is the last day of
 * February), then the weeks and days. Null when it falls outside the years 1 to 9999.
 */
fun shift(start: LocalDate, back: Boolean, years: Int, months: Int, weeks: Int, days: Int): LocalDate? {
    val sign = if (back) -1 else 1
    return try {
        start.plus(DatePeriod(years = sign * years, months = sign * months))
            .plus(sign * (weeks * 7L + days), DateTimeUnit.DAY)
            .takeIf { it.year in 1..9999 }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: ArithmeticException) {
        null
    }
}
