package com.sanobld.suite.update

import com.sanobld.suite.core.AppConstants
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.asArray
import com.sanobld.suite.core.parseJson
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.contentLength
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.HashingSink
import okio.Path.Companion.toPath
import okio.SYSTEM
import okio.blackholeSink
import okio.buffer
import okio.use

/** GitHub refused to answer for now: it allows about 60 questions an hour without an account. */
class RateLimited : Exception("rate limited")

/** The releases of the project on GitHub, and their files. */
object ReleaseSource {
    private val client by lazy {
        HttpClient {
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 60_000
            }
        }
    }

    /** Every release, betas included. GitHub gives 100 per page at most: read until a page is short. */
    suspend fun releases(): List<Release> {
        val all = ArrayList<Release>()
        for (page in 1..10) {
            val (part, full) = page(page)
            all += part
            if (!full) break
        }
        return all
    }

    private suspend fun page(number: Int): Pair<List<Release>, Boolean> = withContext(IoDispatcher) {
        client.prepareGet("${AppConstants.RELEASES_API}?per_page=100&page=$number") {
            header("Accept", "application/vnd.github+json")
            header("User-Agent", "Librairy")
        }.execute { res ->
            when (res.status.value) {
                200 -> {
                    val body = res.bodyAsText()
                    // Drafts are left out of the list, so the page is counted before
                    Releases.parse(body) to (parseJson(body).asArray()?.size == 100)
                }
                403, 429 -> throw RateLimited()
                else -> error("http ${res.status.value}")
            }
        }
    }

    /** The answer of a web address, as text. For the other sources of Librairy. */
    suspend fun text(url: String): String = withContext(IoDispatcher) {
        require(url.startsWith("https://"))
        client.prepareGet(url) {
            header("Accept", "application/json")
            header("User-Agent", "Librairy")
        }.execute { res ->
            when (res.status.value) {
                200 -> res.bodyAsText()
                403, 429 -> throw RateLimited()
                else -> error("http ${res.status.value}")
            }
        }
    }

    /**
     * Downloads [asset] into [folder] and checks its size and checksum. A complete file that is already there
     * (an install that had to be allowed first) is used again. Returns the path of the file.
     */
    suspend fun download(asset: ReleaseAsset, folder: String, onProgress: (Float) -> Unit): String = withContext(IoDispatcher) {
        // The name comes from the network: never let it leave the folder
        require(asset.name.isNotEmpty() && '/' !in asset.name && '\\' !in asset.name && ".." !in asset.name)
        require(asset.url.startsWith("https://"))
        val fs = FileSystem.SYSTEM
        val dir = folder.toPath()
        fs.createDirectories(dir)
        val file = dir / asset.name
        // Without a size or a checksum, an old file cannot be told from the new one
        if ((asset.size > 0 || asset.sha256 != null) && fs.exists(file) && matches(file.toString(), asset)) return@withContext file.toString()
        val part = dir / (asset.name + ".part")
        try {
            client.prepareGet(asset.url) { header("User-Agent", "Librairy") }.execute { res ->
                check(res.status.value == 200) { "http ${res.status.value}" }
                val total = res.contentLength() ?: asset.size
                val channel = res.bodyAsChannel()
                val buffer = ByteArray(64 * 1024)
                var got = 0L
                fs.write(part) {
                    while (true) {
                        val n = channel.readAvailable(buffer, 0, buffer.size)
                        if (n < 0) break
                        write(buffer, 0, n)
                        got += n
                        if (total > 0) onProgress((got.toFloat() / total).coerceAtMost(0.99f))
                    }
                }
            }
            check(matches(part.toString(), asset)) { "damaged download" }
            fs.delete(file, mustExist = false)
            fs.atomicMove(part, file)
        } finally {
            fs.delete(part, mustExist = false)
        }
        onProgress(1f)
        file.toString()
    }

    /** Right size and, when GitHub gave one, right SHA-256. */
    internal fun matches(path: String, asset: ReleaseAsset): Boolean {
        val fs = FileSystem.SYSTEM
        val file = path.toPath()
        if (asset.size > 0 && fs.metadata(file).size != asset.size) return false
        val expected = asset.sha256 ?: return true
        val hash = HashingSink.sha256(blackholeSink())
        fs.source(file).use { source -> hash.buffer().use { it.writeAll(source) } }
        return hash.hash.hex().equals(expected, ignoreCase = true)
    }
}
