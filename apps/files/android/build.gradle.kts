plugins {
    id("suite.android")
}

// Permissions, the file provider and the volumes are checked on a simulated Android (Robolectric).
android {
    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.test:core:1.7.0")
}

android {
    buildTypes {
        release {
            proguardFile("proguard-rules.pro")
        }
    }
}
