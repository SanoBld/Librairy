package com.sanobld.suite.library

import com.sanobld.suite.update.PackageKind
import com.sanobld.suite.update.ReleaseAsset
import com.sanobld.suite.update.Releases
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SourcesTest {
    private fun assets(vararg names: String) = names.map { ReleaseAsset(it, "https://x/$it", 1, null) }

    // The files of a LastStats release, as its workflow names them
    private val lastStats = assets(
        "app-universal-release.apk", "app-arm64-v8a-release.apk", "app-armeabi-v7a-release.apk", "app-x86_64-release.apk",
        "LastStats-Setup.exe", "LastStats-Setup-arm64.exe", "laststats-windows.zip",
        "laststats-linux.deb", "laststats-linux-arm64.deb", "laststats-linux.rpm", "laststats-linux-arm64.rpm",
        "LastStats-macos-arm64.dmg", "LastStats-macos-x64.dmg",
    )

    @Test
    fun picksTheFileOfTheDevice() {
        fun pick(platform: String, kind: PackageKind) = Picker.pick(lastStats, platform, kind)?.name
        assertEquals("app-arm64-v8a-release.apk", pick("android_arm64", PackageKind.Apk))
        assertEquals("app-armeabi-v7a-release.apk", pick("android_arm", PackageKind.Apk))
        assertEquals("app-x86_64-release.apk", pick("android_x64", PackageKind.Apk))
        assertEquals("LastStats-Setup.exe", pick("windows_x64", PackageKind.WindowsSetup))
        assertEquals("LastStats-Setup-arm64.exe", pick("windows_arm64", PackageKind.WindowsSetup))
        assertEquals("laststats-linux.deb", pick("linux_x64", PackageKind.Deb))
        assertEquals("laststats-linux-arm64.rpm", pick("linux_arm64", PackageKind.Rpm))
        assertEquals("LastStats-macos-x64.dmg", pick("macos_x64", PackageKind.Dmg))
        assertNull(pick("ios_arm64", PackageKind.None))
        // Never the file of another processor
        assertNull(Picker.pick(assets("tool-x86_64.apk"), "android_arm64", PackageKind.Apk))
    }

    @Test
    fun readsWhatIsPasted() {
        assertEquals(Source(SourceKind.GitHub, "SanoBld/LastStats"), Sources.read("https://github.com/SanoBld/LastStats/releases/latest"))
        assertEquals(Source(SourceKind.GitHub, "ImranR98/Obtainium"), Sources.read("ImranR98/Obtainium"))
        assertEquals(Source(SourceKind.GitLab, "group/sub/app"), Sources.read("gitlab.com/group/sub/app/-/releases"))
        assertEquals(Source(SourceKind.Codeberg, "a/b"), Sources.read("https://codeberg.org/a/b.git"))
        assertEquals(Source(SourceKind.FDroid, "org.fdroid.fdroid"), Sources.read("https://f-droid.org/en/packages/org.fdroid.fdroid/"))
        assertEquals(SourceKind.Link, Sources.read("https://example.org/files/app.apk")?.kind)
        assertNull(Sources.read("notes"))
        assertNull(Sources.read("my notes app"))
        assertNull(Sources.read("https://github.com/../x"))
    }

    @Test
    fun anAppReleasedAloneHasItsOwnVersion() {
        val releases = Releases.parse(
            """[
             {"tag_name":"clock-v1.2.0","assets":[{"name":"Horloge-android.apk","browser_download_url":"https://x/h"}]},
             {"tag_name":"v1.1.0","assets":[{"name":"Horloge-android.apk","browser_download_url":"https://x/h"},
                                            {"name":"Map-android.apk","browser_download_url":"https://x/m"}]}
            ]""",
        )
        fun latest(app: String) = Releases.latestOf(releases, app, "android_other", PackageKind.Apk, beta = false)?.version
        assertEquals("1.2.0", latest("Horloge"))
        assertEquals("1.1.0", latest("Map"))
    }

    @Test
    fun readsTheOtherSources() {
        val gitlab = Sources.gitlab(
            """[{"tag_name":"v3.0","released_at":"2026-01-02T00:00:00Z","assets":{"links":[{"name":"Android app","url":"https://x/a/app-3.0.apk"}]}}]""",
        )
        assertEquals("3.0", gitlab.single().version)
        assertEquals("app-3.0.apk", gitlab.single().assets.single().name)
        val fdroid = Sources.fdroid("a.b", """{"suggestedVersionCode":2,"packages":[{"versionName":"1.1","versionCode":3},{"versionName":"1.0","versionCode":2}]}""")
        assertEquals("1.0", Releases.latest(fdroid, beta = false)?.version)
        assertEquals("https://f-droid.org/repo/a.b_2.apk", fdroid.last().assets.single().url)
    }

    @Test
    fun keepsWhatWasAdded() {
        val apps = listOf(added(Source(SourceKind.GitHub, "a/b"), "b", "B", "a.b.c"), added(Source(SourceKind.FDroid, "d.e"), "d", "", downloaded = "1.0"))
        assertEquals(apps, readAdded(writeAdded(apps)))
        assertEquals(emptyList(), readAdded("not json"))
    }
}
