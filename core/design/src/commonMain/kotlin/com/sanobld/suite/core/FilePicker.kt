package com.sanobld.suite.core

import androidx.compose.runtime.Composable

/** Opens the file chooser of the system. [onPicked] gets the name and the content; nothing is called when it is closed. */
@Composable
expect fun rememberFilePicker(onPicked: (name: String, bytes: ByteArray) -> Unit): () -> Unit
