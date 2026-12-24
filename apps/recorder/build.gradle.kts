plugins {
    id("suite.app")
}

kotlin {
    sourceSets {
        val desktopMain by getting {
            // Java code that Android and the computers share
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies {
                // Speech to text on the computer itself (whisper.cpp)
                implementation(libs.whisper.jni)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(libs.compose.ui.test)
            }
        }
        androidMain {
            kotlin.srcDir("src/jvmShared/kotlin")
        }
    }
}

// -Pshots=<folder> saves pictures of the screens, -Pwhisper=<model file> also tries the real speech engine.
tasks.withType<Test>().configureEach {
    for ((property, name) in listOf("shots" to "suite.shots", "whisper" to "recorder.whisper", "speech" to "recorder.speech")) {
        val value = providers.gradleProperty(property).orNull
        inputs.property(property, value ?: "")
        if (value != null) systemProperty(name, value)
    }
}
