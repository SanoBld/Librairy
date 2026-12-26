package com.sanobld.suite.library.android

import com.sanobld.suite.SuiteApplication
import com.sanobld.suite.library.LibraryApp
import java.io.File

class LibraryApplication : SuiteApplication(LibraryApp) {
    override fun onCreate() {
        super.onCreate()
        // What a save or a restore of every app left behind if it was interrupted: other apps' data, not to be kept
        File(cacheDir, "backup").deleteRecursively()
    }
}
