package com.sanobld.suite.files.data

import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.security.SecureRandom
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

actual class Loopback actual constructor() : AutoCloseable {
    // Only reachable from the device itself
    private val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).apply { soTimeout = 500 }

    actual val address: String = "http://127.0.0.1:${server.localPort}"

    actual suspend fun answer(done: String): Map<String, String> = withContext(Dispatchers.IO) {
        var found: Map<String, String>? = null
        while (found == null) {
            coroutineContext.ensureActive()
            val socket = try {
                server.accept()
            } catch (e: SocketTimeoutException) {
                continue
            }
            socket.use {
                it.soTimeout = 5_000
                // "GET /?code=…&state=… HTTP/1.1"
                val line = runCatching { it.getInputStream().bufferedReader().readLine() }.getOrNull().orEmpty()
                val query = line.split(' ').getOrNull(1).orEmpty().substringAfter('?', "")
                val values = query.split('&').filter { part -> '=' in part }.associate { part ->
                    part.substringBefore('=') to URLDecoder.decode(part.substringAfter('='), "UTF-8")
                }
                val wanted = "code" in values || "error" in values
                val page = if (wanted) "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'><p style='font:20px sans-serif;margin:40px'>" + done.replace("<", "&lt;") else ""
                val bytes = page.toByteArray()
                val head = "HTTP/1.1 ${if (wanted) "200 OK" else "404 Not Found"}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                runCatching { it.getOutputStream().apply { write(head.toByteArray()); write(bytes); flush() } }
                if (wanted) found = values
            }
        }
        found!!
    }

    actual override fun close() = server.close()
}

actual val canSignInGoogle: Boolean = true

actual fun randomText(): String = ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
