package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.fixtures.TestRepo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class BlobReaderTest {

    private fun read(repo: TestRepo, sha: String = repo.head(), accept: (String) -> Boolean = { it.endsWith(".java") }) =
        BlobReader.readFiles(repo.dir, sha, accept) { path, text -> path to text }

    @Test
    fun `files are read from the commit, not from the working tree`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        val first = repo.commit("one", mapOf("A.java" to "class A { int old; }\n"), date = "2026-01-01T10:00:00Z")
        repo.commit("two", mapOf("A.java" to "class A { int changed; }\n"), date = "2026-01-02T10:00:00Z")
        repo.write("A.java", "class A { int dirty; }\n")
        assertEquals("class A { int old; }\n", read(repo, first).items.single().second)
        assertEquals("class A { int changed; }\n", read(repo).items.single().second)
    }

    @Test
    fun `the filter decides which files are read`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("files", mapOf("A.java" to "a\n", "B.kt" to "b\n", "docs/readme.md" to "c\n"), date = "2026-01-01T10:00:00Z")
        assertEquals(listOf("A.java"), read(repo).items.map { it.first })
        assertEquals(setOf("A.java", "B.kt"), read(repo, accept = { it.endsWith(".java") || it.endsWith(".kt") }).items.map { it.first }.toSet())
    }

    @Test
    fun `a submodule is skipped and does not stop the reader`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("base", mapOf("A.java" to "class A {}\n"), date = "2026-01-01T10:00:00Z")
        repo.git("update-index", "--add", "--cacheinfo", "160000,953e057dc81d3458935a18d1184c386b0f6b5738,libs/Sub.java")
        repo.git("commit", "-q", "-m", "add submodule", date = "2026-01-02T10:00:00Z")
        val scan = read(repo)
        assertEquals(listOf("A.java"), scan.items.map { it.first })
        assertTrue(scan.skipped.isEmpty())
    }

    @Test
    fun `text that is not valid utf 8 is decoded with replacement characters`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.writeBytes("A.java", byteArrayOf('/'.code.toByte(), '/'.code.toByte(), ' '.code.toByte(), 0xE4.toByte(), '\n'.code.toByte(), 'c'.code.toByte()))
        repo.commitAll("latin one", date = "2026-01-01T10:00:00Z")
        val text = read(repo).items.single().second
        assertTrue(text.startsWith("// "), text)
        assertTrue(text.contains('�'))
    }

    @Test
    fun `an empty tree gives an empty result`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commitAll("empty", date = "2026-01-01T10:00:00Z", allowEmpty = true)
        assertTrue(read(repo).items.isEmpty())
    }

    @Test
    fun `files in directories are read with their full path`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("deep", mapOf("a/b/c/D.java" to "class D {}\n"), date = "2026-01-01T10:00:00Z")
        assertEquals("a/b/c/D.java", read(repo).items.single().first)
    }
}
