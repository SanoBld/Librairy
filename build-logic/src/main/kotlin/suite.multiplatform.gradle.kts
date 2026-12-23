import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Code shared by Android, Windows, Linux, macOS and iOS, with Compose.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
        // kotlinx-datetime 0.7 (needed by Material 3 1.9) moved Instant/Clock to kotlin.time.
        optIn.add("kotlin.time.ExperimentalTime")
    }

    android {
        // ":core:design" is com.sanobld.suite.core.design, ":apps:clock" is com.sanobld.suite.apps.clock
        namespace = "com.sanobld.suite" + path.replace(':', '.')
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 26
        // Needed so that the Compose resources are packaged in the Android library.
        androidResources.enable = true
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
