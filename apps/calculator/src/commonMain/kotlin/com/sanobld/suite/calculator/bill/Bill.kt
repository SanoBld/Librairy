package com.sanobld.suite.calculator.bill

import com.sanobld.suite.calculator.math.NumberStyle

/** A bill shared between friends. Amounts are whole cents, so that nothing gets lost on the way. */
data class Split(val tip: Long, val total: Long, val each: Long, /** Paid above [total] when shares are rounded. */ val extra: Long)

/**
 * [amount] in cents, [tip] in percent. A share is never under its part: a cent that does not divide is added to it,
 * or the whole share goes up to the next unit with [roundUp].
 */
fun split(amount: Long, tip: Int, people: Int, roundUp: Boolean): Split {
    val n = people.coerceAtLeast(1)
    val tipCents = (amount * tip + 50) / 100
    val total = amount + tipCents
    val step = if (roundUp) 100L else 1L
    val part = step * n
    val each = (total + part - 1) / part * step
    return Split(tipCents, total, each, each * n - total)
}

/** "12,50", "12.5" or "12" in cents. Null for what is not an amount. */
fun cents(typed: String): Long? {
    val text = typed.trim().replace(',', '.')
    if (!Regex("""\d{0,9}(\.\d{0,2})?""").matches(text) || text.none { it.isDigit() }) return null
    val whole = text.substringBefore('.').ifEmpty { "0" }.toLong()
    val part = text.substringAfter('.', "").padEnd(2, '0').toLong()
    return whole * 100 + part
}

/** "1 234,50", the way the country writes numbers. */
fun money(cents: Long, style: NumberStyle): String {
    val whole = (cents / 100).toString()
    val grouped = StringBuilder()
    for ((i, c) in whole.withIndex()) {
        val left = whole.length - i
        val cut = if (style.indian && left > 3) (left - 3) % 2 == 0 else left % 3 == 0
        if (i > 0 && cut) grouped.append(style.group)
        grouped.append(c)
    }
    return "$grouped${style.decimal}${(cents % 100).toString().padStart(2, '0')}"
}
