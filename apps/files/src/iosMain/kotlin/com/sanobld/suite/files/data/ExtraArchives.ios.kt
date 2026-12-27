package com.sanobld.suite.files.data

import okio.Source

actual object ExtraArchives {
    actual fun supports(name: String): Boolean = false

    actual fun forEach(archive: String, visit: (name: String, dir: Boolean, size: Long, read: () -> Source) -> Unit) = Unit
}
