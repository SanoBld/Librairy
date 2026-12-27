package com.sanobld.suite.maps

import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.nav.Car
import com.sanobld.suite.maps.nav.Here
import com.sanobld.suite.maps.nav.carMessage
import com.sanobld.suite.maps.nav.heard
import com.sanobld.suite.maps.nav.newCode
import com.sanobld.suite.maps.nav.readCode
import com.sanobld.suite.maps.nav.sameWay
import com.sanobld.suite.maps.nav.wayMessage
import com.sanobld.suite.maps.nav.writtenCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConvoyTest {
    private val road = (0..40).map { LatLon(45.75 + it * 0.001, 4.85) }

    @Test
    fun codesAreReadHoweverTheyAreTyped() {
        val code = newCode()
        assertEquals(code, readCode(writtenCode(code).lowercase()))
        assertNull(readCode("ABC"))
        assertNull(readCode("OOOO-1111"))
    }

    @Test
    fun carsComeMoveAndGo() {
        var cars = emptyList<Car>()
        cars = heard(cars, wayMessage("a", road), "me")
        cars = heard(cars, carMessage("a", "Sam", Here(road[3], 0.0, "Gare", road)), "me")
        cars = heard(cars, carMessage("b", "Alex", Here(road[1], null, "", emptyList())), "me")
        assertEquals(listOf("Sam" to 0, "Alex" to 1), cars.map { it.name to it.colour })
        assertEquals(road.size, cars[0].way.size)
        // One's own words, and nonsense, change nothing
        assertEquals(cars, heard(cars, carMessage("me", "Moi", Here(road[0], null, "", emptyList())), "me"))
        assertEquals(cars, heard(cars, "{\"t\":\"car\",\"id\":\"c\",\"name\":\"X\",\"lat\":999,\"lon\":0}", "me"))
        assertEquals(cars, heard(cars, "not json", "me"))
        assertEquals(listOf("Alex"), heard(cars, "{\"t\":\"gone\",\"id\":\"a\"}", "me").map { it.name })
    }

    @Test
    fun theSameWayIsTold() {
        assertTrue(sameWay(road, road.drop(10)))
        assertFalse(sameWay(road, road.map { LatLon(it.lat, it.lon + 0.01) }))
    }
}
