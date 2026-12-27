package com.sanobld.suite.calculator

import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.IntPref
import com.sanobld.suite.data.StringPref

/** Settings and saved state of the calculator. */
object CalculatorPrefs {
    /** Angles in degrees (else radians). */
    val degrees = BoolPref("calculator_degrees", true)

    /** "auto" (from the country), "space", "comma", "dot", "apostrophe" or "indian". See NumberStyle. */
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

    /** "auto" (from the country), "metric", "us" or "uk". */
    val unitSystem = StringPref("calculator_unit_system", "auto")
    val unitCategory = StringPref("calculator_unit_category", "length")
    /** "category=from,to;category=from,to" */
    val unitPairs = StringPref("calculator_unit_pairs")
    val unitAmount = StringPref("calculator_unit_amount", "1")
    val rates = StringPref("calculator_rates")

    /** Sharing a bill: the tip in percent, the number of people, shares rounded up to a whole unit. */
    val billTip = IntPref("calculator_bill_tip", 0)
    val billPeople = IntPref("calculator_bill_people", 2)
    val billRound = BoolPref("calculator_bill_round", false)
    val dateMode = StringPref("calculator_date_mode", "gap")
    val dateBack = BoolPref("calculator_date_back", false)
    /** "years,months,weeks,days" */
    val dateAmounts = StringPref("calculator_date_amounts", "0,0,0,30")
}
