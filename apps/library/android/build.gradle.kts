plugins {
    id("suite.android")
}

// The update code is tried on a simulated Android (Robolectric), without a phone.
android {
    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation(project(":core:design"))
}
