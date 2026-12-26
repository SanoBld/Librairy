plugins {
    id("suite.android")
}

// Where CMake puts the versions of whisper made for each kind of processor
val processorLibs = layout.buildDirectory.dir("processorLibs").get().asFile

// The computer builds also read this file, on machines without the Android tools (Linux on ARM): asking
// for a native build there would stop them
val hasAndroidSdk = System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null ||
    rootProject.file("local.properties").let { it.exists() && "sdk.dir" in it.readText() }

android {
    // The same tools on every machine: Gradle downloads them when they are missing
    ndkVersion = "28.2.13676358"

    defaultConfig {
        // Gradle refuses this list next to the one of the APKs split by processor (suite.android)
        if (!providers.gradleProperty("abiSplits").isPresent) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        externalNativeBuild {
            cmake { arguments += listOf("-DANDROID_STL=c++_shared", "-DPROCESSOR_LIBS=${processorLibs.invariantSeparatorsPath}") }
        }
    }

    if (hasAndroidSdk) externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    sourceSets.getByName("main").jniLibs.directories.add(processorLibs.path)

    // Whisper looks in a folder for the version made for this processor, so the libraries must be real files
    packaging {
        jniLibs.useLegacyPackaging = true
        // Another speech engine that comes with whisper.cpp
        jniLibs.excludes += "**/libparakeet.so"
    }
}

tasks.configureEach {
    if (name.startsWith("merge") && name.endsWith("JniLibFolders")) dependsOn(name.replace("merge", "externalNativeBuild").removeSuffix("JniLibFolders"))
}
