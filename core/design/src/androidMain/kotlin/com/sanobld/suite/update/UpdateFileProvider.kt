package com.sanobld.suite.update

import androidx.core.content.FileProvider

/** Lends the downloaded APK to the system installer. A class of its own: apps may have their own FileProvider. */
class UpdateFileProvider : FileProvider()
