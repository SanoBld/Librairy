package com.sanobld.suite.library

/** One app of the suite: its folder, the name of its files, its French description and its Windows id. */
class CatalogApp(val id: String, val fileName: String, val description: String, val windowsUuid: String) {
    val packageName: String get() = "com.sanobld.suite.$id"
}
