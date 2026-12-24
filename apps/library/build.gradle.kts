import java.util.Properties

plugins {
    id("suite.app")
}

// The apps the library offers are the other folders of apps/: adding an app changes nothing here.
val otherApps = rootDir.resolve("apps").listFiles { f -> f.name != "library" && f.resolve("app.properties").isFile }.orEmpty().sorted()

val catalogDir = layout.buildDirectory.dir("generated/catalog")
val generateCatalog = tasks.register("generateCatalog") {
    val files = otherApps.map { it.resolve("app.properties") }
    inputs.files(files)
    outputs.dir(catalogDir)
    val out = catalogDir
    doLast {
        fun text(v: String) = "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$") + "\""
        val rows = files.joinToString("") { file ->
            val p = Properties().apply { file.reader().use { load(it) } }
            val id = file.parentFile.name
            "    CatalogApp(${text(id)}, ${text(p.getProperty("name"))}, ${text(p.getProperty("description"))}, ${text(p.getProperty("windowsUuid"))}),\n"
        }
        val dir = out.get().asFile.resolve("com/sanobld/suite/library").apply { mkdirs() }
        dir.resolve("Catalog.kt").writeText("package com.sanobld.suite.library\n\n/** Made from the app.properties of every other app. */\nval Catalog: List<CatalogApp> = listOf(\n$rows)\n")
    }
}

// The resources of this module, plus the icon of every app.
val resourcesDir = layout.buildDirectory.dir("generated/libraryResources")
val libraryResources = tasks.register<Sync>("libraryResources") {
    from("src/commonMain/composeResources")
    otherApps.forEach { app ->
        from(app.resolve("desktop/icons/icon.png")) {
            into("files/icons")
            rename { "${app.name}.png" }
        }
    }
    into(resourcesDir)
}

compose.resources {
    customDirectory("commonMain", libraryResources.map { resourcesDir.get() })
}

kotlin {
    sourceSets {
        commonMain {
            kotlin.srcDir(files(catalogDir).builtBy(generateCatalog))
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
