package com.sanobld.suite.library

/** Where the files of an app are published. [ref] is "owner/name", a package name (F-Droid) or a file address. */
data class Source(val kind: SourceKind, val ref: String) {
    val key: String get() = "${kind.name}:$ref".lowercase()

    /** The page a person can read. */
    val pageUrl: String get() = when (kind) {
        SourceKind.Suite, SourceKind.GitHub -> "https://github.com/$ref"
        SourceKind.GitLab -> "https://gitlab.com/$ref"
        SourceKind.Codeberg -> "https://codeberg.org/$ref"
        SourceKind.FDroid -> "https://f-droid.org/packages/$ref/"
        SourceKind.Link -> ref
    }
}

enum class SourceKind(val label: String) {
    Suite("Librairy"), GitHub("GitHub"), GitLab("GitLab"), Codeberg("Codeberg"), FDroid("F-Droid"), Link("Web")
}

val SuiteSource = Source(SourceKind.Suite, "SanoBld/Librairy")

/**
 * One app Librairy looks after: an app of the suite (its folder in apps/) or one from elsewhere. [fileName] is the
 * start of the files of the suite and the program name on computers; [packageName] is empty when not known yet.
 */
data class CatalogApp(
    val id: String,
    val fileName: String,
    val description: String,
    val windowsUuid: String = "",
    val packageName: String = "com.sanobld.suite.$id",
    val linuxPackage: String = "librairy-$id",
    val source: Source = SuiteSource,
    /** Added by the person, so it can be removed from the list. */
    val added: Boolean = false,
    /** Where the system cannot tell the version, the last one downloaded. */
    val downloaded: String = "",
) {
    val inSuite: Boolean get() = source.kind == SourceKind.Suite
}

/** LastStats lives in its own project and releases by itself: Librairy only installs it. */
val LastStats = CatalogApp(
    id = "laststats",
    fileName = "LastStats",
    description = "Statistiques de vos écoutes",
    windowsUuid = "8F2E4C1A-9B3D-4E5F-A123-1234567890AB",
    packageName = "com.example.laststats_mobile",
    linuxPackage = "laststats",
    source = Source(SourceKind.GitHub, "SanoBld/LastStats"),
)
