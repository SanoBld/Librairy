package com.sanobld.suite.calculator

import com.sanobld.suite.calculator.dates.gap
import com.sanobld.suite.calculator.dates.shift
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DateTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun gaps() {
        gap(d("2026-12-23"), d("2026-12-23")).let { assertEquals(listOf(0, 0, 0, 0, 0), listOf(it.years, it.months, it.days, it.totalDays, it.workdays)) }
        // The order of the two days does not matter
        assertEquals(gap(d("2024-01-15"), d("2026-03-20")), gap(d("2026-03-20"), d("2024-01-15")))
        gap(d("2024-01-15"), d("2026-03-20")).let { assertEquals(listOf(2, 2, 5, 795), listOf(it.years, it.months, it.days, it.totalDays)) }
        // A leap year
        assertEquals(366, gap(d("2024-01-01"), d("2025-01-01")).totalDays)
        // Friday to Monday is one weekday; a full week is five wherever it starts
        assertEquals(1, gap(d("2026-12-18"), d("2026-12-21")).workdays)
        for (i in 14..20) assertEquals(5, gap(d("2026-12-$i"), d("2026-12-${i + 7}")).workdays)
        gap(d("2026-12-01"), d("2026-12-18")).let { assertEquals(listOf(2, 3, 13), listOf(it.weeks, it.restDays, it.workdays)) }
    }

    @Test
    fun shifts() {
        assertEquals(d("2027-01-22"), shift(d("2026-12-23"), false, 0, 0, 0, 30))
        assertEquals(d("2026-02-28"), shift(d("2026-01-31"), false, 0, 1, 0, 0))
        assertEquals(d("2025-02-28"), shift(d("2024-02-29"), false, 1, 0, 0, 0))
        assertEquals(d("2025-11-08"), shift(d("2026-12-23"), true, 1, 1, 2, 1))
        assertNull(shift(d("2026-12-23"), false, 99_999, 0, 0, 0))
        assertNull(shift(d("2026-12-23"), true, 0, 0, 99_999, 99_999)?.takeIf { it.year < 1 })
    }
}
