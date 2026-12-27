package com.sanobld.suite.maps

import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.map.Glide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlideTest {
    @Test
    fun aCarSlidesFromOnePositionToTheNext() {
        val glide = Glide()
        fun at(point: LatLon, heading: Double, now: Long): Glide.Mark {
            glide.frame(setOf("a"))
            return glide.at("a", point, heading, now)
        }
        val first = LatLon(45.0, 4.0)
        val next = LatLon(45.001, 4.0)
        assertEquals(first, at(first, 350.0, 0).point)
        // Told two seconds later: it sets off from where it was
        assertEquals(first, at(next, 10.0, 2_000).point)
        val half = at(next, 10.0, 3_000)
        assertEquals(45.0005, half.point.lat, 1e-9)
        // Through north, not the long way round
        assertEquals(360.0, half.heading!!, 1e-9)
        assertTrue(glide.moving)
        assertEquals(next, at(next, 10.0, 4_100).point)
        assertFalse(glide.moving)
        // Far away: no slide across the town
        val far = LatLon(45.1, 4.0)
        assertEquals(far, at(far, 10.0, 6_000).point)
    }
}
