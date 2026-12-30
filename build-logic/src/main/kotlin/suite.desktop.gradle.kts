import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.time.Year

// The Windows, Linux and macOS shell of one app (apps/<id>/desktop).
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

val info = appInfo

// Installers need a plain x.y.z with a major version of 1 or more.
val packageVersionName: String = suiteVersionName.substringBefore('-').let { v ->
    if (Regex("\\d+\\.\\d+\\.\\d+").matches(v) && !v.startsWith("0.")) v else "1.0.0"
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    add("implementation", project(":apps:${info.id}"))
    add("implementation", compose.desktop.currentOs)
}

compose.desktop {
    application {
        mainClass = "${info.packageName}.desktop.MainKt"
        // Lower idle memory: G1 hands unused heap back to the system
        // The name of this app in the files of a release, for its updates
        jvmArgs += "-Dsuite.fileName=${info.name}"
        jvmArgs += listOf(
            "-XX:+UseG1GC",
            "-XX:MinHeapFreeRatio=10",
            "-XX:MaxHeapFreeRatio=30",
            "-XX:G1PeriodicGCInterval=60000",
        )

        nativeDistributions {
            // Windows: the installer is made with Inno Setup (desktop/installer.iss), not jpackage
            targetFormats(TargetFormat.Dmg, TargetFormat.Deb, TargetFormat.Rpm)
            packageName = info.name
            packageVersion = packageVersionName
            description = info.description
            vendor = "SanoBld"
            copyright = "Copyright \u00A9 ${Year.now().value} SanoBld. Free software under the GNU GPL v3."
            licenseFile.set(rootProject.file("LICENSE"))
            // jdk.localedata: without it Java only knows English, and a French computer gets "1.5" and "2026-12-30"
            modules("java.instrument", "java.management", "java.naming", "java.sql", "jdk.unsupported", "jdk.localedata")
            // Screen readers of Windows; this module only exists there
            if (System.getProperty("os.name").startsWith("Windows")) modules("jdk.accessibility")

            windows {
                iconFile.set(project.file("icons/icon.ico"))
                menuGroup = "Librairy"
                // Same id as the Inno Setup installer, so both update one entry
                upgradeUuid = info.windowsUuid
                shortcut = true
            }
            macOS {
                iconFile.set(project.file("icons/icon.icns"))
                bundleID = info.packageName
                dockName = info.name
                appCategory = info.macCategory
                packageBuildVersion = packageVersionName
                dmgPackageVersion = packageVersionName
                minimumSystemVersion = "12.0"
            }
            linux {
                iconFile.set(project.file("icons/icon.png"))
                packageName = "librairy-${info.id}"
                debMaintainer = "SanoBld"
                appCategory = info.linuxCategory
                menuGroup = info.linuxCategory
                shortcut = true
                rpmLicenseType = "GPL-3.0-or-later"
                appRelease = "1"
            }
        }
    }
}
