package com.sanobld.suite.calculator

import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.IntPref
import com.sanobld.suite.data.StringPref

/** Settings and saved state of the calculator. */
object CalculatorPrefs {
    /** Angles in degrees (else radians). */
    val degrees = BoolPref("calculator_degrees", true)

    /** "auto" (from the language), "space", "comma" or "dot". See NumberStyle. */
    val numberStyle = StringPref("calculator_number_style", "auto")

    /** Significant digits of a result. */
    val digits = IntPref("calculator_digits", 12)
    val memoryKeys = BoolPref("calculator_memory_keys", true)
    val fractions = BoolPref("calculator_fractions", true)
    val keepHistory = BoolPref("calculator_keep_history", true)

    val scientificOpen = BoolPref("calculator_scientific_open", false)
    val current = StringPref("calculator_current")
    val memory = StringPref("calculator_memory")
    val history = StringPref("calculator_history")

    val unitCategory = StringPref("calculator_unit_category", "length")
    /** "category=from,to;category=from,to" */
    val unitPairs = StringPref("calculator_unit_pairs")
    val unitAmount = StringPref("calculator_unit_amount", "1")
    val rates = StringPref("calculator_rates")
}
