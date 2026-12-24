package com.sanobld.suite.recorder.data

import com.sanobld.suite.recorder.audio.Keeps
import kotlinx.serialization.Serializable

/** What is known of a recording. Its sound and its levels are in files of the same [id]. */
@Serializable
data class Recording(
    val id: String,
    val title: String,
    /** Start of the recording, in ms since 1970. */
    val createdAt: Long,
    val durationMs: Long,
    val favorite: Boolean = false,
    /** Marked moments, in ms, in order. */
    val markers: List<Long> = emptyList(),
    /** When it went to the bin, or null. */
    val deletedAt: Long? = null,
    val transcript: Transcript? = null,
)

@Serializable
data class Transcript(val language: String, val segments: List<Segment>) {
    val text: String get() = segments.joinToString(" ") { it.text.trim() }

    /** The words that stay after a cut. A sentence cut in two gives two segments. */
    fun cut(keeps: Keeps): Transcript = copy(segments = segments.flatMap { s ->
        val out = ArrayList<Segment>()
        var part = -1
        for (w in s.words()) {
            val middle = (w.start + w.end) / 2
            val at = keeps.map(middle)
            val range = keeps.ranges.indexOfFirst { middle in it }
            if (at == null) {
                part = -1
                continue
            }
            val base = at - middle
            val start = (w.start + base).coerceAtLeast(0)
            val end = (w.end + base).coerceAtMost(keeps.durationMs)
            if (range == part) out[out.lastIndex] = out.last().let { it.copy(end = end, text = it.text + " " + w.text) }
            else out += Segment(start, end, w.text)
            part = range
        }
        out
    })
}

/** A sentence and its place in the sound, in ms. */
@Serializable
data class Segment(val start: Long, val end: Long, val text: String) {
    /** Its words, each with its share of the time: long words last longer. */
    fun words(): List<Segment> {
        val words = text.split(' ', '\n').filter { it.isNotEmpty() }
        val total = words.sumOf { it.length + 1 }.coerceAtLeast(1)
        var seen = 0
        return words.map { w ->
            val a = start + (end - start) * seen / total
            seen += w.length + 1
            Segment(a, start + (end - start) * seen / total, w)
        }
    }
}

private val marks = mapOf(
    'à' to 'a', 'â' to 'a', 'ä' to 'a', 'á' to 'a', 'ã' to 'a', 'å' to 'a', 'ç' to 'c', 'é' to 'e', 'è' to 'e', 'ê' to 'e', 'ë' to 'e',
    'î' to 'i', 'ï' to 'i', 'í' to 'i', 'ì' to 'i', 'ñ' to 'n', 'ô' to 'o', 'ö' to 'o', 'ó' to 'o', 'ò' to 'o', 'õ' to 'o',
    'ù' to 'u', 'û' to 'u', 'ü' to 'u', 'ú' to 'u', 'ÿ' to 'y', 'ё' to 'е', '’' to '\'',
)

/** Lower case, without accents: "Réunion" is found with "reunion". */
fun String.forSearch(): String = lowercase().map { marks[it] ?: it }.joinToString("")

/** A recording found by a search, with the words around the match when it is in the text. */
class Found(val recording: Recording, val excerpt: String? = null, val atMs: Long? = null)

/** Favourites first, then the newest. An empty [query] gives them all. */
fun List<Recording>.search(query: String): List<Found> {
    val q = query.trim().forSearch()
    return sortedWith(compareByDescending<Recording> { it.favorite }.thenByDescending { it.createdAt }).mapNotNull { r ->
        if (q.isEmpty() || q in r.title.forSearch()) return@mapNotNull Found(r)
        val segments = r.transcript?.segments.orEmpty()
        segments.firstOrNull { q in it.text.forSearch() }?.let { s ->
            val at = s.text.forSearch().indexOf(q)
            val from = if (at <= 30) 0 else s.text.indexOf(' ', at - 30).let { if (it < 0 || it > at) at else it + 1 }
            val word = s.words().firstOrNull { q.substringBefore(' ') in it.text.forSearch() }
            Found(r, (if (from > 0) "…" else "") + s.text.substring(from.coerceAtMost(s.text.length)).trim(), word?.start ?: s.start)
        }
    }
}
