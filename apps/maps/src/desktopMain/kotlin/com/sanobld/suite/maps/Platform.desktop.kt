package com.sanobld.suite.maps

import androidx.compose.runtime.Composable

// Computers give no position here: the app plans trips and shows them.
actual fun platformPositioner(): Positioner? = null

actual fun platformSpeaker(): Speaker? = null

actual fun keepScreenOn(on: Boolean) {}

@Composable
actual fun rememberLocationAsk(onResult: (Boolean) -> Unit): () -> Unit = { onResult(false) }
