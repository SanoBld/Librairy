package com.sanobld.suite.library

import com.sanobld.suite.update.UpdatePlatform
import java.awt.Desktop
import java.io.File
import java.util.concurrent.TimeUnit

/** Where each system notes what the installers of the suite put there. */
actual object Installed {
    private val os = System.getProperty("os.name").lowercase()
    private val windows = os.contains("win")
    private val mac = os.contains("mac")

    private fun run(vararg command: String): String? = try {
        val process = ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val out = process.inputStream.bufferedReader().readText()
        if (process.waitFor(10, TimeUnit.SECONDS) && process.exitValue() == 0) out.trim() else null
    } catch (_: Exception) {
        null
    }

    /** A value of the uninstall entry Inno Setup writes (per user first, then for all users). */
    private fun registry(app: CatalogApp, value: String): String? {
        if (app.windowsUuid.isEmpty()) return null
        val key = "\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\{${app.windowsUuid}}_is1"
        return listOf("HKCU", "HKLM").firstNotNullOfOrNull { hive ->
            run("reg", "query", hive + key, "/v", value)
                ?.lineSequence()?.firstOrNull { it.trim().startsWith(value) }
                ?.trim()?.removePrefix(value)?.trim()?.substringAfter(' ')?.trim()?.ifEmpty { null }
        }
    }

    private fun bundle(app: CatalogApp) = File("/Applications/${app.fileName}.app")

    private fun linuxFolder(app: CatalogApp) = File("/opt/${app.linuxPackage}")

    private fun linuxProgram(app: CatalogApp) = File(linuxFolder(app), "bin/${app.fileName}").let {
        // LastStats names its program in lower case
        if (it.exists()) it else File(linuxFolder(app), "bin/${app.linuxPackage}")
    }

    actual fun version(app: CatalogApp): String? = when {
        windows -> registry(app, "DisplayVersion")
        mac -> bundle(app).resolve("Contents/Info.plist").takeIf { it.isFile }?.let {
            Regex("<key>CFBundleShortVersionString</key>\\s*<string>([^<]+)</string>").find(it.readText())?.groupValues?.get(1)
        }
        app.linuxPackage.isEmpty() || !linuxProgram(app).exists() -> null
        // "1.2.0-1": the part after the dash is the release of the package, not of the app
        else -> (
            run("dpkg-query", "-W", "-f=\${Version}", app.linuxPackage)
                ?: run("rpm", "-q", "--qf", "%{VERSION}", app.linuxPackage)
            )?.substringBefore('-')
    }

    actual fun open(app: CatalogApp) {
        runCatching {
            when {
                windows -> registry(app, "InstallLocation")?.let { ProcessBuilder(File(it, "${app.fileName}.exe").path).start() }
                mac -> ProcessBuilder("open", bundle(app).path).start()
                else -> ProcessBuilder(linuxProgram(app).path).start()
            }
        }
    }

    // Only what Librairy knows how to find. It never removes itself.
    actual fun canUninstall(app: CatalogApp): Boolean =
        app.id != "library" && (if (windows) app.windowsUuid.isNotEmpty() else app.fileName.isNotEmpty() && app.linuxPackage.isNotEmpty())

    actual val confirmsUninstall: Boolean get() = false

    actual fun uninstall(app: CatalogApp) {
        runCatching {
            when {
                windows -> registry(app, "UninstallString")?.let { ProcessBuilder(it.trim('"')).start() }
                mac -> Desktop.getDesktop().moveToTrash(bundle(app))
                // The system asks for the password before anything is removed
                File("/usr/bin/dpkg").exists() -> ProcessBuilder("pkexec", "apt-get", "remove", "-y", app.linuxPackage).start()
                else -> ProcessBuilder("pkexec", "dnf", "remove", "-y", app.linuxPackage).start()
            }
        }
    }

    private fun folderSize(folder: File): Long? =
        folder.takeIf { it.isDirectory }?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() }

    actual fun size(app: CatalogApp): Long? = when {
        // "0x1a2b", in kilobytes
        windows -> registry(app, "EstimatedSize")?.removePrefix("0x")?.toLongOrNull(16)?.times(1024)
        mac -> folderSize(bundle(app))
        app.linuxPackage.isEmpty() -> null
        else -> folderSize(linuxFolder(app))
    }

    actual val hasDetails: Boolean get() = false
    actual fun details(app: CatalogApp) {}
    actual fun packageOf(path: String): String? = null
}

actual object Downloads {
    private val folder get() = File(UpdatePlatform.downloadDir())

    actual fun size(): Long = folder.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    actual fun free(): Long? = File(System.getProperty("user.home")).usableSpace.takeIf { it > 0 }

    actual fun clear() {
        folder.deleteRecursively()
    }
}
