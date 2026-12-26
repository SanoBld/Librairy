package com.sanobld.suite.files

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.ExperimentalTestApi
import com.sanobld.suite.files.data.Cloud
import com.sanobld.suite.files.data.CloudEntry
import com.sanobld.suite.files.data.CloudException
import com.sanobld.suite.files.data.CloudKind
import com.sanobld.suite.files.data.CloudStore
import com.sanobld.suite.files.data.Loopback
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.File
import java.net.URL
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okio.FileSystem

@OptIn(ExperimentalTestApi::class)
class CloudTest {
    private val dir = File.createTempFile("cloud", "").let { it.delete(); it.mkdirs(); it }
    private val store = CloudStore(FileSystem.SYSTEM, "$dir/cloud.json")
    private val seen = mutableListOf<HttpRequestData>()

    private fun cloud(kind: CloudKind, answer: suspend io.ktor.client.engine.mock.MockRequestHandleScope.(HttpRequestData) -> io.ktor.client.request.HttpResponseData): Cloud {
        store.put(kind, mapOf("client" to "me", "secret" to "s", "refresh" to "r"))
        val http = HttpClient(MockEngine { request ->
            seen += request
            if (request.url.encodedPath.endsWith("/token")) respond("""{"access_token":"key","expires_in":3600}""") else answer(request)
        })
        return Cloud(kind, store, http) { 1_000 }
    }

    @Test
    fun driveListsFilesAndGoogleDocumentsAsOfficeFiles() = runBlocking {
        val drive = cloud(CloudKind.Drive) {
            respond(
                """{"files":[{"id":"2","name":"b/../c","mimeType":"text/plain","size":"12","modifiedTime":"2026-01-02T03:04:05.000Z"},
                {"id":"3","name":"Notes","mimeType":"application/vnd.google-apps.document"},
                {"id":"4","name":"Form","mimeType":"application/vnd.google-apps.form"},
                {"id":"1","name":"Photos","mimeType":"application/vnd.google-apps.folder"}]}""",
            )
        }
        val list = drive.list(drive.rootId)
        assertEquals(listOf("Photos", "b_.._c", "Notes.docx"), list.map { it.name })
        assertEquals(12, list[1].size)
        assertEquals("Bearer key", seen.last().headers[HttpHeaders.Authorization])
        assertEquals("'root' in parents and trashed = false", seen.last().url.parameters["q"])
    }

    @Test
    fun oneDriveFollowsOnlyItsOwnNextPage() = runBlocking {
        var pages = 0
        val one = cloud(CloudKind.OneDrive) {
            pages++
            respond("""{"value":[{"id":"$pages","name":"f$pages","folder":{}}],"@odata.nextLink":"${if (pages == 1) "https://graph.microsoft.com/v1.0/next" else "https://elsewhere.example/x"}"}""")
        }
        assertEquals(2, one.list(one.rootId).size)
    }

    @Test
    fun aFileIsSentAndReceivedWhole() = runBlocking {
        var sent = ByteArray(0)
        var keyOnSession: String? = "not asked"
        val drive = cloud(CloudKind.Drive) { request ->
            when {
                request.url.host == "session.example" -> {
                    keyOnSession = request.headers[HttpHeaders.Authorization]
                    sent += request.body.toByteArray()
                    respond("{}")
                }
                request.url.encodedPath.startsWith("/upload") -> respond("", headers = headersOf(HttpHeaders.Location, "https://session.example/up"))
                else -> respond("hello cloud")
            }
        }
        val source = File(dir, "a.txt").apply { writeText("some text") }
        drive.upload("root", "a.txt", FileSystem.SYSTEM, source.path)
        assertEquals("some text", sent.decodeToString())
        assertEquals(null, keyOnSession)
        val target = File(dir, "in/b.txt")
        drive.download(CloudEntry("9", "b.txt", false, 11, 0), FileSystem.SYSTEM, target.path)
        assertEquals("hello cloud", target.readText())
        assertFalse(File(target.path + ".part").exists())
    }

    @Test
    fun aRefusalIsSaidAndAWithdrawnKeySignsOut() = runBlocking {
        val drive = cloud(CloudKind.Drive) { respond("""{"error":{"message":"No room"}}""", HttpStatusCode.Forbidden) }
        assertEquals("No room", assertFailsWith<CloudException> { drive.list("root") }.message)
        store.put(CloudKind.OneDrive, mapOf("client" to "me", "refresh" to "old"))
        val gone = Cloud(CloudKind.OneDrive, store, HttpClient(MockEngine { respond("""{"error":"invalid_grant"}""", HttpStatusCode.BadRequest) })) { 0 }
        assertTrue(gone.connected)
        assertFailsWith<CloudException> { gone.list("root") }
        assertFalse(gone.connected)
    }

    @Test
    fun theBrowserComesBackToTheApp() = runBlocking {
        Loopback().use { server ->
            val visit = thread {
                runCatching { URL(server.address + "/favicon.ico").readText() }
                URL(server.address + "/?code=4%2Fabc&state=xy").readText()
            }
            assertEquals(mapOf("code" to "4/abc", "state" to "xy"), server.answer("done"))
            visit.join()
        }
    }

    @Test
    fun anOnlineFolderIsBrowsedAndAFileOpened() = filesTest(
        online = HttpClient(MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/token") -> respond("""{"access_token":"key","expires_in":3600}""")
                request.url.parameters["alt"] == "media" -> respond("hello from the cloud")
                else -> respond("""{"files":[{"id":"1","name":"Voyages","mimeType":"application/vnd.google-apps.folder"},{"id":"2","name":"liste.txt","mimeType":"text/plain","size":"20"}]}""")
            }
        }),
    ) { _, _ ->
        await("Google Drive")
        tap("Google Drive")
        await("liste.txt")
        shot("cloud_folder")
        tap("liste.txt")
        await("hello from the cloud")
        // What was downloaded is a copy: it cannot be edited as if it were the file online
        assertTrue(onAllNodesWithContentDescription("Modifier").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun theAccountsAreAddedFromTheSettingsNotTheHomeScreen() = filesTest { _, _ ->
        // Nothing about online accounts on the home screen while none was added
        assertTrue(onAllNodesWithText("Google Drive").fetchSemanticsNodes().isEmpty())
        openFilesSettings()
        await("Google Drive")
        tap("Google Drive")
        await("Identifiant client")
        shot("cloud_setup")
    }
}
