package com.sanobld.suite.calculator

import com.sanobld.suite.calculator.bill.cents
import com.sanobld.suite.calculator.bill.money
import com.sanobld.suite.calculator.bill.split
import com.sanobld.suite.calculator.math.NumberStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BillTest {
    @Test
    fun nobodyPaysLessThanTheirPart() {
        val s = split(10_000, 0, 3, roundUp = false)
        assertEquals(3_334, s.each)
        assertEquals(2, s.extra)
    }

    @Test
    fun tipThenRounding() {
        val s = split(4_250, 10, 4, roundUp = true)
        assertEquals(425, s.tip)
        assertEquals(4_675, s.total)
        assertEquals(1_200, s.each)
        assertEquals(125, s.extra)
    }

    @Test
    fun amountsAsTyped() {
        assertEquals(1_250, cents("12,5"))
        assertEquals(1_200, cents("12"))
        assertEquals(5, cents(",05"))
        assertNull(cents("12,345"))
        assertNull(cents("abc"))
        assertNull(cents("."))
        assertEquals("1\u00A0234,05", money(123_405, NumberStyle.Space))
    }
}
