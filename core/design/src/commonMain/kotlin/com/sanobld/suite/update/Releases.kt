package com.sanobld.suite.update

import com.sanobld.suite.core.asArray
import com.sanobld.suite.core.asItems
import com.sanobld.suite.core.asObject
import com.sanobld.suite.core.bool
import com.sanobld.suite.core.get
import com.sanobld.suite.core.long
import com.sanobld.suite.core.parseJson
import com.sanobld.suite.core.text

/** One file of a release. [sha256] is the checksum GitHub computed for it, when it gives one. */
data class ReleaseAsset(val name: String, val url: String, val size: Long, val sha256: String?)

/** One release. A tag is "v1.2.0" (the whole suite) or "clock-v1.2.0" (one app). */
data class Release(val version: String, val pageUrl: String, val notes: String, val beta: Boolean, val assets: List<ReleaseAsset>, val date: String = "") {
    fun asset(name: String?): ReleaseAsset? = assets.firstOrNull { it.name == name }

    /** The file of [app] for this system and processor. Android falls back to the APK that runs on every phone. */
    fun file(app: String, platform: String, kind: PackageKind): ReleaseAsset? =
        asset(Releases.assetName(app, platform, kind)) ?: if (kind == PackageKind.Apk) asset("$app-android.apk") else null
}

/** The kind of file a system installs. [None]: nothing is installed here, the release page is opened. */
enum class PackageKind { Apk, WindowsSetup, Dmg, Deb, Rpm, None }

object Releases {
    /** Reads the answer of GitHub's "list releases". Drafts are left out. Throws when it is not that list. */
    fun parse(json: String): List<Release> {
        val list = requireNotNull(parseJson(json).asArray()) { "not a list of releases" }
        return list.mapNotNull { it.asObject() }.filter { !it["draft"].bool() }.map { r ->
            Release(
                version = versionOf(r["tag_name"].text()),
                pageUrl = r["html_url"].text(),
                notes = r["body"].text(),
                beta = r["prerelease"].bool(),
                date = r["published_at"].text().take(10),
                assets = r["assets"].asItems().map { a ->
                    ReleaseAsset(
                        name = a["name"].text(),
                        url = a["browser_download_url"].text(),
                        size = a["size"].long(),
                        sha256 = a["digest"].text().takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
                    )
                },
            )
        }
    }

    /** "v1.2.0" and "clock-v1.2.0" are version 1.2.0. */
    fun versionOf(tag: String): String = Regex("""^(?:[A-Za-z]+[-_])?[vV]?(\d.*)$""").find(tag)?.groupValues?.get(1) ?: tag

    /**
     * The newest release that has [app]'s file for this system: an app can be released alone, so the newest
     * release of the project is not always the newest of this app.
     */
    fun latestOf(releases: List<Release>, app: String, platform: String, kind: PackageKind, beta: Boolean): Release? =
        latest(history(releases, app, platform, kind), beta)

    /** The highest version, pre-releases included only with [beta]. */
    fun latest(releases: List<Release>, beta: Boolean): Release? =
        releases.filter { beta || !it.beta }.maxWithOrNull { a, b -> compare(a.version, b.version) }

    /** Every release that has [app]'s file for this system (all of them where nothing installs), newest first. */
    fun history(releases: List<Release>, app: String, platform: String, kind: PackageKind): List<Release> {
        val name = assetName(app, platform, kind)
        return releases
            .filter { r -> if (name == null) r.assets.any { it.name.startsWith("$app-") } else r.file(app, platform, kind) != null }.sortedWith { a, b -> compare(b.version, a.version) }
    }

    /** Compares "1.2.3" versions. A pre-release ("1.2.3-beta") is lower than its release. */
    fun compare(a: String, b: String): Int {
        fun numbers(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val x = numbers(a)
        val y = numbers(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        val pa = a.substringAfter('-', "")
        val pb = b.substringAfter('-', "")
        return when {
            pa == pb -> 0
            pa.isEmpty() -> 1
            pb.isEmpty() -> -1
            else -> pa.compareTo(pb)
        }
    }

    /** Name of the file of an app for a system, as .github/workflows write them. */
    fun assetName(app: String, platform: String, kind: PackageKind): String? {
        val arm = platform.endsWith("_arm64")
        return when (kind) {
            PackageKind.Apk -> when (platform) {
                "android_arm64" -> "$app-android-arm64.apk"
                "android_arm" -> "$app-android-armv7.apk"
                "android_x64" -> "$app-android-x86_64.apk"
                else -> "$app-android.apk"
            }
            PackageKind.WindowsSetup -> if (arm) "$app-Setup-arm64.exe" else "$app-Setup.exe"
            PackageKind.Dmg -> if (arm) "$app-macos-arm64.dmg" else "$app-macos-x64.dmg"
            PackageKind.Deb -> if (arm) "$app-linux-arm64.deb" else "$app-linux.deb"
            PackageKind.Rpm -> if (arm) "$app-linux-arm64.rpm" else "$app-linux.rpm"
            PackageKind.None -> null
        }
    }
}
