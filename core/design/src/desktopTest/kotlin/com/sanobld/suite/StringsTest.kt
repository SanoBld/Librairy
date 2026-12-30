package com.sanobld.suite

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The ten languages of the base and of every app have the same texts, with the same {places}. */
class StringsTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }

    @Test
    fun languagesMatch() {
        val folders = listOf(File(root, "core/design")) + File(root, "apps").listFiles().orEmpty().filter { File(it, "app.properties").isFile }
        for (f in folders) {
            val dir = File(f, "src/commonMain/composeResources/files/strings")
            val all = dir.listFiles().orEmpty().filter { it.extension == "json" }.associate { it.nameWithoutExtension to Json.parseToJsonElement(it.readText()).jsonObject }
            assertEquals(setOf("fr", "en", "es", "zh", "pt", "de", "it", "ja", "ru", "ar"), all.keys, dir.path)
            val en = all.getValue("en")
            for ((code, t) in all) {
                val s = t.getValue("s").jsonObject
                assertEquals(en.getValue("s").jsonObject.keys, s.keys, "${dir.path}/$code")
                for ((k, v) in s) {
                    assertTrue(v.jsonPrimitive.content.isNotBlank(), "$code $k is empty")
                    assertEquals(places(en.getValue("s").jsonObject.getValue(k).jsonPrimitive.content), places(v.jsonPrimitive.content), "$code $k")
                }
                val a = t.getValue("a").jsonObject
                assertEquals(en.getValue("a").jsonObject.mapValues { it.value.jsonArray.size }, a.mapValues { it.value.jsonArray.size }, "${dir.path}/$code arrays")
            }
        }
    }

    /** A sentence left in English in another language was added and never translated. */
    @Test
    fun sentencesAreTranslated() {
        val folders = listOf(File(root, "core/design")) + File(root, "apps").listFiles().orEmpty().filter { File(it, "app.properties").isFile }
        for (f in folders) {
            val dir = File(f, "src/commonMain/composeResources/files/strings")
            fun texts(code: String) = Json.parseToJsonElement(File(dir, "$code.json").readText()).jsonObject.getValue("s").jsonObject.mapValues { it.value.jsonPrimitive.content }
            val sentences = texts("en").filterValues { Regex("[A-Za-z]{2,}").findAll(it).count() >= 3 }
            for (code in listOf("fr", "es", "zh", "pt", "de", "it", "ja", "ru", "ar")) {
                val t = texts(code)
                assertEquals(emptyList(), sentences.keys.filter { t[it] == sentences[it] }, "${dir.path}/$code is still in English")
            }
        }
    }

    private fun places(s: String) = Regex("\\{\\w+\\}|%\\d*\\$?[sd]").findAll(s).map { it.value }.sorted().toList()

    /** A text asked by the code and missing from the file would show its key. */
    @Test
    fun everyKeyExists() {
        val base = read(File(root, "core/design"))
        for (f in listOf(File(root, "core/design")) + File(root, "apps").listFiles().orEmpty().filter { File(it, "app.properties").isFile }) {
            val known = base + read(f)
            val used = File(f, "src").walk().filter { it.extension == "kt" && !it.path.contains("Test") }
                .flatMap { Regex("\\btx\\(\"([a-z0-9_]+)\"").findAll(it.readText()).map { m -> "tx_" + m.groupValues[1] } }.toSet()
            assertEquals(emptySet(), used - known, f.path)
        }
    }

    private fun read(f: File) = Json.parseToJsonElement(File(f, "src/commonMain/composeResources/files/strings/en.json").readText()).jsonObject.getValue("s").jsonObject.keys
}
