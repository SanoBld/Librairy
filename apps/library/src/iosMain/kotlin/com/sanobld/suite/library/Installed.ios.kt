package com.sanobld.suite.library

/** An iPhone app cannot see which other apps are installed. */
actual object Installed {
    actual fun version(app: CatalogApp): String? = null
    actual fun open(app: CatalogApp) {}
    actual fun canUninstall(app: CatalogApp): Boolean = false
    actual val confirmsUninstall: Boolean get() = true
    actual fun uninstall(app: CatalogApp) {}
    actual fun size(app: CatalogApp): Long? = null
    actual val hasDetails: Boolean get() = false
    actual fun details(app: CatalogApp) {}
    actual fun packageOf(path: String): String? = null
}

actual object Downloads {
    actual fun size(): Long = 0
    actual fun free(): Long? = null
    actual fun clear() {}
}
