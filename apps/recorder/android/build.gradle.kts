plugins {
    id("suite.android")
}

// Where CMake puts the versions of whisper made for each kind of processor
val processorLibs = layout.buildDirectory.dir("processorLibs").get().asFile

android {
    // The same tools on every machine: Gradle downloads them when they are missing
    ndkVersion = "28.2.13676358"

    defaultConfig {
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        externalNativeBuild {
            cmake { arguments += listOf("-DANDROID_STL=c++_shared", "-DPROCESSOR_LIBS=${processorLibs.invariantSeparatorsPath}") }
        }
    }

    externalNativeBuild {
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
