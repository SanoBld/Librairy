package com.sanobld.suite.library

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
        val key = "\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\{${app.windowsUuid}}_is1"
        return listOf("HKCU", "HKLM").firstNotNullOfOrNull { hive ->
            run("reg", "query", hive + key, "/v", value)
                ?.lineSequence()?.firstOrNull { it.trim().startsWith(value) }
                ?.substringAfter("REG_SZ", "")?.trim()?.ifEmpty { null }
        }
    }

    private fun bundle(app: CatalogApp) = File("/Applications/${app.fileName}.app")

    private fun linuxProgram(app: CatalogApp) = File("/opt/librairy-${app.id}/bin/${app.fileName}")

    actual fun version(app: CatalogApp): String? = when {
        windows -> registry(app, "DisplayVersion")
        mac -> bundle(app).resolve("Contents/Info.plist").takeIf { it.isFile }?.let {
            Regex("<key>CFBundleShortVersionString</key>\\s*<string>([^<]+)</string>").find(it.readText())?.groupValues?.get(1)
        }
        !linuxProgram(app).exists() -> null
        // "1.2.0-1": the part after the dash is the release of the package, not of the app
        else -> (
            run("dpkg-query", "-W", "-f=\${Version}", "librairy-${app.id}")
                ?: run("rpm", "-q", "--qf", "%{VERSION}", "librairy-${app.id}")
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

    actual val canUninstall: Boolean get() = false
    actual fun uninstall(app: CatalogApp) {}
}
