package com.sanobld.suite.update

import com.sanobld.suite.core.appDataDirectory
import com.sanobld.suite.core.platformKey
import java.awt.Desktop
import java.io.File
import kotlin.system.exitProcess

actual object UpdatePlatform {
    private val os = System.getProperty("os.name").lowercase()

    // Set by the packaged app (build-logic/suite.desktop)
    actual fun fileName(): String? = System.getProperty("suite.fileName")

    /** Where this program runs from. */
    private val program: String get() = ProcessHandle.current().info().command().orElse("")

    actual fun selfKind(): PackageKind = when {
        // Only the installed copy is updated in place: a portable zip or an AppImage goes to the release page
        os.contains("win") -> if (File(program).parentFile?.resolve("unins000.exe")?.exists() == true) PackageKind.WindowsSetup else PackageKind.None
        os.contains("mac") -> if (program.contains(".app/Contents/")) PackageKind.Dmg else PackageKind.None
        System.getenv("APPIMAGE") == null && program.startsWith("/opt/") -> systemKind()
        else -> PackageKind.None
    }

    actual fun systemKind(): PackageKind = when {
        os.contains("win") -> PackageKind.WindowsSetup
        os.contains("mac") -> PackageKind.Dmg
        File("/usr/bin/dpkg").exists() -> PackageKind.Deb
        File("/usr/bin/rpm").exists() -> PackageKind.Rpm
        else -> PackageKind.None
    }

    actual fun portableName(app: String): String? {
        val arm = platformKey().endsWith("_arm64")
        val suffix = if (arm) "-arm64" else ""
        return when {
            os.contains("win") -> "$app-windows$suffix.zip"
            os.contains("mac") -> "$app-macos-${if (arm) "arm64" else "x64"}.zip"
            System.getenv("APPIMAGE") != null -> "$app-linux$suffix.AppImage"
            else -> "$app-linux$suffix.zip"
        }
    }

    actual fun downloadDir(): String = File(appDataDirectory(), "update").absolutePath

    actual fun install(path: String, kind: PackageKind, update: Boolean, self: Boolean): InstallResult = try {
        if (kind == PackageKind.WindowsSetup) {
            // An update runs by itself and opens the app again; a first install shows its pages
            val quiet = if (update) listOf("/SILENT", "/SUPPRESSMSGBOXES", "/CLOSEAPPLICATIONS") else emptyList()
            // A .msi (other projects of Librairy) is not a program: Windows Installer opens it
            val command = if (path.endsWith(".msi", ignoreCase = true)) listOf("msiexec", "/i", path) else listOf(path) + quiet
            ProcessBuilder(command).start()
            if (self) exitProcess(0)
        } else if (os.contains("mac")) {
            Desktop.getDesktop().open(File(path))
        } else {
            // The software centre of the system takes the package from here
            ProcessBuilder("xdg-open", path).start()
        }
        InstallResult.Started
    } catch (_: Exception) {
        InstallResult.Failed
    }

    actual val canNotify: Boolean get() = false
    actual fun requestNotificationPermission() {}
    actual fun schedule(on: Boolean) {}
    actual fun notify(title: String, text: String) {}
}
