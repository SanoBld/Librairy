plugins {
    id("suite.app")
}

kotlin {
    sourceSets {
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
