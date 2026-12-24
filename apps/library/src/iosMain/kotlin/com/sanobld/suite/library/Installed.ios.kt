package com.sanobld.suite.library

/** An iPhone app cannot see which other apps are installed. */
actual object Installed {
    actual fun version(app: CatalogApp): String? = null
    actual fun open(app: CatalogApp) {}
    actual val canUninstall: Boolean get() = false
    actual fun uninstall(app: CatalogApp) {}
}
