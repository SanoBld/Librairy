import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The Android shell of one app (apps/<id>/android).
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val info = appInfo

// The private key of the releases, given by the workflow (docs/publier.md)
val releaseStore = providers.environmentVariable("SIGNING_STORE_FILE").orNull?.takeIf { it.isNotBlank() }

android {
    namespace = "${info.packageName}.android"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = info.packageName
        minSdk = 26
        targetSdk = 35
        versionCode = suiteVersionCode
        versionName = suiteVersionName
        manifestPlaceholders["appName"] = info.name
    }

    signingConfigs {
        create("shared") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseStore != null) create("release") {
            val password = providers.environmentVariable("SIGNING_PASSWORD").get()
            storeFile = file(releaseStore)
            storePassword = password
            keyAlias = "librairy"
            keyPassword = password
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            signingConfig = signingConfigs.getByName(if (releaseStore != null) "release" else "shared")
            // R8 shrinks code and resources. -Pr8=false turns it off, to compare when something breaks.
            val r8 = providers.gradleProperty("r8").map { it.toBoolean() }.getOrElse(true)
            isMinifyEnabled = r8
            isShrinkResources = r8
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), rootProject.file("config/proguard-rules.pro"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    add("implementation", project(":apps:${info.id}"))
}
