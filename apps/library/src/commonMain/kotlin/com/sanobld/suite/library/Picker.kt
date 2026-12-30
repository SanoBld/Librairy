package com.sanobld.suite.library

import com.sanobld.suite.update.PackageKind
import com.sanobld.suite.update.Release
import com.sanobld.suite.update.ReleaseAsset

/** Finds, among the files of any project, the one this device installs. Projects name their files freely. */
object Picker {
    private val extensions = mapOf(
        PackageKind.Apk to listOf(".apk"),
        PackageKind.WindowsSetup to listOf(".exe", ".msi"),
        PackageKind.Dmg to listOf(".dmg"),
        PackageKind.Deb to listOf(".deb"),
        PackageKind.Rpm to listOf(".rpm"),
    )

    /** Processor a file is made for, from its name. Null: nothing said, or made for all of them. */
    private fun arch(name: String): String? = when {
        Regex("arm64|aarch64|armv8").containsMatchIn(name) -> "arm64"
        Regex("armeabi|armv7|armhf|arm32").containsMatchIn(name) -> "arm"
        Regex("x86[_-]64|x64|amd64|win64").containsMatchIn(name) -> "x64"
        Regex("x86|i[36]86|win32").containsMatchIn(name) -> "x86"
        else -> null
    }

    fun pick(assets: List<ReleaseAsset>, platform: String, kind: PackageKind): ReleaseAsset? {
        val wanted = extensions[kind] ?: return null
        val mine = when {
            platform.endsWith("_arm64") -> "arm64"
            platform.endsWith("_arm") -> "arm"
            platform.endsWith("_x86") -> "x86"
            else -> "x64"
        }
        return assets
            .filter { a -> wanted.any { a.name.lowercase().endsWith(it) } }
            // A file for another processor is never offered
            .filter { arch(it.name.lowercase()).let { a -> a == null || a == mine } }
            .minWithOrNull(
                compareBy<ReleaseAsset> { "debug" in it.name.lowercase() }
                    .thenBy { "portable" in it.name.lowercase() }
                    .thenBy { if (arch(it.name.lowercase()) == mine) 0 else 1 }
                    .thenBy { if (Regex("setup|install|universal").containsMatchIn(it.name.lowercase())) 0 else 1 }
                    .thenBy { it.name.length },
            )
    }

    /** The file of [app] in [release]: the suite names its files exactly, the others are guessed. */
    fun file(app: CatalogApp, release: Release, platform: String, kind: PackageKind): ReleaseAsset? = when {
        kind == PackageKind.None -> null
        app.inSuite -> release.file(app.fileName, platform, kind)
        else -> pick(release.assets, platform, kind)
    }
}
