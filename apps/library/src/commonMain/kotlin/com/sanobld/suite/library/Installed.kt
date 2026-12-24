package com.sanobld.suite.library

/** The apps of the suite on this device. */
expect object Installed {
    /** Version of [app] on this device, null when it is not installed (or cannot be known). */
    fun version(app: CatalogApp): String?

    fun open(app: CatalogApp)

    val canUninstall: Boolean

    /** Asks the system to remove [app]: it shows its own confirmation. */
    fun uninstall(app: CatalogApp)
}
