package com.sanobld.suite.library

import com.sanobld.suite.update.PackageKind
import com.sanobld.suite.update.Releases
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryTest {
    private val answer = """
        [
         {"tag_name":"v1.3.0-beta","prerelease":true,"draft":false,"html_url":"https://x/beta","body":"","assets":[]},
         {"tag_name":"v2.0.0","prerelease":false,"draft":true,"html_url":"https://x/draft","body":"","assets":[]},
         {"tag_name":"v1.2.0","prerelease":false,"draft":false,"html_url":"https://x/1.2.0","body":"Notes",
          "assets":[{"name":"Horloge-android.apk","browser_download_url":"https://x/h.apk","digest":"sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"}]}
        ]
    """

    @Test
    fun picksTheNewestReleaseOfTheChannel() {
        val releases = Releases.parse(answer)
        assertEquals("1.2.0", Releases.latest(releases, beta = false)?.version)
        assertEquals("1.3.0-beta", Releases.latest(releases, beta = true)?.version)
        assertNull(Releases.latest(emptyList(), beta = true))
    }

    @Test
    fun listsTheVersionsThatHaveTheFile() {
        val releases = Releases.parse(answer)
        assertEquals(listOf("1.2.0"), Releases.history(releases, "Horloge", "android_arm64", PackageKind.Apk).map { it.version })
        // Where nothing installs, every release is listed, newest first
        assertEquals(listOf("1.3.0-beta", "1.2.0"), Releases.history(releases, "Horloge", "ios_arm64", PackageKind.None).map { it.version })
    }

    @Test
    fun comparesVersions() {
        assertTrue(Releases.compare("1.10.0", "1.9.0") > 0)
        assertTrue(Releases.compare("1.0.0", "1.0.0-beta") > 0)
        assertTrue(Releases.compare("1.0.0", "0.0.0-dev.12") > 0)
        assertEquals(0, Releases.compare("v1.2", "1.2.0"))
    }

    @Test
    fun namesTheFilesLikeTheWorkflows() {
        val release = File("../../.github/workflows/release.yml").readText()
        for (end in listOf("-android.apk", "-Setup.exe", "-Setup-arm64.exe", "-linux.deb", "-linux.rpm", "-macos-arm64.dmg", "-macos-x64.dmg")) {
            assertTrue("\$N$end" in release, end)
        }
        assertEquals("Horloge-Setup-arm64.exe", Releases.assetName("Horloge", "windows_arm64", PackageKind.WindowsSetup))
        assertEquals("Horloge-linux-arm64.deb", Releases.assetName("Horloge", "linux_arm64", PackageKind.Deb))
        assertNull(Releases.assetName("Horloge", "ios_arm64", PackageKind.None))
        assertEquals("Horloge-android-arm64.apk", Releases.assetName("Horloge", "android_arm64", PackageKind.Apk))
        assertEquals("Horloge-android.apk", Releases.assetName("Horloge", "android_other", PackageKind.Apk))
    }
}
