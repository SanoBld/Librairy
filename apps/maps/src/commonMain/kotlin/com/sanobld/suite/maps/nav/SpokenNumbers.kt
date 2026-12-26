package com.sanobld.suite.maps.nav

/**
 * The natural voices stumble on digits in Arabic and Chinese: their numbers are written in words before being
 * said. Other languages are left as they are.
 */
fun spokenNumbers(text: String, language: String): String = when (language.take(2)) {
    "zh" -> Number.replace(text) { m -> chinese(m, text) }
    "ar" -> Number.replace(text) { m -> arabic(m, text) }
    else -> text
}

/** Western or Arabic-Indic digits, with a decimal part. */
private val Number = Regex("""[0-9٠-٩]+([.,٫][0-9٠-٩]+)?""")

private fun digit(c: Char) = if (c in '٠'..'٩') c - '٠' else c - '0'

private const val HAN = "零一二三四五六七八九"

private fun chinese(m: MatchResult, text: String): String {
    val (whole, part) = split(m.value) ?: return m.value
    // "Number two" (第二) keeps 二; a quantity of two is 两
    val ordinal = text.getOrNull(m.range.first - 1) == '第'
    val said = if (whole == 2 && part.isEmpty() && !ordinal) "两" else hanWhole(whole)
    return if (part.isEmpty()) said else said + "点" + part.map { HAN[digit(it)] }.joinToString("")
}

private fun hanWhole(n: Int): String {
    if (n < 10) return HAN[n].toString()
    if (n < 20) return "十" + if (n == 10) "" else HAN[n % 10].toString()
    val out = StringBuilder()
    var rest = n
    var gap = false
    for ((size, sign) in listOf(10000 to "万", 1000 to "千", 100 to "百", 10 to "十", 1 to "")) {
        val d = rest / size
        rest %= size
        if (d == 0) {
            gap = out.isNotEmpty()
            continue
        }
        if (gap) out.append('零')
        gap = false
        out.append(if (size == 10000) hanWhole(d) else if (d == 2 && size >= 1000) "两" else HAN[d].toString()).append(sign)
    }
    return out.toString()
}

private val Units = listOf("صفر", "واحد", "اثنين", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة", "عشرة", "أحد عشر", "اثني عشر",
    "ثلاثة عشر", "أربعة عشر", "خمسة عشر", "ستة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر")
private val Tens = listOf("", "", "عشرين", "ثلاثين", "أربعين", "خمسين", "ستين", "سبعين", "ثمانين", "تسعين")
private val Hundreds = listOf("", "مئة", "مئتين", "ثلاثمئة", "أربعمئة", "خمسمئة", "ستمئة", "سبعمئة", "ثمانمئة", "تسعمئة")
private val Ranks = listOf("", "الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر")

private fun arabic(m: MatchResult, text: String): String {
    val (whole, part) = split(m.value) ?: return m.value
    // An exit is named by its rank: "the second exit"
    if (part.isEmpty() && whole in 1..10 && text.take(m.range.first).trimEnd().endsWith("المخرج")) return Ranks[whole]
    val said = arabicWhole(whole)
    return if (part.isEmpty()) said else said + " فاصلة " + part.map { Units[digit(it)] }.joinToString(" ")
}

private fun arabicWhole(n: Int): String {
    if (n < 20) return Units[n]
    if (n < 100) return if (n % 10 == 0) Tens[n / 10] else Units[n % 10] + " و" + Tens[n / 10]
    if (n < 1000) return Hundreds[n / 100] + if (n % 100 == 0) "" else " و" + arabicWhole(n % 100)
    val thousands = n / 1000
    val head = when (thousands) {
        1 -> "ألف"
        2 -> "ألفين"
        in 3..10 -> Units[thousands] + " آلاف"
        else -> arabicWhole(thousands) + " ألف"
    }
    return head + if (n % 1000 == 0) "" else " و" + arabicWhole(n % 1000)
}

/** The whole part and the digits after the point; null for a number too long to be a distance or a time. */
private fun split(value: String): Pair<Int, String>? {
    val cut = value.indexOfFirst { it == '.' || it == ',' || it == '٫' }
    val head = if (cut < 0) value else value.take(cut)
    if (head.length > 6) return null
    return head.fold(0) { n, c -> n * 10 + digit(c) } to if (cut < 0) "" else value.substring(cut + 1)
}
