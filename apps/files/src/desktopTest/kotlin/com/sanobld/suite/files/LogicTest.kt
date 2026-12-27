package com.sanobld.suite.files

import com.sanobld.suite.files.data.Archives
import com.sanobld.suite.files.data.FileEngine
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.data.NameProblem
import com.sanobld.suite.files.data.Query
import com.sanobld.suite.files.data.Resolve
import com.sanobld.suite.files.data.SortKey
import com.sanobld.suite.files.data.Trash
import com.sanobld.suite.files.data.analyze
import com.sanobld.suite.files.data.formatSize
import com.sanobld.suite.files.data.freeName
import com.sanobld.suite.files.data.kindOf
import com.sanobld.suite.files.data.nameProblem
import com.sanobld.suite.files.data.search
import com.sanobld.suite.files.data.sortEntries
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Everything here runs on real files, in a folder made for the test and removed after it. */
class LogicTest {
    private val root = java.nio.file.Files.createTempDirectory("files-logic").toFile().canonicalFile
    private val engine = FileEngine(FileSystem.SYSTEM) { path, time -> File(path).setLastModified(time) }

    @AfterTest
    fun clean() {
        root.deleteRecursively()
    }

    private fun file(path: String, content: String = path) = File(root, path).apply { parentFile.mkdirs(); writeText(content) }
    private fun dir(path: String) = File(root, path).apply { mkdirs() }
    private fun names(f: File) = f.list().orEmpty().sorted()

    @Test
    fun namesKindsAndSizes() {
        assertEquals(Kind.Image, kindOf("A.JPG"))
        assertEquals(Kind.Archive, kindOf("a.tar.gz"))
        assertEquals(Kind.Other, kindOf(".bashrc."))
        assertEquals(NameProblem.BadCharacter, nameProblem("a/b"))
        assertEquals(NameProblem.Empty, nameProblem(".."))
        assertEquals(NameProblem.Taken, nameProblem("a") { true })
        assertEquals("a (3).txt", freeName("a.txt", false) { it == "a.txt" || it == "a (2).txt" })
        assertEquals("v1.2 (2)", freeName("v1.2", true) { it == "v1.2" })
        assertEquals(".env (2)", freeName(".env", false) { it == ".env" })
        assertEquals("1,5 KB", formatSize(1536, comma = true))
        assertEquals("1.0 MB", formatSize(1024 * 1024 - 1))
        file("img10.txt"); file("img2.txt"); dir("zz")
        assertEquals(listOf("zz", "img2.txt", "img10.txt"), sortEntries(engine.list(root.path), SortKey.Name, true).map { it.name })
    }

    @Test
    fun copyMergesAndAsks() = runBlocking {
        file("src/a.txt", "new"); file("src/sub/b.txt", "b"); file("dst/src/a.txt", "old"); file("dst/src/keep.txt", "k")
        File(root, "src/a.txt").setLastModified(1_000_000_000_000)
        val asked = mutableListOf<String>()
        // The folder is merged, the file that exists twice is kept as it was
        engine.transfer(listOf("$root/src"), "$root/dst", move = false, ask = { asked += it.name; if (it.dir) Resolve.Replace else Resolve.Skip })
        assertEquals("old", File(root, "dst/src/a.txt").readText())
        assertEquals(listOf("a.txt", "keep.txt", "sub"), names(File(root, "dst/src")))
        assertEquals(listOf("src", "a.txt"), asked)
        engine.transfer(listOf("$root/src"), "$root/dst", move = false, ask = { Resolve.Replace })
        assertEquals("new", File(root, "dst/src/a.txt").readText())
        assertEquals(1_000_000_000_000, File(root, "dst/src/a.txt").lastModified())
        assertTrue(File(root, "dst/src/keep.txt").exists(), "a merge never removes what was there")
        engine.transfer(listOf("$root/src/a.txt"), "$root/dst/src", move = false, ask = { Resolve.KeepBoth })
        assertTrue(File(root, "dst/src/a (2).txt").exists())
    }

    @Test
    fun copyInTheSameFolderAndIntoItself() = runBlocking {
        file("a/x.txt")
        engine.transfer(listOf("$root/a/x.txt"), "$root/a", move = false, ask = { error("not asked") })
        assertEquals(listOf("x (2).txt", "x.txt"), names(File(root, "a")))
        engine.transfer(listOf("$root/a/x.txt"), "$root/a", move = true, ask = { error("not asked") })
        assertEquals(2, names(File(root, "a")).size)
        dir("a/inner")
        val r = engine.transfer(listOf("$root/a"), "$root/a/inner", move = true, ask = { Resolve.Replace })
        assertEquals(listOf("a"), r.failed)
        assertTrue(File(root, "a/x.txt").exists())
    }

    @Test
    fun aMoveKeepsWhatWasSkipped() = runBlocking {
        file("from/a.txt", "1"); file("from/b.txt", "2"); file("to/from/a.txt", "other")
        engine.transfer(listOf("$root/from"), "$root/to", move = true, ask = { if (it.dir) Resolve.Replace else Resolve.Skip })
        assertEquals(listOf("a.txt"), names(File(root, "from")))
        assertEquals("other", File(root, "to/from/a.txt").readText())
        assertEquals("2", File(root, "to/from/b.txt").readText())
    }

    @Test
    fun aStoppedCopyLeavesNoHalfFile() {
        File(root, "big.bin").writeBytes(Random(1).nextBytes(4_000_000))
        dir("out")
        var stop = false
        assertFailsWith<CancellationException> {
            runBlocking { engine.transfer(listOf("$root/big.bin"), "$root/out", move = false, ask = { Resolve.Skip }, isCancelled = { stop }, progress = { if (it.doneBytes > 0) stop = true }) }
        }
        assertEquals(emptyList(), names(File(root, "out")))
        assertTrue(File(root, "big.bin").exists())
    }

    @Test
    fun linksAreNeverFollowed() = runBlocking {
        file("outside/precious.txt"); dir("work")
        java.nio.file.Files.createSymbolicLink(File(root, "work/link").toPath(), File(root, "outside").toPath())
        engine.delete(listOf("$root/work"))
        assertTrue(File(root, "outside/precious.txt").exists(), "deleting a folder must not empty what its link points to")
        dir("work2"); java.nio.file.Files.createSymbolicLink(File(root, "work2/link").toPath(), File(root, "outside").toPath())
        engine.transfer(listOf("$root/work2"), "${dir("copy")}", move = false, ask = { Resolve.Skip })
        assertTrue(java.nio.file.Files.isSymbolicLink(File(root, "copy/work2/link").toPath()))
        assertEquals(1, engine.totals(listOf("$root/work2")).files)
    }

    @Test
    fun trashKeepsAndRestores() = runBlocking {
        var now = 1_000_000L
        val trash = Trash(engine, roots = { listOf("$root/card") }, fallback = "$root/appdata/trash", clock = { now })
        file("card/docs/a.txt", "A"); file("home/b.txt", "B")
        val items = trash.put(listOf("$root/card/docs/a.txt", "$root/home/b.txt"))
        assertEquals(2, items.size)
        assertFalse(File(root, "card/docs/a.txt").exists())
        assertTrue(File(root, "card/${Trash.FOLDER}/.nomedia").exists(), "one trash per storage")
        assertTrue(trash.contains(items.first { it.name == "a.txt" }.stored()))
        assertEquals(2, trash.list().size)
        file("card/docs/a.txt", "newer")
        val back = trash.restore(trash.list().first { it.name == "a.txt" })
        assertEquals("$root/card/docs/a (2).txt", back)
        assertEquals("A", File(back!!).readText())
        assertEquals("newer", File(root, "card/docs/a.txt").readText())
        now += 31 * 86_400_000L
        trash.purgeOlderThan(0)
        assertEquals(1, trash.list().size)
        trash.purgeOlderThan(30)
        assertEquals(0, trash.list().size)
        assertEquals(emptyList(), names(File(root, "appdata/trash/files")))
    }

    @Test
    fun theTrashCannotSwallowItself() = runBlocking {
        val trash = Trash(engine, roots = { listOf("$root/card") }, fallback = "$root/appdata/trash", clock = { 5 })
        file("card/x.txt")
        val failed = mutableListOf<String>()
        trash.put(listOf("$root/card"), failed)
        assertEquals(listOf("card"), failed)
        assertTrue(File(root, "card/x.txt").exists())
    }

    @Test
    fun zipRoundTripReadByJava() {
        file("in/été.txt", "bonjour ".repeat(5000)); file("in/sub/é/deep.bin", "x"); dir("in/empty")
        File(root, "in/random.bin").writeBytes(Random(2).nextBytes(700_000))
        Archives.zip(FileSystem.SYSTEM, listOf("$root/in"), "$root/out.zip", { false }) { _, _, _ -> }
        // Read by the library of Java, by the central directory and as a stream
        ZipFile(File(root, "out.zip")).use { zip ->
            assertEquals("bonjour ".repeat(5000), zip.getInputStream(zip.getEntry("in/été.txt")).reader().readText())
            assertTrue(zip.getEntry("in/empty/").isDirectory)
        }
        var seen = 0
        ZipInputStream(File(root, "out.zip").inputStream()).use { z -> while (z.nextEntry != null) { z.readBytes(); seen++ } }
        assertEquals(7, seen)
        Archives.extract(FileSystem.SYSTEM, "$root/out.zip", "$root/back", { false }) {}
        assertContentEquals(File(root, "in/random.bin").readBytes(), File(root, "back/in/random.bin").readBytes())
        assertTrue(File(root, "back/in/empty").isDirectory)
        assertEquals("x", File(root, "back/in/sub/é/deep.bin").readText())
        assertTrue(Archives.contents(FileSystem.SYSTEM, "$root/out.zip", 100).any { it.name == "in/été.txt" })
    }

    @Test
    fun anArchiveCannotWriteOutsideItsFolder() {
        ZipOutputStream(File(root, "evil.zip").outputStream()).use { z ->
            for (n in listOf("../escaped.txt", "ok/../../escaped2.txt", "fine.txt")) {
                z.putNextEntry(ZipEntry(n)); z.write(1); z.closeEntry()
            }
        }
        runCatching { Archives.extract(FileSystem.SYSTEM, "$root/evil.zip", "$root/dest/inner", { false }) {} }
        assertFalse(File(root, "dest/escaped.txt").exists())
        assertFalse(File(root, "escaped.txt").exists())
        assertFalse(File(root, "escaped2.txt").exists())
        assertFalse(File(root, "dest/escaped2.txt").exists())
    }

    @Test
    fun tarAndGzipFromTheSystemTools() {
        file("t/${"long".repeat(40)}.txt", "L"); file("t/a/b.txt", "B")
        fun run(vararg c: String) = assertEquals(0, ProcessBuilder(*c).directory(root).inheritIO().start().waitFor())
        run("tar", "-czf", "x.tar.gz", "t"); run("tar", "--format=posix", "-cf", "y.tar", "t/a"); run("sh", "-c", "gzip -c t/a/b.txt > b.txt.gz")
        assertEquals(2, Archives.extract(FileSystem.SYSTEM, "$root/x.tar.gz", "$root/ex", { false }) {})
        assertEquals("L", File(root, "ex/t/${"long".repeat(40)}.txt").readText())
        assertEquals(1, Archives.extract(FileSystem.SYSTEM, "$root/y.tar", "$root/ey", { false }) {})
        assertEquals("B", File(root, "ey/t/a/b.txt").readText())
        Archives.extract(FileSystem.SYSTEM, "$root/b.txt.gz", "$root/ez", { false }) {}
        assertEquals("B", File(root, "ez/b.txt").readText())
        assertTrue(Archives.contents(FileSystem.SYSTEM, "$root/x.tar.gz", 100).any { it.name == "t/a/b.txt" })
    }

    @Test
    fun searchAndAnalysis() {
        val same = "0123456789".repeat(3000)
        file("s/photos/one.jpg", same); file("s/backup/one copy.jpg", same); file("s/backup/other.jpg", same.reversed()); file("s/.secret/hidden.jpg", "h"); dir("s/void")
        val found = engine.search(listOf("$root/s"), Query(kind = Kind.Image)) {}
        assertEquals(3, found.size)
        assertEquals(4, engine.search(listOf("$root/s"), Query(kind = Kind.Image, hidden = true)) {}.size)
        assertEquals(listOf("one copy.jpg"), engine.search(listOf("$root/s"), Query(text = "COPY")) {}.map { it.name })
        val a = engine.analyze("$root/s")
        assertEquals(1, a.duplicates.size)
        assertEquals(setOf("one.jpg", "one copy.jpg"), a.duplicates[0].map { it.name }.toSet())
        assertEquals(listOf("void"), a.emptyFolders.map { it.name })
        assertEquals("backup", a.folders.first().first.name)
    }

    @Test
    fun renameAndText() {
        file("r/a.txt", "hello")
        engine.rename("$root/r/a.txt", "A.txt")
        assertEquals(listOf("A.txt"), names(File(root, "r")))
        file("r/b.txt", "keep")
        assertTrue(runCatching { engine.rename("$root/r/A.txt", "b.txt") }.isFailure, "a rename never replaces a file")
        assertEquals("keep", File(root, "r/b.txt").readText())
        engine.writeText("$root/r/A.txt", "changed")
        assertEquals("changed" to false, engine.readText("$root/r/A.txt"))
        assertEquals("cha" to true, engine.readText("$root/r/A.txt", 3))
    }
}
