package com.sanobld.suite.files.data

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.content.TextContent
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.putJsonObject
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

enum class CloudKind(val id: String, val title: String) { Drive("drive", "Google Drive"), OneDrive("onedrive", "OneDrive") }

/** A file or a folder kept online. [export] is the type a Google document has to be turned into to be downloaded. */
data class CloudEntry(val id: String, val name: String, val dir: Boolean, val size: Long, val modified: Long, val export: String? = null)

/** What the service answered when it refused. */
class CloudException(message: String, val status: Int = 0) : Exception(message)

/** What Microsoft asks the person to type on its page, and what the app waits with. */
class DeviceCode(val userCode: String, val url: String, val device: String, val interval: Int, val expiresIn: Int)

/**
 * The identifiers and the keys of the accounts, in one file that only this app can read (Android does not back it up).
 * The identifiers are the ones the person created for themselves: the app carries none.
 */
class CloudStore(private val fs: FileSystem, private val file: String) {
    private fun all(): JsonObject = runCatching { Json.parseToJsonElement(fs.read(file.toPath()) { readUtf8() }) as JsonObject }.getOrDefault(JsonObject(emptyMap()))

    fun get(kind: CloudKind, key: String): String = ((all()[kind.id] as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()

    fun put(kind: CloudKind, values: Map<String, String>) {
        val before = all()
        val account = (before[kind.id] as? JsonObject).orEmpty() + values.mapValues { JsonPrimitive(it.value) }
        file.toPath().parent?.let { fs.createDirectories(it) }
        fs.write(file.toPath()) { writeUtf8(JsonObject(before + (kind.id to JsonObject(account))).toString()) }
    }
}

private fun Map<String, JsonElement>?.orEmpty(): Map<String, JsonElement> = this ?: emptyMap()

private const val GOOGLE_FOLDER = "application/vnd.google-apps.folder"
private const val GOOGLE_SCOPE = "https://www.googleapis.com/auth/drive"
private const val DRIVE = "https://www.googleapis.com/drive/v3/files"
private const val DRIVE_UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
private const val GRAPH = "https://graph.microsoft.com/v1.0/me/drive"
private const val MICROSOFT = "https://login.microsoftonline.com/consumers/oauth2/v2.0"
private const val ONE_SCOPE = "Files.ReadWrite offline_access"

/** 10 MiB: a multiple of 256 KiB for Google and of 320 KiB for Microsoft, which both require it. */
private const val CHUNK = 10 * 1024 * 1024

/** The Google documents, which exist only online, and the file each one is downloaded as. */
private val EXPORTS = mapOf(
    "application/vnd.google-apps.document" to ("docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    "application/vnd.google-apps.spreadsheet" to ("xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    "application/vnd.google-apps.presentation" to ("pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
    "application/vnd.google-apps.drawing" to ("png" to "image/png"),
)

private fun JsonObject.text(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.number(key: String): Long = text(key).toLongOrNull() ?: 0
private fun JsonObject.items(key: String): List<JsonObject> = (this[key] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
private fun time(text: String): Long = runCatching { Instant.parse(text).toEpochMilliseconds() }.getOrDefault(0)

/** A name the person typed or a service sent, kept to one file name. */
fun cloudName(name: String): String = name.replace('/', '_').replace('\\', '_').trim().let { if (it.isEmpty() || it == "." || it == "..") "file" else it }

/** Google Drive or OneDrive, over their public web interfaces. */
class Cloud(
    val kind: CloudKind,
    private val store: CloudStore,
    private val http: HttpClient,
    private val clock: () -> Long,
) {
    private var access = ""
    private var until = 0L

    val connected: Boolean get() = store.get(kind, "refresh").isNotEmpty()
    var clientId: String
        get() = store.get(kind, "client")
        set(value) = store.put(kind, mapOf("client" to value.trim()))
    /** Google gives one even to apps installed on a device; Microsoft does not. */
    var secret: String
        get() = store.get(kind, "secret")
        set(value) = store.put(kind, mapOf("secret" to value.trim()))

    val rootId: String get() = "root"


    fun signOut() {
        access = ""
        until = 0
        store.put(kind, mapOf("refresh" to ""))
    }

    // ── Signing in ───────────────────────────────────────────────────────────

    private val tokenUrl get() = if (kind == CloudKind.Drive) "https://oauth2.googleapis.com/token" else "$MICROSOFT/token"

    private suspend fun form(url: String, fields: Map<String, String>): Pair<Int, JsonObject> {
        val body = fields.entries.joinToString("&") { "${it.key.escaped()}=${it.value.escaped()}" }
        val response = http.request(url) {
            method = HttpMethod.Post
            setBody(TextContent(body, ContentType.Application.FormUrlEncoded))
        }
        return response.status.value to parse(response.bodyAsText())
    }

    private fun parse(text: String): JsonObject = runCatching { Json.parseToJsonElement(text) as JsonObject }.getOrDefault(JsonObject(emptyMap()))

    private fun refusal(status: Int, json: JsonObject): CloudException {
        val error = json["error"]
        val message = (error as? JsonObject)?.text("message").orEmpty()
            .ifEmpty { json.text("error_description").substringBefore('\n') }
            .ifEmpty { (error as? JsonPrimitive)?.contentOrNull.orEmpty() }
        return CloudException(message.ifEmpty { "HTTP $status" }, status)
    }

    private fun keep(json: JsonObject) {
        access = json.text("access_token")
        until = clock() + (json.number("expires_in") - 60).coerceAtLeast(0) * 1000
        // Microsoft gives a new one at each renewal, Google keeps the first
        json.text("refresh_token").takeIf { it.isNotEmpty() }?.let { store.put(kind, mapOf("refresh" to it)) }
    }

    private suspend fun token(): String {
        if (access.isNotEmpty() && clock() < until) return access
        val fields = mutableMapOf("client_id" to clientId, "grant_type" to "refresh_token", "refresh_token" to store.get(kind, "refresh"))
        if (kind == CloudKind.Drive) fields["client_secret"] = secret else fields["scope"] = ONE_SCOPE
        val (status, json) = form(tokenUrl, fields)
        if (status !in 200..299) {
            // The permission was withdrawn or has run out: the person has to sign in again
            if (json.text("error") == "invalid_grant") signOut()
            throw refusal(status, json)
        }
        keep(json)
        return access
    }

    /** Microsoft: asks for the code to type on its page. */
    suspend fun startDevice(): DeviceCode {
        val (status, json) = form("$MICROSOFT/devicecode", mapOf("client_id" to clientId, "scope" to ONE_SCOPE))
        if (status !in 200..299) throw refusal(status, json)
        return DeviceCode(json.text("user_code"), json.text("verification_uri"), json.text("device_code"), json.number("interval").toInt().coerceAtLeast(1), json.number("expires_in").toInt())
    }

    /** Waits until the person has typed the code. */
    suspend fun awaitDevice(code: DeviceCode) {
        var wait = code.interval
        val end = clock() + code.expiresIn * 1000L
        while (clock() < end) {
            delay(wait * 1000L)
            val (status, json) = form(tokenUrl, mapOf("client_id" to clientId, "device_code" to code.device, "grant_type" to "urn:ietf:params:oauth:grant-type:device_code"))
            if (status in 200..299) return keep(json)
            when (json.text("error")) {
                "authorization_pending" -> {}
                "slow_down" -> wait += 5
                else -> throw refusal(status, json)
            }
        }
        throw CloudException("expired_token")
    }

    /**
     * Google: the browser comes back to a small server the app opens on the device itself, with a code that only
     * whoever holds [verifier] can exchange (PKCE).
     */
    fun googlePage(redirect: String, verifier: String, state: String): String = URLBuilder("https://accounts.google.com/o/oauth2/v2/auth").apply {
        parameters.append("client_id", clientId)
        parameters.append("redirect_uri", redirect)
        parameters.append("response_type", "code")
        parameters.append("scope", GOOGLE_SCOPE)
        parameters.append("code_challenge", verifier.encodeUtf8().sha256().base64Url().trimEnd('='))
        parameters.append("code_challenge_method", "S256")
        parameters.append("state", state)
        parameters.append("access_type", "offline")
        parameters.append("prompt", "consent")
    }.buildString()

    suspend fun finishGoogle(code: String, redirect: String, verifier: String) {
        val (status, json) = form(
            tokenUrl,
            mapOf("client_id" to clientId, "client_secret" to secret, "code" to code, "code_verifier" to verifier, "redirect_uri" to redirect, "grant_type" to "authorization_code"),
        )
        if (status !in 200..299) throw refusal(status, json)
        keep(json)
    }

    // ── Files ────────────────────────────────────────────────────────────────

    private suspend fun call(url: String, verb: HttpMethod = HttpMethod.Get, json: JsonObject? = null, extra: HttpRequestBuilder.() -> Unit = {}): HttpResponse {
        val key = token()
        val response = http.request(url) {
            method = verb
            header(HttpHeaders.Authorization, "Bearer $key")
            if (json != null) setBody(TextContent(json.toString(), ContentType.Application.Json))
            extra()
        }
        if (!response.status.isSuccess()) throw refusal(response.status.value, parse(response.bodyAsText()))
        return response
    }

    private suspend fun answer(url: String, verb: HttpMethod = HttpMethod.Get, json: JsonObject? = null, extra: HttpRequestBuilder.() -> Unit = {}) =
        parse(call(url, verb, json, extra).bodyAsText())

    private fun item(id: String) = if (kind == CloudKind.Drive) "$DRIVE/${id.encodeURLPathPart()}" else if (id == rootId) "$GRAPH/root" else "$GRAPH/items/${id.encodeURLPathPart()}"

    /** False once a folder was put in the bin of the service, or removed for good. */
    suspend fun alive(folder: String): Boolean = try {
        val json = answer(item(folder)) { if (kind == CloudKind.Drive) parameter("fields", "trashed") }
        json.text("trashed") != "true"
    } catch (e: CloudException) {
        if (e.status == 404) false else throw e
    }

    suspend fun list(folder: String): List<CloudEntry> {
        val out = mutableListOf<CloudEntry>()
        if (kind == CloudKind.Drive) {
            var page = ""
            do {
                val json = answer(DRIVE) {
                    parameter("q", "'${folder.replace("'", "\\'")}' in parents and trashed = false")
                    parameter("fields", "nextPageToken,files(id,name,mimeType,size,modifiedTime)")
                    parameter("pageSize", "1000")
                    if (page.isNotEmpty()) parameter("pageToken", page)
                }
                json.items("files").forEach { f ->
                    val type = f.text("mimeType")
                    val export = EXPORTS[type]
                    // Forms, maps and shortcuts have no file to give
                    if (type != GOOGLE_FOLDER && export == null && type.startsWith("application/vnd.google-apps.")) return@forEach
                    val name = cloudName(f.text("name"))
                    out += CloudEntry(
                        f.text("id"), if (export != null) "$name.${export.first}" else name, type == GOOGLE_FOLDER,
                        f.number("size"), time(f.text("modifiedTime")), export?.second,
                    )
                }
                page = json.text("nextPageToken")
            } while (page.isNotEmpty())
        } else {
            var url = "${item(folder)}/children?\$top=200"
            while (url.isNotEmpty()) {
                val json = answer(url)
                json.items("value").forEach { f ->
                    out += CloudEntry(f.text("id"), cloudName(f.text("name")), f["folder"] != null, f.number("size"), time(f.text("lastModifiedDateTime")))
                }
                // Only Microsoft's own address is followed with the key
                url = json.text("@odata.nextLink").takeIf { it.startsWith("https://graph.microsoft.com/") }.orEmpty()
            }
        }
        return out.sortedWith(compareByDescending<CloudEntry> { it.dir }.thenBy { it.name.lowercase() })
    }

    /** Writes the file at [target], through a second file so that a cut download leaves nothing behind. */
    suspend fun download(entry: CloudEntry, fs: FileSystem, target: String, onProgress: (Long) -> Unit = {}) {
        val url = when {
            kind == CloudKind.OneDrive -> "${item(entry.id)}/content"
            entry.export != null -> "${item(entry.id)}/export?mimeType=${entry.export.escaped()}"
            else -> "${item(entry.id)}?alt=media"
        }
        val key = token()
        val part = "$target.part".toPath()
        target.toPath().parent?.let { fs.createDirectories(it) }
        try {
            http.prepareRequest(url) { header(HttpHeaders.Authorization, "Bearer $key") }.execute { response ->
                if (!response.status.isSuccess()) throw refusal(response.status.value, parse(response.bodyAsText()))
                val channel = response.bodyAsChannel()
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                fs.sink(part).buffer().use { sink ->
                    while (true) {
                        val read = channel.readAvailable(buffer, 0, buffer.size)
                        if (read < 0) break
                        sink.write(buffer, 0, read)
                        done += read
                        onProgress(done)
                    }
                }
                // A download cut short must not pass for the whole file
                val announced = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                if (announced != null && response.headers[HttpHeaders.ContentEncoding] == null && done < announced) throw CloudException("$done / $announced")
            }
            fs.atomicMove(part, target.toPath())
        } finally {
            fs.delete(part, mustExist = false)
        }
    }

    /** Sends a file in pieces, so that a large one is never held whole in memory. */
    suspend fun upload(folder: String, name: String, fs: FileSystem, source: String, replace: String? = null, onProgress: (Long) -> Unit = {}) {
        val total = fs.metadata(source.toPath()).size ?: 0
        if (total == 0L) {
            if (kind == CloudKind.Drive && replace != null) call("$DRIVE_UPLOAD/${replace.encodeURLPathPart()}?uploadType=media", HttpMethod.Patch) { setBody(ByteArray(0)) }
            else if (kind == CloudKind.Drive) answer(DRIVE, HttpMethod.Post, driveMeta(name, folder))
            else call("${item(folder)}:/${name.encodeURLPathPart()}:/content", HttpMethod.Put) { setBody(ByteArray(0)) }
            return
        }
        val session = if (kind == CloudKind.Drive && replace != null) {
            call("$DRIVE_UPLOAD/${replace.encodeURLPathPart()}?uploadType=resumable", HttpMethod.Patch, buildJsonObject {}).headers[HttpHeaders.Location].orEmpty()
        } else if (kind == CloudKind.Drive) {
            call("$DRIVE_UPLOAD?uploadType=resumable", HttpMethod.Post, driveMeta(name, folder)).headers[HttpHeaders.Location].orEmpty()
        } else {
            val body = buildJsonObject { putJsonObject("item") { put("@microsoft.graph.conflictBehavior", if (replace != null) "replace" else "rename") } }
            answer("${item(folder)}:/${name.encodeURLPathPart()}:/createUploadSession", HttpMethod.Post, body).text("uploadUrl")
        }
        if (!session.startsWith("https://")) throw CloudException("upload")
        fs.openReadOnly(source.toPath()).use { handle ->
            var sent = 0L
            while (sent < total) {
                val size = minOf(CHUNK.toLong(), total - sent).toInt()
                val bytes = ByteArray(size)
                var filled = 0
                while (filled < size) {
                    val read = handle.read(sent + filled, bytes, filled, size - filled)
                    if (read < 0) throw CloudException("read")
                    filled += read
                }
                // The address of the session is its own permission: no key goes with it
                val response = http.request(session) {
                    method = HttpMethod.Put
                    header(HttpHeaders.ContentRange, "bytes $sent-${sent + size - 1}/$total")
                    setBody(bytes)
                }
                val status = response.status.value
                if (status !in 200..299 && status != 308) throw refusal(status, parse(response.bodyAsText()))
                sent += size
                onProgress(sent)
            }
        }
    }

    private fun driveMeta(name: String, folder: String, type: String? = null) = buildJsonObject {
        put("name", name)
        putJsonArray("parents") { add(folder) }
        if (type != null) put("mimeType", type)
    }

    /** Returns the identifier of the folder made. */
    suspend fun createFolder(parent: String, name: String): String {
        if (kind == CloudKind.Drive) return answer(DRIVE, HttpMethod.Post, driveMeta(name, parent, GOOGLE_FOLDER)).text("id")
        val body = buildJsonObject {
            put("name", name)
            putJsonObject("folder") {}
            put("@microsoft.graph.conflictBehavior", "rename")
        }
        return answer("${item(parent)}/children", HttpMethod.Post, body).text("id")
    }

    suspend fun rename(entry: CloudEntry, name: String) {
        // The ending added to a Google document is not part of its name online
        val wanted = if (entry.export != null) name.removeSuffix("." + entry.name.substringAfterLast('.')) else name
        call(item(entry.id), HttpMethod.Patch, buildJsonObject { put("name", wanted) })
    }

    /** To the trash of the service, from which the person can take it back. */
    suspend fun delete(entry: CloudEntry) {
        if (kind == CloudKind.Drive) call(item(entry.id), HttpMethod.Patch, buildJsonObject { put("trashed", true) })
        else call(item(entry.id), HttpMethod.Delete)
    }
}

/** Percent encoding of everything but the characters that need none. */
private fun String.escaped(): String = encodeToByteArray().joinToString("") {
    val c = (it.toInt() and 0xff).toChar()
    if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") c.toString()
    else "%" + byteArrayOf(it).toByteString().hex().uppercase()
}
