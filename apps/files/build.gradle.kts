plugins {
    id("suite.app")
}

kotlin {
    sourceSets {
        // Zip and gzip come from okio, which has them on every system of the suite but not in common code
        listOf("androidMain", "desktopMain", "iosMain").forEach { name ->
            maybeCreate(name).kotlin.srcDir("src/zlibMain/kotlin")
        }
        val desktopTest by getting {
            dependencies {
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
