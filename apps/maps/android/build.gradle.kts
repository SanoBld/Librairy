plugins {
    id("suite.android")
}

android {
    // The car screens and the guidance service run on a simulated Android (Robolectric), without a phone or a car.
    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    implementation(libs.androidx.car.app)
    implementation(libs.androidx.car.app.projected)
    testImplementation(libs.androidx.car.app.testing)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.test:core:1.7.0")
}

tasks.withType<Test>().configureEach {
    providers.gradleProperty("shots").orNull?.let { systemProperty("suite.shots", it) }
}
