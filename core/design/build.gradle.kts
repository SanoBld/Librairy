// The common base of every app: the two designs, navigation, settings, languages, battery saver.
plugins {
    id("suite.multiplatform")
}

// The version, readable from the code on every system.
val versionName = suiteVersionName
val versionDir = layout.buildDirectory.dir("generated/version")
val generateVersion = tasks.register("generateVersion") {
    inputs.property("versionName", versionName)
    outputs.dir(versionDir)
    val out = versionDir
    val name = versionName
    doLast {
        val dir = out.get().asFile.resolve("com/sanobld/suite/core")
        dir.mkdirs()
        dir.resolve("SuiteVersion.kt").writeText("package com.sanobld.suite.core\n\n/** Version of the suite (version.properties). */\nconst val SUITE_VERSION = \"$name\"\n")
    }
}

kotlin {
    sourceSets {
        commonMain {
            kotlin.srcDir(files(versionDir).builtBy(generateVersion))
            dependencies {
                api(libs.compose.runtime)
                api(libs.compose.foundation)
                api(libs.compose.material3)
                api(libs.compose.ui)
                api(libs.compose.resources)
                api(libs.compose.icons)
                api(libs.kotlinx.coroutines.core)
                api(libs.kotlinx.datetime)
                api(libs.kotlinx.serialization.json)
                api(libs.androidx.datastore.preferences)
                api(libs.material.kolor)
                api(libs.okio)
                // Material 3 Expressive shapes (RoundedPolygon, Morph), the same engine as MaterialShapes.
                api(libs.androidx.graphics.shapes)
                // Updates: asks GitHub for the releases and downloads their files
                implementation(libs.ktor.client.core)
            }
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            api(libs.androidx.appcompat)
            api(libs.androidx.core.ktx)
            api(libs.androidx.activity.compose)
            api(libs.androidx.core.splashscreen)
            api(libs.kotlinx.coroutines.android)
        }
        val desktopMain by getting {
            dependencies {
                api(libs.kotlinx.coroutines.swing)
                // Windows: colours the native title bar with the app theme and names the app for its notifications
                implementation(libs.jna)
                implementation(libs.ktor.client.okhttp)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.compose.ui.test)
            }
        }
    }
}

// -Pshots=<folder> also saves a picture of every screen the tests open.
tasks.withType<Test>().configureEach {
    val shots = providers.gradleProperty("shots").orNull
    inputs.property("shots", shots ?: "")
    if (shots != null) systemProperty("suite.shots", shots)
}

compose.resources {
    packageOfResClass = "com.sanobld.suite.resources"
    publicResClass = true
}
