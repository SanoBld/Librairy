plugins {
    id("suite.app")
}

kotlin {
    sourceSets {
        // Zip and gzip come from okio, which has them on every system of the suite but not in common code
        listOf("androidMain", "desktopMain", "iosMain").forEach { name ->
            maybeCreate(name).kotlin.srcDir("src/zlibMain/kotlin")
        }
        // 7z, bzip2 and xz: Java libraries, so not on iPhone
        listOf("androidMain", "desktopMain").forEach { name ->
            maybeCreate(name).kotlin.srcDir("src/jvmArchives/kotlin")
            maybeCreate(name).dependencies {
                implementation("org.apache.commons:commons-compress:1.28.0")
                implementation("org.tukaani:xz:1.10")
            }
        }
        // Google Drive and OneDrive are reached over their web interfaces
        commonMain.dependencies {
            implementation(libs.ktor.client.core)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            // The player of videos and music
            implementation("androidx.media3:media3-exoplayer:1.11.1")
            implementation("androidx.media3:media3-ui:1.11.1")
            // SVG pictures, which Android cannot draw by itself (Apache License 2.0)
            implementation("com.caverock:androidsvg-aar:1.4")
            implementation(libs.androidx.activity.compose)
        }
        val desktopMain by getting {
            dependencies {
                // Draws PDF pages on computers (Apache License 2.0)
                implementation("org.apache.pdfbox:pdfbox:3.0.8")
                implementation(libs.ktor.client.okhttp)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(libs.compose.ui.test)
                implementation("io.ktor:ktor-client-mock:3.0.3")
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
