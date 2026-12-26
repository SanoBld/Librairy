package com.sanobld.suite.files.data

import kotlin.random.Random

// Google refuses this way back on iPhone, and its own way needs an identifier tied to a published app
actual class Loopback actual constructor() : AutoCloseable {
    actual val address: String = ""
    actual suspend fun answer(done: String): Map<String, String> = emptyMap()
    actual override fun close() {}
}

actual val canSignInGoogle: Boolean = false

actual fun randomText(): String = Random.nextBytes(32).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
