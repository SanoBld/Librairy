plugins {
    id("suite.app")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.ktor.client.core)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        val desktopMain by getting {
            dependencies {
                implementation(libs.ktor.client.okhttp)
            }
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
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

// -Ptiles=<folder of z-x-y.pbf files> draws a real map in the pictures of the tests.
tasks.withType<Test>().configureEach {
    val tiles = providers.gradleProperty("tiles").orNull
    inputs.property("tiles", tiles ?: "")
    if (tiles != null) systemProperty("suite.tiles", tiles)
}
