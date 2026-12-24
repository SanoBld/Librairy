package com.sanobld.suite.clock

import com.sanobld.suite.clock.model.CityBook
import com.sanobld.suite.clock.model.searchKey
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CitiesTest {
    private val book = runBlocking { CityBook.get() }

    private fun first(text: String, language: String = "fr") = book.search(text, language).firstOrNull()?.let { book.name(it, language) to it.zone }

    @Test
    fun findsInAnyLanguage() {
        assertEquals("Londres" to "Europe/London", first("londres"))
        assertEquals("Londres" to "Europe/London", first("London"))
        assertEquals("London" to "Europe/London", first("Londres", "en"))
        assertEquals("Tokyo" to "Asia/Tokyo", first("東京"))
        assertEquals("Moscou" to "Europe/Moscow", first("Москва"))
        assertEquals("New York" to "America/New_York", first("new y"))
        assertEquals("São Paulo" to "America/Sao_Paulo", first("sao paulo"))
    }

    @Test
    fun forgivesAccentsAndDashes() {
        assertEquals("saint etienne", searchKey(" Saint-Étienne "))
        assertEquals("ёлка".length, searchKey("Ёлка").length)
        assertEquals("lodz", searchKey("Łódź"))
        assertTrue(book.search("saint etienne", "fr").isNotEmpty())
        assertTrue(book.search("reunion", "fr").any { it.country == "RE" })
    }

    @Test
    fun findsByCountry() {
        val japan = book.search("japon", "fr")
        assertTrue(japan.size > 5 && japan.all { it.country == "JP" }, japan.map { it.id }.toString())
        assertEquals("Japon", book.country(japan[0], "fr"))
        assertTrue(book.search("zzzzz", "fr").isEmpty())
        assertTrue(book.search("", "fr").size >= 50)
    }

    @Test
    fun theTableIsSound() {
        assertTrue(book.cities.size > 4000)
        assertEquals(book.cities.size, book.cities.map { it.id }.toSet().size)
        for (c in book.cities) assertTrue(c.lat in -90.0..90.0 && c.lon in -180.0..180.0, c.id)
        assertEquals("Paris", book.name(book.ofZone("Europe/Paris")!!, "fr"))
        for (zone in listOf("Asia/Kathmandu", "Australia/Eucla", "Pacific/Chatham", "Pacific/Kiritimati", "America/St_Johns")) assertTrue(book.ofZone(zone) != null, zone)
    }
}
