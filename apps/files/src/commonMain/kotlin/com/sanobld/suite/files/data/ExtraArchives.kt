package com.sanobld.suite.files.data

import okio.Source

/**
 * 7z, bzip2 and xz, read on Android and computers. RAR is left to another app: the licence of the only free reader
 * does not go with the one of this project.
 */
expect object ExtraArchives {
    fun supports(name: String): Boolean

    /** Gives every entry of [archive] in turn. [read] is only valid during the call. */
    fun forEach(archive: String, visit: (name: String, dir: Boolean, size: Long, read: () -> Source) -> Unit)
}
