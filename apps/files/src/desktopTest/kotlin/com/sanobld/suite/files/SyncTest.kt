package com.sanobld.suite.files

import com.sanobld.suite.files.data.Cloud
import com.sanobld.suite.files.data.CloudKind
import com.sanobld.suite.files.data.CloudStore
import com.sanobld.suite.files.data.FileEngine
import com.sanobld.suite.files.data.FolderSync
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import java.io.File
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A Google Drive that lives in memory, with what the synchronization uses of it. */
internal class FakeDrive {
    class Item(val id: String, var name: String, val parent: String, val folder: Boolean, var bytes: ByteArray = ByteArray(0), var time: Long = 1_700_000_000_000)

    val items = mutableListOf<Item>()
    val trashed = mutableSetOf<String>()
    private var next = 0
    private var clock = 1_700_000_000_000
    private val sessions = HashMap<String, Item>()

    fun add(parent: String, name: String, text: String? = null): Item {
        clock += 1000
        return Item("id${next++}", name, parent, text == null, text?.encodeToByteArray() ?: ByteArray(0), clock).also { items += it }
    }

    fun write(item: Item, text: String) {
        clock += 1000
        item.bytes = text.encodeToByteArray()
        item.time = clock
    }

    fun file(name: String) = items.single { it.name == name }

    val client = HttpClient(MockEngine { request ->
        val url = request.url
        val path = url.encodedPath
        val body = request.body.toByteArray().decodeToString()
        fun field(name: String) = Regex("\"$name\":\\[?\"([^\"]*)\"").find(body)?.groupValues?.get(1).orEmpty()
        fun session(item: Item): String = "s${sessions.size}".also { sessions[it] = item }
        when {
            path.endsWith("/token") -> respond("""{"access_token":"key","expires_in":3600}""")
            url.host == "session.example" -> {
                val item = sessions.getValue(path.trim('/'))
                write(item, body)
                respond("{}")
            }
            path.startsWith("/upload/") -> {
                val item = if (request.method == HttpMethod.Patch) items.single { it.id == path.substringAfterLast('/') }
                else add(field("parents"), field("name"), "")
                respond("", headers = headersOf(HttpHeaders.Location, "https://session.example/${session(item)}"))
            }
            // The state of one folder, asked before anything is sent into it
            request.method == HttpMethod.Get && url.parameters["fields"] == "trashed" -> {
                val id = path.substringAfterLast('/')
                respond("""{"trashed":${id in trashed}}""")
            }
            url.parameters["alt"] == "media" -> respond(items.single { it.id == path.substringAfterLast('/') }.bytes)
            request.method == HttpMethod.Post -> {
                val made = add(field("parents"), field("name"), if (body.contains("folder")) null else "")
                respond("""{"id":"${made.id}"}""")
            }
            request.method == HttpMethod.Get -> {
                val parent = url.parameters["q"]!!.substringAfter('\'').substringBefore('\'')
                val files = items.filter { it.parent == parent }.joinToString(",") {
                    val type = if (it.folder) "application/vnd.google-apps.folder" else "text/plain"
                    """{"id":"${it.id}","name":"${it.name}","mimeType":"$type","size":"${it.bytes.size}","modifiedTime":"${Instant.ofEpochMilli(it.time)}"}"""
                }
                respond("""{"files":[$files]}""")
            }
            else -> respond("", HttpStatusCode.BadRequest)
        }
    })
}

class SyncTest {
    @Test
    fun aFolderAndItsOnlineCopyFollowEachOtherWithoutEverDeleting() = runBlocking {
        val temp = java.nio.file.Files.createTempDirectory("files-sync").toFile().canonicalFile
        try {
            val folder = File(temp, "Docs").apply { mkdirs() }
            File(folder, "sub").mkdirs()
            File(folder, "mine.txt").writeText("from the phone")
            File(folder, "sub/deep.txt").writeText("deep")
            val fake = FakeDrive()
            fake.add("remote", "theirs.txt", "from the cloud")
            val engine = FileEngine(FileSystem.SYSTEM) { p, t -> File(p).setLastModified(t) }
            val store = CloudStore(FileSystem.SYSTEM, File(temp, "cloud.json").path)
            store.put(CloudKind.Drive, mapOf("client" to "me", "secret" to "s", "refresh" to "r"))
            val drive = Cloud(CloudKind.Drive, store, fake.client) { 1_000 }
            suspend fun sync() = FolderSync(drive, engine, File(temp, "state.json").path, { "copy $it" }).run(folder.path, "remote")

            val first = sync()
            assertEquals("from the cloud", File(folder, "theirs.txt").readText())
            assertEquals("from the phone", fake.file("mine.txt").bytes.decodeToString())
            assertEquals("deep", fake.file("deep.txt").bytes.decodeToString())
            assertEquals(2 to 1, first.sent to first.received)
            assertEquals(0 to 0, sync().let { it.sent to it.received })

            // A change on each side goes across
            File(folder, "mine.txt").writeText("changed on the phone")
            fake.write(fake.file("theirs.txt"), "changed in the cloud")
            sync()
            assertEquals("changed on the phone", fake.file("mine.txt").bytes.decodeToString())
            assertEquals("changed in the cloud", File(folder, "theirs.txt").readText())

            // Changed on both sides: both versions are kept, on both sides
            File(folder, "mine.txt").writeText("phone version")
            fake.write(fake.file("mine.txt"), "cloud version, longer")
            assertEquals(1, sync().kept)
            assertEquals("phone version", File(folder, "mine.txt").readText())
            assertEquals("cloud version, longer", File(folder, "copy mine.txt").readText())
            assertEquals("phone version", fake.file("mine.txt").bytes.decodeToString())
            assertEquals("cloud version, longer", fake.file("copy mine.txt").bytes.decodeToString())

            // Removed on one side: it stays on the other and does not come back
            File(folder, "theirs.txt").delete()
            fake.items.removeAll { it.name == "mine.txt" }
            sync()
            assertFalse(File(folder, "theirs.txt").exists())
            assertTrue(File(folder, "mine.txt").exists())
            assertTrue(fake.items.any { it.name == "theirs.txt" })
            assertFalse(fake.items.any { it.name == "mine.txt" })

            // The online folder in the bin: nothing more is sent into it
            fake.trashed += "remote"
            File(folder, "late.txt").writeText("late")
            assertTrue(runCatching { sync() }.isFailure)
            assertFalse(fake.items.any { it.name == "late.txt" })
        } finally {
            temp.deleteRecursively()
        }
    }
}
