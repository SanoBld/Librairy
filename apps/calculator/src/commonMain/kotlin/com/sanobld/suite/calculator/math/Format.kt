package com.sanobld.suite.calculator.math

/** How numbers are written: 1 234,5 or 1,234.5 or 1.234,5. */
data class NumberStyle(val group: Char, val decimal: Char, /** Groups of two after the first three: 12,34,567. */ val indian: Boolean = false) {
    companion object {
        /** A space that never breaks a line. Every font of the app has it. */
        const val SPACE = '\u00A0'
        val Space = NumberStyle(SPACE, ',')
        val Comma = NumberStyle(',', '.')
        val Dot = NumberStyle('.', ',')

        val Apostrophe = NumberStyle('\u2019', '.')
        val Indian = NumberStyle(',', '.', indian = true)

        /** [choice] is the setting: one of the styles, or "auto" for the habit of the [device]'s country. */
        fun of(choice: String, device: NumberStyle): NumberStyle = when (choice) {
            "space" -> Space
            "comma" -> Comma
            "dot" -> Dot
            "apostrophe" -> Apostrophe
            "indian" -> Indian
            else -> device
        }
    }

    /** A separator goes before a digit that has [left] digits from it to the end of the whole part. */
    fun startsGroup(left: Int): Boolean = if (indian) left >= 3 && (left - 3) % 2 == 0 else left % 3 == 0
}

const val MINUS = '\u2212'

private fun grouped(digits: String, style: NumberStyle): String = buildString {
    digits.forEachIndexed { i, c ->
        if (i > 0 && style.startsGroup(digits.length - i)) append(style.group)
        append(c)
    }
}

/** Whole numbers are written in full up to this many digits. */
private const val WHOLE_DIGITS = 21

/** This number with at most [digits] significant digits. Very big and very small ones use a power of ten: 1.5E30. */
fun Num.format(digits: Int, style: NumberStyle): String {
    if (this is Num.Rat && isInteger) {
        val s = n.abs().toString()
        if (s.length <= WHOLE_DIGITS) return (if (sign < 0) "$MINUS" else "") + grouped(s, style)
    }
    val d = toDecimal(digits)
    val out = StringBuilder(if (d.negative) "$MINUS" else "")
    when {
        d.power >= digits || d.power < -7 -> {
            out.append(d.digits[0])
            if (d.digits.length > 1) out.append(style.decimal).append(d.digits, 1, d.digits.length)
            out.append('E').append(if (d.power < 0) "$MINUS${-d.power}" else "${d.power}")
        }
        d.power < 0 -> out.append('0').append(style.decimal).append("0".repeat(-d.power - 1)).append(d.digits)
        else -> {
            val whole = d.digits.take(d.power + 1).padEnd(d.power + 1, '0')
            out.append(grouped(whole, style))
            if (d.digits.length > d.power + 1) out.append(style.decimal).append(d.digits, d.power + 1, d.digits.length)
        }
    }
    return out.toString()
}

/** "22/7" for a result whose decimals never end, when the fraction is short enough to be useful. */
fun Num.fractionText(): String? {
    if (this !is Num.Rat || isInteger || d.bitLength() > 14 || n.abs().bitLength() > 24) return null
    var rest = d.intValue(true)
    while (rest % 2 == 0) rest /= 2
    while (rest % 5 == 0) rest /= 5
    if (rest == 1) return null
    return (if (sign < 0) "$MINUS" else "") + n.abs() + "/" + d
}

/** Keys that type this result again, or the whole value in one piece when its digits would lose something. */
fun Num.toTokens(): List<Tok> {
    if (this is Num.Rat && sign >= 0) {
        val dec = toDecimal(16)
        if (dec.digits.length <= 15 && dec.power in -7..14) {
            val text = format(15, NumberStyle('_', '.')).replace("_", "")
            if (Num.parse(text) == this) return text.map { Tok(it.toString()) }
        }
    }
    return listOf(Tok("val", this))
}

/** What a calculation looks like. Position i of [offsets] is where the cursor is drawn before token i. */
class Rendered(val text: String, val offsets: IntArray, /** Ranges of [text] that are operators or functions. */ val marks: List<IntRange>) {
    /** The cursor position closest to a place in the text. */
    fun tokenAt(offset: Int): Int = offsets.indices.minByOrNull { kotlin.math.abs(offsets[it] - offset) } ?: 0
}

fun symbolOf(id: String): String = when (id) {
    "-" -> "$MINUS"
    "*" -> "×"
    "/" -> "÷"
    "mod" -> "${NumberStyle.SPACE}mod${NumberStyle.SPACE}"
    "sqrt" -> "√"
    "cbrt" -> "³√"
    "sq" -> "²"
    "pi" -> "π"
    in Tok.FUNCTIONS -> "$id("
    else -> id
}

fun render(tokens: List<Tok>, style: NumberStyle): Rendered {
    val out = StringBuilder()
    val offsets = IntArray(tokens.size + 1)
    val marks = mutableListOf<IntRange>()
    var i = 0
    while (i < tokens.size) {
        val tok = tokens[i]
        if (tok.isDigit || tok.id == ".") {
            // Whole part first, to know where its groups of three begin
            var end = i
            while (end < tokens.size && tokens[end].isDigit) end++
            for (k in i until end) {
                if (k > i && style.startsGroup(end - k)) out.append(style.group)
                offsets[k] = out.length
                out.append(tokens[k].id)
            }
            i = end
            // Then the decimals and the power of ten, never grouped
            while (i < tokens.size && (tokens[i].inNumber || tokens[i].id == "-" && tokens[i - 1].id == "E")) {
                offsets[i] = out.length
                out.append(if (tokens[i].id == ".") style.decimal.toString() else symbolOf(tokens[i].id))
                i++
            }
            continue
        }
        offsets[i] = out.length
        if (tok.value != null) {
            val s = tok.value.format(10, style)
            // (−5)² and not −5²
            out.append(if (tok.value.sign < 0 && (i > 0 || i < tokens.lastIndex)) "($s)" else s)
        } else {
            out.append(symbolOf(tok.id))
            if (tok.isBinary || tok.opens || tok.isPrefix || tok.id == "%" || tok.id == ")") marks += offsets[i] until out.length
        }
        i++
    }
    offsets[tokens.size] = out.length
    return Rendered(out.toString(), offsets, marks)
}

/** Reads a pasted calculation or number, in any of the usual ways to write it. Null when it makes no sense. */
fun readPasted(raw: String, style: NumberStyle): List<Tok>? {
    val s = raw.trim().removePrefix("=").lowercase().filterNot { it.isWhitespace() || it == '\u00A0' || it == '\u202F' || it == '\'' || it == '\u2019' || it == '_' }
    if (s.isEmpty() || s.length > 400) return null
    val out = mutableListOf<Tok>()
    var i = 0
    while (i < s.length) {
        if (s[i].isDigit() || s[i] == '.' || s[i] == ',') {
            var end = i
            while (end < s.length && (s[end].isDigit() || s[end] == '.' || s[end] == ',')) end++
            readNumber(s.substring(i, end), style)?.forEach { out += Tok(it.toString()) } ?: return null
            i = end
            // 1.5e30, but not "2e" (twice e)
            if (i < s.length && s[i] == 'e' && Regex("e[+\\-\u2212]?\\d").matchesAt(s, i)) {
                out += Tok("E")
                i++
                if (s[i] == '+') i++ else if (s[i] == '-' || s[i] == MINUS) {
                    out += Tok("-")
                    i++
                }
                while (i < s.length && s[i].isDigit()) out += Tok(s[i++].digitToInt().toString())
            }
            continue
        }
        val hit = PASTED.firstOrNull { s.startsWith(it.first, i) } ?: return null
        out += Tok(hit.second)
        i += hit.first.length
    }
    return out
}

private val PASTED = listOf(
    "arcsin(" to "asin", "arccos(" to "acos", "arctan(" to "atan", "asin(" to "asin", "acos(" to "acos", "atan(" to "atan",
    "sin(" to "sin", "cos(" to "cos", "tan(" to "tan", "ln(" to "ln", "log(" to "log", "abs(" to "abs", "mod" to "mod",
    "sqrt" to "sqrt", "³√" to "cbrt", "√" to "sqrt", "pi" to "pi", "π" to "pi", "e" to "e", "**" to "^", "^" to "^",
    "+" to "+", "-" to "-", "\u2212" to "-", "\u2013" to "-", "*" to "*", "×" to "*", "·" to "*", "/" to "/", "÷" to "/", ":" to "/",
    "(" to "(", ")" to ")", "%" to "%", "!" to "!", "²" to "sq",
)

/** "1.234,5", "1,234.5" and "1234.5" all give 1234.5. A lone separator follows the person's own way to write. */
private fun readNumber(s: String, style: NumberStyle): String? {
    val dot = s.lastIndexOf('.')
    val comma = s.lastIndexOf(',')
    val decimal = when {
        dot >= 0 && comma >= 0 -> if (dot > comma) '.' else ','
        dot < 0 && comma < 0 -> null
        else -> {
            val c = if (dot >= 0) '.' else ','
            val groups = s.split(c)
            when {
                // Several times the same sign: groups of three
                groups.size > 2 -> null
                c == style.decimal -> c
                c == style.group && groups[1].length == 3 && groups[0].length in 1..3 -> null
                else -> c
            }
        }
    }
    val out = StringBuilder()
    s.forEachIndexed { i, c ->
        if (c.isDigit()) out.append(c.digitToInt())
        else if (c == decimal) {
            if (i != s.lastIndexOf(c) || '.' in out) return null
            out.append('.')
        }
    }
    return out.toString().takeIf { it.any(Char::isDigit) }
}
