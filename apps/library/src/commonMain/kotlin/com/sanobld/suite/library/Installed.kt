package com.sanobld.suite.library

/** The apps on this device. */
expect object Installed {
    /** Version of [app] on this device, null when it is not installed (or cannot be known). */
    fun version(app: CatalogApp): String?

    fun open(app: CatalogApp)

    fun canUninstall(app: CatalogApp): Boolean

    /** True when the system asks "are you sure?" by itself. */
    val confirmsUninstall: Boolean

    fun uninstall(app: CatalogApp)

    /** Room [app] takes, in bytes, null when the system does not say. */
    fun size(app: CatalogApp): Long?

    /** The system's own page about [app] (data, cache, permissions), where there is one. */
    val hasDetails: Boolean

    fun details(app: CatalogApp)

    /** The package name written in a downloaded file (Android), null elsewhere. */
    fun packageOf(path: String): String?
}

/** The room Librairy itself uses for its downloads. */
expect object Downloads {
    fun size(): Long

    /** Free room on the drive of the downloads, null when unknown. */
    fun free(): Long?

    fun clear()
}
