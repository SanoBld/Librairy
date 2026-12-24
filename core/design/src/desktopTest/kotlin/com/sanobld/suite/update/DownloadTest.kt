package com.sanobld.suite.update

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadTest {
    // SHA-256 of "abc", as GitHub writes it in "digest"
    private val asset = ReleaseAsset("Horloge-android.apk", "https://x/h.apk", 3, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")

    @Test
    fun refusesADamagedFile() {
        val file = File.createTempFile("update", ".apk").apply { deleteOnExit() }
        file.writeText("abc")
        assertTrue(ReleaseSource.matches(file.path, asset))
        file.writeText("abd")
        assertFalse(ReleaseSource.matches(file.path, asset))
        file.writeText("abcd")
        assertFalse(ReleaseSource.matches(file.path, asset))
    }
}
