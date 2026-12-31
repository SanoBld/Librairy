package com.sanobld.suite.maps.nav

/**
 * What a sentence written for the eye sounds like: "2e sortie" read as written comes out "two e". Ranks, the
 * units of speed and the short forms of street words are written in full before being said.
 */
fun spokenText(text: String, language: String): String {
    val lang = language.take(2)
    var out = text
    when (lang) {
        "fr" -> {
            out = out.replace(FrenchRank) { m ->
                val n = m.groupValues[1].toInt()
                when (val mark = m.groupValues[2].lowercase()) {
                    "er" -> if (n == 1) "premier" else m.value
                    "re", "ère" -> if (n == 1) "première" else m.value
                    "nd" -> if (n == 2) "second" else m.value
                    "nde" -> if (n == 2) "seconde" else m.value
                    else -> FrenchRanks.getOrNull(n - 2)?.takeIf { mark.isNotEmpty() } ?: m.value
                }
            }
            for ((short, full) in FrenchWords) out = out.replace(short, full)
            out = out.replace(Speed, "$1 kilomètres heure")
        }
        "en" -> {
            out = out.replace(EnglishRank) { m -> EnglishRanks.getOrNull(m.groupValues[1].toInt() - 1) ?: m.value }
            out = out.replace(Speed, "$1 kilometres per hour")
        }
        "es", "it", "pt" -> {
            val ranks = if (lang == "es") SpanishRanks else if (lang == "it") ItalianRanks else PortugueseRanks
            out = out.replace(RomanceRank) { m ->
                val rank = ranks.getOrNull(m.groupValues[1].toInt() - 1) ?: return@replace m.value
                // "2.º" is masculine, "2.ª" feminine: only the last letter changes
                if (m.groupValues[2] == "ª") rank.dropLast(1) + "a" else rank
            }
        }
    }
    return out
}

private val FrenchRank = Regex("""\b(\d{1,2})\s?(ère|ème|eme|er|re|nde|nd|e)\b""", RegexOption.IGNORE_CASE)
private val FrenchRanks = listOf(
    "deuxième", "troisième", "quatrième", "cinquième", "sixième", "septième", "huitième", "neuvième", "dixième",
    "onzième", "douzième", "treizième", "quatorzième", "quinzième", "seizième", "dix-septième", "dix-huitième", "dix-neuvième", "vingtième",
)
private val FrenchWords = listOf(
    Regex("""\bAv\.(?=\s)""") to "Avenue", Regex("""\b(Bd|Bvd|Boul\.)(?=\s)\.?""") to "Boulevard",
    Regex("""\bSt(?=[- ]\p{Lu})""") to "Saint", Regex("""\bSte(?=[- ]\p{Lu})""") to "Sainte",
    Regex("""\bPl\.(?=\s)""") to "Place", Regex("""\bRte\b\.?""") to "Route", Regex("""\bfg\b\.?""", RegexOption.IGNORE_CASE) to "faubourg",
)
private val Speed = Regex("""(\d+)\s?km/h""")
private val EnglishRank = Regex("""\b(\d{1,2})(st|nd|rd|th)\b""")
private val EnglishRanks = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth", "eleventh", "twelfth")
private val RomanceRank = Regex("""\b(\d{1,2})\s?\.?(º|ª|°)""")
private val SpanishRanks = listOf("primero", "segundo", "tercero", "cuarto", "quinto", "sexto", "séptimo", "octavo", "noveno", "décimo")
private val ItalianRanks = listOf("primo", "secondo", "terzo", "quarto", "quinto", "sesto", "settimo", "ottavo", "nono", "decimo")
private val PortugueseRanks = listOf("primeiro", "segundo", "terceiro", "quarto", "quinto", "sexto", "sétimo", "oitavo", "nono", "décimo")
