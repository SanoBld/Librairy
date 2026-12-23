// Compiled for Android and for computers (see build.gradle.kts)
package com.sanobld.suite.recorder

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal fun httpDownload(url: String, from: Long, onData: (ByteArray, Int) -> Unit) {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        if (from > 0) connection.setRequestProperty("Range", "bytes=$from-")
        val expected = if (from > 0) HttpURLConnection.HTTP_PARTIAL else HttpURLConnection.HTTP_OK
        if (connection.responseCode != expected) throw IOException("HTTP ${connection.responseCode}")
        val buffer = ByteArray(1 shl 16)
        connection.inputStream.use { input ->
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                onData(buffer, n)
            }
        }
    } finally {
        connection.disconnect()
    }
}
