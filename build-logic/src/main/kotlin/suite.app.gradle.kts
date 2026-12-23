// The screens of one app (apps/<id>), for every system.
plugins {
    id("suite.multiplatform")
}

kotlin {
    // Same name in every app: the Swift shell of iosApp is written once and each target finds its own.
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "SuiteKit"
            isStatic = true
            binaryOption("bundleId", appInfo.packageName + ".kit")
            export(project(":core:design"))
        }
    }
    sourceSets {
        commonMain.dependencies {
            api(project(":core:design"))
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

compose.resources {
    packageOfResClass = "${appInfo.packageName}.resources"
    // The library that reads them comes through :core:design, which the automatic mode does not see
    generateResClass = always
}
