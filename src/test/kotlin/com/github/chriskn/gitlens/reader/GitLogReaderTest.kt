package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.Identity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.BufferedReader
import java.io.StringReader
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class GitLogReaderTest {

    private val none = ReadWindow(null, null)

    private fun read(repo: TestRepo, window: ReadWindow = none, ignoreMerges: Boolean = true, processes: Int = 4, minChunk: Int = 1): RawHistory =
        GitLogReader(repo.dir, minChunk).read(repo.head(), window, ignoreMerges, processes)

    // ------------------------------------------------------------------ the basics

    @Test
    fun `commits, authors, dates and files are read in committer date order`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val h = read(repo)
        assertEquals(2, h.commits.size)
        assertEquals("fix: handle empty invoice", h.commits[0].message.trim())
        assertEquals("Other Author", h.commits[0].authorName)
        assertEquals("other@example.test", h.commits[0].authorEmail)
        assertEquals(Instant.parse("2026-03-31T10:00:00Z"), h.commits[0].committedAt)
        assertEquals("feat: add invoice service", h.commits[1].message.trim())
        assertEquals(2, h.totalCommits)
        assertEquals(0, h.mergeCommits)
    }

    @Test
    fun `added and modified files with their line counts`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val h = read(repo)
        val first = h.commits[1].changes.single()
        assertEquals("src/main/java/a/Invoice.java", first.path)
        assertEquals(ChangeType.ADDED, first.changeType)
        assertEquals(2, first.linesAdded)
        assertEquals(0, first.linesDeleted)
        val second = h.commits[0].changes.single()
        assertEquals(ChangeType.MODIFIED, second.changeType)
        assertEquals(1, second.linesAdded)
        assertEquals(1, second.linesDeleted)
    }

    @Test
    fun `a deleted file is reported as deleted`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        repo.git("rm", "-q", "src/main/java/a/Invoice.java")
        repo.commitAll("remove invoice", date = "2026-04-01T10:00:00Z")
        val change = read(repo).commits[0].changes.single()
        assertEquals(ChangeType.DELETED, change.changeType)
        assertEquals(2, change.linesDeleted)
    }

    @Test
    fun `a commit without files has no changes`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        repo.commitAll("chore: empty", date = "2026-04-02T10:00:00Z", allowEmpty = true)
        assertTrue(read(repo).commits[0].changes.isEmpty())
    }

    // ------------------------------------------------------------------ renames, binaries, odd paths

    @Test
    fun `a renamed file keeps its old path`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("src/Old.java", (1..20).joinToString("\n") { "line $it" } + "\n")
        repo.commitAll("add", date = "2026-01-01T10:00:00Z")
        repo.git("mv", "src/Old.java", "src/New.java")
        repo.commitAll("rename", date = "2026-01-02T10:00:00Z")
        val change = read(repo).commits[0].changes.single()
        assertEquals(ChangeType.RENAMED, change.changeType)
        assertEquals("src/New.java", change.path)
        assertEquals("src/Old.java", change.oldPath)
        assertEquals(0, change.linesAdded)
    }

    @Test
    fun `a rename of a directory is written with braces and parsed`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("a/old/F.java", (1..20).joinToString("\n") { "line $it" } + "\n")
        repo.commitAll("add", date = "2026-01-01T10:00:00Z")
        repo.git("mv", "a/old", "a/neu")
        repo.commitAll("rename dir", date = "2026-01-02T10:00:00Z")
        val change = read(repo).commits[0].changes.single()
        assertEquals("a/neu/F.java", change.path)
        assertEquals("a/old/F.java", change.oldPath)
    }

    @Test
    fun `a binary file counts for the commit but not for the lines`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.writeBytes("img/logo.png", byteArrayOf(0, 1, 2, 3, 0, 0, 5, 6, 0))
        repo.commitAll("add logo", date = "2026-01-01T10:00:00Z")
        val change = read(repo).commits[0].changes.single()
        assertTrue(change.isBinary)
        assertEquals(0, change.linesAdded)
        assertEquals(0, change.linesDeleted)
    }

    @Test
    fun `paths with spaces and non ascii characters are read as they are`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("src/Größe und Maß.java", "class A {}\n")
        repo.commitAll("umlauts", date = "2026-01-01T10:00:00Z")
        assertEquals("src/Größe und Maß.java", read(repo).commits[0].changes.single().path)
    }

    @Test
    fun `git quoting of special characters is undone`() {
        assertEquals("a\tb", LogParser.unquote("\"a\\tb\""))
        assertEquals("say \"hi\"", LogParser.unquote("\"say \\\"hi\\\"\""))
        assertEquals("back\\slash", LogParser.unquote("\"back\\\\slash\""))
        assertEquals("ü", LogParser.unquote("\"\\303\\274\""))
        assertEquals("plain", LogParser.unquote("plain"))
    }

    @Test
    fun `rename notations are parsed`() {
        assertEquals("a.txt" to "b.txt", LogParser.parseRename("a.txt => b.txt"))
        assertEquals("src/old/F.java" to "src/new/F.java", LogParser.parseRename("src/{old => new}/F.java"))
        assertEquals("src/F.java" to "src/main/F.java", LogParser.parseRename("src/{ => main}/F.java"))
        assertEquals("src/main/F.java" to "src/F.java", LogParser.parseRename("src/{main => }/F.java"))
        assertNull(LogParser.parseRename("src/plain.txt"))
    }

    // ------------------------------------------------------------------ messages

    @Test
    fun `a multi line message is kept whole`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("a.txt", "x\n")
        repo.git("add", "-A")
        repo.git("commit", "-q", "-m", "subject line", "-m", "second paragraph\nwith two lines", date = "2026-01-01T10:00:00Z")
        val message = read(repo).commits[0].message
        assertTrue(message.startsWith("subject line"))
        assertTrue(message.contains("second paragraph\nwith two lines"), message)
    }

    @Test
    fun `a message in another encoding is converted to UTF-8`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("a.txt", "x\n")
        repo.git("add", "-A")
        val msg = Files.createTempFile("msg", ".txt")
        Files.write(msg, "feat: Größe ändern\n".toByteArray(Charsets.ISO_8859_1))
        repo.git("-c", "i18n.commitEncoding=ISO-8859-1", "commit", "-q", "-F", msg.toString(), date = "2026-01-01T10:00:00Z")
        assertEquals("feat: Größe ändern", read(repo).commits[0].message.trim())
    }

    @Test
    fun `invalid bytes in a message do not stop the reader`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("a.txt", "x\n")
        repo.git("add", "-A")
        val msg = Files.createTempFile("msg", ".txt")
        Files.write(msg, byteArrayOf('o'.code.toByte(), 'k'.code.toByte(), ' '.code.toByte(), 0xFF.toByte(), 0xFE.toByte(), '\n'.code.toByte()))
        repo.git("commit", "-q", "-F", msg.toString(), date = "2026-01-01T10:00:00Z")
        val message = read(repo).commits[0].message
        assertTrue(message.startsWith("ok"), message)
    }

    // ------------------------------------------------------------------ identities and time

    @Test
    fun `the mailmap maps author identities`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write(".mailmap", "Proper Name <proper@example.test> <old@example.test>\n")
        repo.commit("work", mapOf("a.txt" to "x\n"), author = "Old Alias", email = "old@example.test", date = "2026-01-01T10:00:00Z")
        val c = read(repo).commits[0]
        assertEquals("Proper Name", c.authorName)
        assertEquals("proper@example.test", c.authorEmail)
    }

    @Test
    fun `check mailmap maps other identities too`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write(".mailmap", "Proper Name <proper@example.test> <old@example.test>\n")
        repo.commit("work", mapOf("a.txt" to "x\n"), date = "2026-01-01T10:00:00Z")
        val mapped = GitCli.checkMailmap(repo.dir, listOf(Identity("Old Alias", "old@example.test"), Identity("Someone", "else@example.test")))
        assertEquals(Identity("Proper Name", "proper@example.test"), mapped[Identity("Old Alias", "old@example.test")])
        assertEquals(Identity("Someone", "else@example.test"), mapped[Identity("Someone", "else@example.test")])
    }

    @Test
    fun `the committer offset is kept for the local time`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("tokyo", mapOf("a.txt" to "x\n"), date = "2026-03-31T10:00:00+0900")
        repo.commit("la", mapOf("a.txt" to "y\n"), date = "2026-04-01T10:00:00-0800")
        val h = read(repo)
        assertEquals(-8 * 3600, h.commits[0].zoneOffsetSeconds)
        assertEquals(Instant.parse("2026-04-01T18:00:00Z"), h.commits[0].committedAt)
        assertEquals(9 * 3600, h.commits[1].zoneOffsetSeconds)
        assertEquals(Instant.parse("2026-03-31T01:00:00Z"), h.commits[1].committedAt)
    }

    // ------------------------------------------------------------------ the window

    @Test
    fun `since keeps newer commits and counts only the window`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val h = read(repo, ReadWindow(Instant.parse("2025-12-31T00:00:00Z"), null))
        assertEquals(1, h.commits.size)
        assertEquals(1, h.totalCommits)
        assertEquals("fix: handle empty invoice", h.commits[0].message.trim())
    }

    @Test
    fun `until includes the commits of its last second`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val h = read(repo, ReadWindow(null, Instant.parse("2025-03-31T23:59:59Z")))
        assertEquals(1, h.commits.size)
        assertEquals("feat: add invoice service", h.commits[0].message.trim())
    }

    @Test
    fun `an empty window gives an empty history`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val h = read(repo, ReadWindow(Instant.parse("2030-01-01T00:00:00Z"), null))
        assertTrue(h.commits.isEmpty())
        assertEquals(0, h.totalCommits)
    }

    // ------------------------------------------------------------------ merges

    private fun repoWithMerge(dir: Path): TestRepo {
        val repo = TestRepo(dir)
        repo.commit("base", mapOf("a.txt" to "1\n"), date = "2026-01-01T10:00:00Z")
        repo.git("checkout", "-q", "-b", "feature")
        repo.commit("on feature", mapOf("b.txt" to "2\n"), date = "2026-01-02T10:00:00Z")
        repo.git("checkout", "-q", "main")
        repo.commit("on main", mapOf("c.txt" to "3\n"), date = "2026-01-03T10:00:00Z")
        repo.git("merge", "-q", "--no-ff", "feature", "-m", "Merge branch feature", date = "2026-01-04T10:00:00Z")
        return repo
    }

    @Test
    fun `merges are counted and left out by default`(@TempDir dir: Path) {
        val repo = repoWithMerge(dir)
        val h = read(repo)
        assertEquals(4, h.totalCommits)
        assertEquals(1, h.mergeCommits)
        assertEquals(3, h.commits.size)
        assertTrue(h.commits.none { it.isMerge })
    }

    @Test
    fun `merges can be read with the changes against the first parent`(@TempDir dir: Path) {
        val repo = repoWithMerge(dir)
        val h = read(repo, ignoreMerges = false)
        assertEquals(4, h.commits.size)
        val merge = h.commits.single { it.isMerge }
        assertEquals(listOf("b.txt"), merge.changes.map { it.path })
    }

    // ------------------------------------------------------------------ chunks and processes

    @Test
    fun `the result does not depend on the number of processes`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repeat(12) { i ->
            repo.commit("commit $i", mapOf("f${i % 3}.txt" to "line $i\n".repeat(i + 1)), date = "2026-01-%02dT10:00:00Z".format(i + 1))
        }
        val one = read(repo, processes = 1, minChunk = 100)
        val many = read(repo, processes = 6, minChunk = 1)
        assertEquals(one.commits, many.commits)
        assertEquals(12, many.commits.size)
    }

    @Test
    fun `more processes than commits are reduced`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertEquals(2, read(repo, processes = 14, minChunk = 1).commits.size)
    }

    // ------------------------------------------------------------------ the repository itself

    @Test
    fun `a shallow clone is detected`(@TempDir dir: Path, @TempDir other: Path) {
        val origin = TestRepo.twoCommits(dir)
        val clone = other.resolve("clone")
        val p = ProcessBuilder("git", "clone", "-q", "--depth", "1", dir.toUri().toString(), clone.toString()).redirectErrorStream(true).start()
        p.inputStream.readAllBytes()
        assertEquals(0, p.waitFor())
        val h = GitLogReader(clone, 1).read(origin.head(), none, true, 2)
        assertTrue(h.shallow)
        assertEquals(1, h.commits.size)
    }

    @Test
    fun `a normal repository is not shallow`(@TempDir dir: Path) {
        assertFalse(read(TestRepo.twoCommits(dir)).shallow)
    }

    @Test
    fun `a directory that is not a repository fails with a git message`(@TempDir dir: Path) {
        val e = assertThrows<GitException> { GitLogReader(dir).read("HEAD", none, true, 2) }
        assertNotNull(e.message)
    }

    // ------------------------------------------------------------------ git itself

    @Test
    fun `the git version is parsed`() {
        assertEquals(GitCli.GitVersion(2, 45), GitCli.parseVersion("git version 2.45.1.windows.1"))
        assertEquals(GitCli.GitVersion(2, 31), GitCli.parseVersion("git version 2.31.0"))
        assertNull(GitCli.parseVersion("not git"))
    }

    @Test
    fun `an old git is rejected by the comparison`() {
        assertTrue(GitCli.GitVersion(2, 30) < GitCli.MIN_VERSION)
        assertTrue(GitCli.GitVersion(2, 31) >= GitCli.MIN_VERSION)
        assertTrue(GitCli.GitVersion(3, 0) > GitCli.MIN_VERSION)
    }

    @Test
    fun `the installed git is accepted`() {
        GitCli.requireVersion()
    }

    @Test
    fun `a user configuration does not change the result`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val plain = read(repo)
        // Settings a developer might have: another diff algorithm, no renames, prefixes, a pager.
        repo.git("config", "diff.algorithm", "patience")
        repo.git("config", "diff.renames", "false")
        repo.git("config", "diff.noprefix", "true")
        repo.git("config", "core.pager", "false")
        repo.git("config", "log.showSignature", "true")
        assertEquals(plain.commits, read(repo).commits)
    }

    // ------------------------------------------------------------------ cases from the plan

    @Test
    fun `a submodule in the tree is an ordinary change and does not stop the reader`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("base", mapOf("a.txt" to "x\n"), date = "2026-01-01T10:00:00Z")
        repo.git("update-index", "--add", "--cacheinfo", "160000,953e057dc81d3458935a18d1184c386b0f6b5738,libs/sub")
        repo.git("commit", "-q", "-m", "add submodule", date = "2026-01-02T10:00:00Z")
        val c = read(repo).commits[0]
        assertEquals(listOf("libs/sub"), c.changes.map { it.path })
    }

    @Test
    fun `a clock that is behind hides the newer parent at a since cut, a limit of git that the plan documents`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("parent", mapOf("a.txt" to "1" + System.lineSeparator()), date = "2026-01-10T10:00:00Z")
        repo.commit("child with a clock that is behind", mapOf("a.txt" to "2" + System.lineSeparator()), date = "2026-01-05T10:00:00Z")
        // Without a window both commits are read.
        assertEquals(2, read(repo).commits.size)
        // Git compares the committer date of every commit with since. The tip is dated before since, so the walk stops there
        // and the parent, which is newer, is not reached (PLAN-PRD section 2.3, point 8: rebase and clock skew).
        val cut = read(repo, ReadWindow(Instant.parse("2026-01-08T00:00:00Z"), null))
        assertEquals(0, cut.commits.size)
    }

    @Test
    fun `a repository that has only merge commits besides the first one is read`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("base", mapOf("a.txt" to "1\n"), date = "2026-01-01T10:00:00Z")
        repo.git("checkout", "-q", "-b", "side")
        repo.commit("side", mapOf("b.txt" to "2\n"), date = "2026-01-02T10:00:00Z")
        repo.git("checkout", "-q", "main")
        repo.git("merge", "-q", "--no-ff", "side", "-m", "merge", date = "2026-01-03T10:00:00Z")
        val h = read(repo)
        assertEquals(1, h.mergeCommits)
        assertEquals(3, h.totalCommits)
    }

    @Test
    fun `a missing git executable is reported with a clear message`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        GitCli.executable = "definitely-not-a-git"
        try {
            val e = assertThrows<GitException> { GitLogReader(repo.dir).read("HEAD", none, true, 2) }
            assertTrue(e.message!!.contains("git"), e.message)
        } finally {
            GitCli.executable = "git"
        }
    }

    // ------------------------------------------------------------------ the parser alone

    @Test
    fun `the parser reads a header, a message and file lines`() {
        val out = "\u0001abc\u0000Ann\u0000ann@x.test\u00001700000000\u00002023-11-14T23:13:20+01:00\u0000p1\u0000subject\n\nbody\u0002\n\n3\t1\tsrc/A.java\n-\t-\timg.png\n create mode 100644 src/A.java\n"
        val c = LogParser.parse(BufferedReader(StringReader(out))).single()
        assertEquals("abc", c.sha)
        assertEquals("subject\n\nbody", c.message)
        assertEquals(3600, c.zoneOffsetSeconds)
        assertEquals(ChangeType.ADDED, c.changes[0].changeType)
        assertTrue(c.changes[1].isBinary)
        assertFalse(c.isMerge)
    }
}
