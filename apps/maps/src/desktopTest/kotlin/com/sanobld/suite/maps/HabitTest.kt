package com.sanobld.suite.maps

import com.sanobld.suite.maps.data.parseThumbnail
import com.sanobld.suite.maps.data.Habit
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.learn
import com.sanobld.suite.maps.data.answers
import com.sanobld.suite.maps.map.brandOf
import com.sanobld.suite.maps.map.shape
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.data.climbOf
import com.sanobld.suite.maps.data.kcal
import com.sanobld.suite.maps.data.parseBikeNetwork
import com.sanobld.suite.maps.data.parseStations
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class HabitTest {
    private fun line(lon: (Int) -> Double) = (0..40).map { LatLon(45.0 + it * 0.0009, lon(it)) }
    private val proposed = line { 4.0 }
    private val mine = line { if (it in 10..30) 4.004 else 4.0 }

    /** Another way taken twice is remembered; the proposed one again wears it out. */
    @Test
    fun aWayTakenTwiceIsLearnt() {
        val once = learn(emptyList(), mine, proposed.last(), proposed)
        assertEquals(1, once.single().times)
        assertTrue(once.single().via.all { it.lon > 4.003 })
        val twice = learn(once, mine, proposed.last(), proposed)
        assertEquals(2, twice.single().times)
        assertEquals(1, learn(twice, proposed, proposed.last(), proposed).single().times)
        assertEquals(emptyList<Habit>(), learn(once, proposed, proposed.last(), proposed))
    }

    /** Shop fronts are known by their names, however written; every logo can be drawn. */
    @Test
    fun brandsAndWords() {
        for (name in listOf("McDonald's", "E.Leclerc Drive", "Leroy Merlin Lyon", "Intermarché Super", "H&M")) assertNotNull(brandOf(name, "supermarket").takeIf { name != "H&M" } ?: brandOf(name, "shop"), name)
        assertNull(brandOf("Jet Set", "bar"))
        assertNull(brandOf("Boulangerie Martin", "bakery"))
        // Paths need the graphics of the system, which a window of test sets up
        runDesktopComposeUiTest { for (b in com.sanobld.suite.maps.map.Brands) assertTrue(!b.shape().isEmpty, b.names.first()) }
        assertTrue(answers("McDonald's", "mcdo"))
        assertTrue(answers("Intermarché", "intermarche"))
    }

    /** Only the page of the place itself lends it a picture. */
    @Test
    fun thumbnails() {
        val json = """{"query":{"pages":{"1":{"title":"Tour Eiffel","thumbnail":{"source":"a.jpg"}},"2":{"title":"Champ-de-Mars","thumbnail":{"source":"b.jpg"}}}}}"""
        assertEquals("a.jpg", parseThumbnail(json, "La Tour Eiffel"))
        assertNull(parseThumbnail(json, "Boulangerie de la Tour"))
    }

    @Test
    fun climbAndBikes() {
        val climb = climbOf(listOf(100.0, 101.0, 99.0, 120.0, 90.0))
        assertEquals(20, climb.up)
        assertEquals(30, climb.down)
        assertTrue(kcal(Travel.Walk, 3600.0, 0) in 240..250)
        val here = LatLon(45.76, 4.83)
        val networks = """{"networks":[{"id":"velov","location":{"latitude":45.764,"longitude":4.835}},{"id":"far","location":{"latitude":24.0,"longitude":54.0}}]}"""
        assertEquals("velov", parseBikeNetwork(networks, here))
        assertNull(parseBikeNetwork(networks, LatLon(0.0, 0.0)))
        val stations = parseStations("""{"network":{"stations":[{"name":"A","latitude":45.75,"longitude":4.83,"free_bikes":3,"empty_slots":7}]}}""", here)
        assertEquals("3 🚲", stations.single().note)
    }
}
