package com.sanobld.suite.files.data

/** A little server on the device itself, where the browser brings back the answer of a sign-in. */
expect class Loopback() : AutoCloseable {
    /** The address to give the service: http://127.0.0.1 and a free port. */
    val address: String

    /** Waits for the browser, shows it [done], and returns what came with the address. */
    suspend fun answer(done: String): Map<String, String>

    override fun close()
}

/** False where the app cannot receive the answer of the browser. */
expect val canSignInGoogle: Boolean

/** A text nobody can guess, for a sign-in. */
expect fun randomText(): String
