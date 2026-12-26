package com.sanobld.suite.maps

import com.sanobld.suite.maps.data.Habit
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.learn
import com.sanobld.suite.maps.data.answers
import com.sanobld.suite.maps.map.brandOf
import com.sanobld.suite.maps.map.shape
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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
        for (b in com.sanobld.suite.maps.map.Brands) assertTrue(!b.shape().isEmpty, b.names.first())
        assertTrue(answers("McDonald's", "mcdo"))
        assertTrue(answers("Intermarché", "intermarche"))
    }
}
