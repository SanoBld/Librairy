package com.sanobld.suite.weather

import androidx.compose.runtime.Composable
import com.sanobld.suite.weather.data.Place

@Composable
actual fun rememberLocator(onResult: (Located) -> Unit): (() -> Unit)? = null

actual suspend fun quietPosition(): Place? = null

actual val backgroundWarnings: Boolean = false

@Composable
actual fun rememberNotificationAsk(onResult: (Boolean) -> Unit): () -> Unit = {}
