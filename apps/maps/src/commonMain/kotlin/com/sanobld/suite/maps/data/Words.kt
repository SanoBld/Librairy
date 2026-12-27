package com.sanobld.suite.maps.data

private const val ACCENTED = "àáâãäåçèéêëìíîïñòóôõöøùúûüýÿ"
private const val PLAIN = "aaaaaaceeeeiiiinoooooouuuuyy"

/** Small letters without accents: "Intermarché" and "intermarche" are the same word. */
fun folded(text: String): String = buildString {
    for (c in text.lowercase()) {
        val i = ACCENTED.indexOf(c)
        append(if (i >= 0) PLAIN[i] else c)
    }
}

/** The words of a name; apostrophes and "&" join what they hold: "McDonald's" is one word, "H&M" too. */
fun words(text: String): List<String> = folded(text).replace("'", "").replace("’", "").replace("&", "").split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

/** Whether [name] answers to what was typed, however it was written. */
fun answers(name: String, typed: String): Boolean {
    val wanted = words(typed).joinToString("")
    return wanted.length >= 2 && words(name).joinToString("").contains(wanted)
}
