package com.sanobld.suite.clock

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AutostartTest {
    @Test
    fun linuxFile() {
        val text = DesktopAutostart.desktopEntry("/opt/Mes applis/100%/horloge")
        assertTrue("Exec=\"/opt/Mes applis/100%%/horloge\" --hidden" in text, text)
    }

    @Test
    fun macFileIsXml() {
        val text = DesktopAutostart.plist("/Applications/A & B.app/Contents/MacOS/Horloge")
        val factory = DocumentBuilderFactory.newInstance().apply { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        val doc = factory.newDocumentBuilder().parse(text.byteInputStream())
        assertEquals("/Applications/A & B.app/Contents/MacOS/Horloge", doc.getElementsByTagName("array").item(0).childNodes.item(0).textContent)
    }

    @Test
    fun windowsFile() {
        val text = DesktopAutostart.regFile("HKEY_CURRENT_USER\\Run", "C:\\Program Files\\Horloge\\Horloge.exe")
        assertTrue("\"Librairy.clock\"=\"\\\"C:\\\\Program Files\\\\Horloge\\\\Horloge.exe\\\" --hidden\"" in text, text)
    }

    @Test
    fun fileComesAndGoes() {
        val file = File.createTempFile("auto", "").apply { delete() }.resolve("a/b.desktop")
        val entry = DesktopAutostart.FileEntry(file, "x")
        assertFalse(entry.exists())
        entry.add()
        assertTrue(entry.exists())
        entry.remove()
        assertFalse(entry.exists())
    }
}
