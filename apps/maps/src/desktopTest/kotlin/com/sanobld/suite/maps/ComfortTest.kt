package com.sanobld.suite.maps

import com.sanobld.suite.maps.data.EventKind
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.Step
import com.sanobld.suite.maps.data.Turn
import com.sanobld.suite.maps.data.parseCalming
import com.sanobld.suite.maps.data.sketch
import com.sanobld.suite.maps.ui.due
import com.sanobld.suite.maps.ui.shortName
import com.sanobld.suite.maps.ui.shortText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ComfortTest {
    /** Two loops reading the same frames of a 60 Hz screen, started apart, draw on the same ones: 30 a second. */
    @Test
    fun halfTheFramesForBothLoops() {
        val gap = 1_000_000_000L / 30
        val frames = (0 until 60).map { 5_000_000_000L + it * 16_666_667L }
        fun drawn(from: Int): Set<Long> {
            var last = -1L
            return frames.drop(from).filter { now -> due(now, last, gap).also { if (it) last = now } }.toSet()
        }
        val both = drawn(0) + drawn(1)
        assertTrue(both.size in 30..32, "drawn ${both.size}")
    }

    @Test
    fun bumpsAndCrossingsAreRead() {
        val found = parseCalming("""{"elements":[{"type":"node","lat":45.1,"lon":4.2,"tags":{"traffic_calming":"table"}},{"type":"node","lat":45.2,"lon":4.3,"tags":{"railway":"level_crossing"}}]}""")
        assertEquals(listOf(EventKind.Bump, EventKind.Crossing), found.map { it.kind })
        assertEquals(emptyList(), parseCalming("busy"))
    }

    /** A straight road is told by its ends and a few points, not by every one. */
    @Test
    fun aRouteIsSketched() {
        val line = (0..1000).map { LatLon(45.0 + it * 0.0001, 4.0) }
        val short = sketch(line)
        assertTrue(short.size < 60)
        assertEquals(line.first(), short.first())
        assertEquals(line.last(), short.last())
    }

    @Test
    fun theBannerSaysLittle() {
        val exit = { n: Int -> "Sortie $n" }
        assertEquals("Rue Paul Bert", shortText(Step(Turn.Right, "Tournez à droite sur Rue Paul Bert.", "Rue Paul Bert", 0), exit))
        assertEquals("Sortie 2 · N6", shortText(Step(Turn.Roundabout, "Au rond-point…", "N6", 0, exit = 2), exit))
        assertEquals("Vous êtes arrivé", shortText(Step(Turn.Arrive, "Vous êtes arrivé.", "", 0), exit))
        assertEquals("Léa", shortName("Léa Martin-Dupont"))
    }
}
