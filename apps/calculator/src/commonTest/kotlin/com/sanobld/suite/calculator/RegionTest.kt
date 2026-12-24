package com.sanobld.suite.calculator

import com.sanobld.suite.calculator.convert.Categories
import com.sanobld.suite.calculator.math.Num
import com.sanobld.suite.calculator.math.NumberStyle
import com.sanobld.suite.calculator.math.format
import com.sanobld.suite.calculator.region.DeviceRegion
import com.sanobld.suite.calculator.region.defaultUnits
import com.sanobld.suite.calculator.region.numberStyle
import com.sanobld.suite.calculator.region.writeShortDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RegionTest {
    private fun written(country: String, decimal: Char, group: Char) =
        Num.parse("12345678.5")!!.format(12, DeviceRegion(country, decimal, group, null, "").numberStyle())

    @Test
    fun numbersOfEachCountry() {
        val s = NumberStyle.SPACE
        assertEquals("12${s}345${s}678,5", written("FR", ',', '\u202F'))
        assertEquals("12,345,678.5", written("US", '.', ','))
        assertEquals("12.345.678,5", written("DE", ',', '.'))
        assertEquals("12\u2019345\u2019678.5", written("CH", '.', '\u2019'))
        assertEquals("1,23,45,678.5", written("IN", '.', ','))
        // Separators that go with other digits fall back to the western ones
        assertEquals("12,345,678.5", written("EG", '\u066B', '\u066C'))
    }

    @Test
    fun unitsOfEachCountry() {
        assertEquals("km" to "mi", defaultUnits("length", "auto", "FR"))
        assertEquals("mi" to "km", defaultUnits("length", "auto", "US"))
        assertEquals("st" to "kg", defaultUnits("mass", "auto", "GB"))
        assertEquals("c" to "f", defaultUnits("temperature", "auto", "GB"))
        assertEquals("f" to "c", defaultUnits("temperature", "auto", "BS"))
        assertEquals("km" to "mi", defaultUnits("length", "metric", "US"))
        // Every suggested unit exists
        for (c in Categories) for (system in listOf("metric", "us", "uk")) defaultUnits(c.id, system, "")?.let { (a, b) ->
            assertTrue(c.units.any { it.id == a } && c.units.any { it.id == b }, "${c.id} $system")
        }
    }

    @Test
    fun dates() {
        assertEquals("23/12/2026", writeShortDate("dd/MM/y", 2026, 12, 23))
        assertEquals("12/03/2026", writeShortDate("M/d/yy", 2026, 12, 3))
        assertEquals("2026-01-05", writeShortDate("y-MM-dd", 2026, 1, 5))
        assertEquals("05.01.2026", writeShortDate("dd.MM.y", 2026, 1, 5))
    }
}
