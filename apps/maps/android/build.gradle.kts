import java.net.URI
import java.security.MessageDigest

plugins {
    id("suite.android")
}

android {
    // -Pmaps.testDrive=true makes a trial build, with a button to drive a trip without moving
    defaultConfig { manifestPlaceholders["testDrive"] = providers.gradleProperty("maps.testDrive").orNull == "true" }
    // Only the JNI library of the voices is used, not its C and C++ faces
    packaging { jniLibs { excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so") } }
    // The car screens and the guidance service run on a simulated Android (Robolectric), without a phone or a car.
    testOptions { unitTests.isIncludeAndroidResources = true }
}

// The engine of the neural voices (Apache 2.0) is published only as a file of its releases: fetched once, checked.
val sherpa = tasks.register("sherpa") {
    val into = layout.buildDirectory.file("sherpa/sherpa-onnx.aar")
    val expected = "633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96"
    outputs.file(into)
    inputs.property("sha256", expected)
    doLast {
        val file = into.get().asFile
        fun sum() = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        // GitHub now and then refuses a release file for a moment (403 seen in CI): asked again a few times
        var tries = 0
        while (!file.exists() || sum() != expected) {
            try {
                URI("https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.13.8/sherpa-onnx-1.13.8.aar")
                    .toURL().openStream().use { from -> file.outputStream().use { from.copyTo(it) } }
                break
            } catch (e: java.io.IOException) {
                if (++tries >= 4) throw e
                Thread.sleep(tries * 10_000L)
            }
        }
        check(sum() == expected) { "sherpa-onnx: unexpected file" }
    }
}

dependencies {
    implementation(files(sherpa.map { it.outputs.files.singleFile }))
    implementation("org.apache.commons:commons-compress:1.28.0")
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
