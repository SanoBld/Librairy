plugins {
    id("suite.app")
}

kotlin {
    sourceSets {
        // Zip and gzip come from okio, which has them on every system of the suite but not in common code
        listOf("androidMain", "desktopMain", "iosMain").forEach { name ->
            maybeCreate(name).kotlin.srcDir("src/zlibMain/kotlin")
        }
        androidMain.dependencies {
            // The player of videos and music
            implementation("androidx.media3:media3-exoplayer:1.11.1")
            implementation("androidx.media3:media3-ui:1.11.1")
            implementation(libs.androidx.activity.compose)
        }
        val desktopMain by getting {
            dependencies {
                // Draws PDF pages on computers (Apache License 2.0)
                implementation("org.apache.pdfbox:pdfbox:3.0.8")
            }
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
