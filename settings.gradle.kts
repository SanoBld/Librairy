pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Librairy"

include(":core:design")

// Every folder of apps/ with an app.properties is an app: its screens, then one small shell per system.
// Adding an app needs no change here (see docs/ajouter-une-appli.md).
rootDir.resolve("apps").listFiles { f -> f.resolve("app.properties").isFile }.orEmpty().sorted().forEach { dir ->
    include(":apps:${dir.name}", ":apps:${dir.name}:android", ":apps:${dir.name}:desktop")
}
