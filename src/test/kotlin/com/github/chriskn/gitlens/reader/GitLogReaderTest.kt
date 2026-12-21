package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.ReadWindow
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.StringReader
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class GitLogReaderTest {

    private val none = ReadWindow(null, null)

    private fun read(
        repo: TestRepo,
        window: ReadWindow = none,
        ignoreMerges: Boolean = true,
        processes: Int = 4,
        minChunk: Int = 1
    ): RawHistory =
        GitLogReader(repo.dir, minChunk).read(repo.head(), window, ignoreMerges, processes)

    // ------------------------------------------------------------------ the basics

    @Test
    fun `commits, authors, dates and files are read in committer date order`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val h = read(repo)
        assertThat(h.commits.size).isEqualTo(2)
        assertThat(h.commits[0].message.trim()).isEqualTo("fix: handle empty invoice")
        assertThat(h.commits[0].authorName).isEqualTo("Other Author")
        assertThat(h.commits[0].authorEmail).isEqualTo("other@example.test")
        assertThat(h.commits[0].committed.instant).isEqualTo(Instant.parse("2026-03-31T10:00:00Z"))
        assertThat(h.commits[1].message.trim()).isEqualTo("feat: add invoice service")
        assertThat(h.totalCommits).isEqualTo(2)
        assertThat(h.mergeCommits).isEqualTo(0)
    }

    @Test
    fun `added and modified files with their line counts`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val h = read(repo)
        val first = h.commits[1].changes.single()
        assertThat(first.path).isEqualTo("src/main/java/a/Invoice.java")
        assertThat(first.changeType).isEqualTo(ChangeType.ADDED)
        assertThat(first.linesAdded).isEqualTo(2)
        assertThat(first.linesDeleted).isEqualTo(0)
        val second = h.commits[0].changes.single()
        assertThat(second.changeType).isEqualTo(ChangeType.MODIFIED)
        assertThat(second.linesAdded).isEqualTo(1)
        assertThat(second.linesDeleted).isEqualTo(1)
    }

    @Test
    fun `a deleted file is reported as deleted`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        repo.git("rm", "-q", "src/main/java/a/Invoice.java")
        repo.commitAll("remove invoice", date = "2026-04-01T10:00:00Z")
        val change = read(repo).commits[0].changes.single()
        assertThat(change.changeType).isEqualTo(ChangeType.DELETED)
        assertThat(change.linesDeleted).isEqualTo(2)
    }

    @Test
    fun `a commit without files has no changes`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        repo.commitAll("chore: empty", date = "2026-04-02T10:00:00Z", allowEmpty = true)
        assertThat(read(repo).commits[0].changes).isEmpty()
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
        assertThat(change.changeType).isEqualTo(ChangeType.RENAMED)
        assertThat(change.path).isEqualTo("src/New.java")
        assertThat(change.oldPath).isEqualTo("src/Old.java")
        assertThat(change.linesAdded).isEqualTo(0)
    }

    @Test
    fun `a rename of a directory is written with braces and parsed`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("a/old/F.java", (1..20).joinToString("\n") { "line $it" } + "\n")
        repo.commitAll("add", date = "2026-01-01T10:00:00Z")
        repo.git("mv", "a/old", "a/neu")
        repo.commitAll("rename dir", date = "2026-01-02T10:00:00Z")
        val change = read(repo).commits[0].changes.single()
        assertThat(change.path).isEqualTo("a/neu/F.java")
        assertThat(change.oldPath).isEqualTo("a/old/F.java")
    }

    @Test
    fun `a renamed path with braces in it keeps both paths`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.stage("src/{x}/A.java", "class A {}\nline 2\nline 3\n")
        repo.commitStaged("add", date = "2026-01-01T10:00:00Z")
        repo.unstage("src/{x}/A.java")
        repo.stage("src/{x}/B.java", "class A {}\nline 2\nline 3\n")
        repo.commitStaged("rename", date = "2026-01-02T10:00:00Z")
        val change = read(repo).commits[0].changes.single()
        assertThat(change.changeType).isEqualTo(ChangeType.RENAMED)
        assertThat(change.path).isEqualTo("src/{x}/B.java")
        assertThat(change.oldPath).isEqualTo("src/{x}/A.java")
    }

    @Test
    fun `a path that git quotes and a character outside the BMP is read as it is`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        val quoted = "src/tab\t😀.txt"
        repo.stage(quoted, "x\n")
        repo.stage("src/tab\there.txt", "y\n")
        repo.commitStaged("odd names", date = "2026-01-01T10:00:00Z")
        val paths = read(repo).commits.single().changes.map { it.path }
        assertThat(paths).containsExactlyInAnyOrder(quoted, "src/tab\there.txt")
    }

    @Test
    fun `a binary file counts for the commit but not for the lines`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.writeBytes("img/logo.png", byteArrayOf(0, 1, 2, 3, 0, 0, 5, 6, 0))
        repo.commitAll("add logo", date = "2026-01-01T10:00:00Z")
        val change = read(repo).commits[0].changes.single()
        assertThat(change.isBinary).isTrue()
        assertThat(change.linesAdded).isEqualTo(0)
        assertThat(change.linesDeleted).isEqualTo(0)
    }

    @Test
    fun `paths with spaces and non ascii characters are read as they are`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("src/Größe und Maß.java", "class A {}\n")
        repo.commitAll("umlauts", date = "2026-01-01T10:00:00Z")
        assertThat(read(repo).commits[0].changes.single().path).isEqualTo("src/Größe und Maß.java")
    }

    @Test
    fun `a path with an arrow, a backslash and a line break is read as it is`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        val odd = listOf("src/a => b.txt", "src/back\\slash.txt", "src/line\nbreak.txt")
        odd.forEach { repo.stage(it, "x\n") }
        repo.commitStaged("odd names", date = "2026-01-01T10:00:00Z")
        assertThat(read(repo).commits.single().changes.map { it.path }).containsExactlyInAnyOrderElementsOf(odd)
    }

    // ------------------------------------------------------------------ messages

    @Test
    fun `a multi line message is kept whole`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("a.txt", "x\n")
        repo.git("add", "-A")
        repo.git(
            "commit",
            "-q",
            "-m",
            "subject line",
            "-m",
            "second paragraph\nwith two lines",
            date = "2026-01-01T10:00:00Z"
        )
        val message = read(repo).commits[0].message
        assertThat(message).startsWith("subject line")
        assertThat(message.contains("second paragraph\nwith two lines")).describedAs("%s", message).isTrue()
    }

    @Test
    fun `a message in another encoding is converted to UTF-8`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("a.txt", "x\n")
        repo.git("add", "-A")
        val msg = Files.createTempFile("msg", ".txt")
        Files.write(msg, "feat: Größe ändern\n".toByteArray(Charsets.ISO_8859_1))
        repo.git(
            "-c",
            "i18n.commitEncoding=ISO-8859-1",
            "commit",
            "-q",
            "-F",
            msg.toString(),
            date = "2026-01-01T10:00:00Z"
        )
        assertThat(read(repo).commits[0].message.trim()).isEqualTo("feat: Größe ändern")
    }

    @Test
    fun `invalid bytes in a message do not stop the reader`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("a.txt", "x\n")
        repo.git("add", "-A")
        val msg = Files.createTempFile("msg", ".txt")
        Files.write(
            msg,
            byteArrayOf(
                'o'.code.toByte(),
                'k'.code.toByte(),
                ' '.code.toByte(),
                0xFF.toByte(),
                0xFE.toByte(),
                '\n'.code.toByte()
            )
        )
        repo.git("commit", "-q", "-F", msg.toString(), date = "2026-01-01T10:00:00Z")
        val message = read(repo).commits[0].message
        assertThat(message.startsWith("ok")).describedAs("%s", message).isTrue()
    }

    // ------------------------------------------------------------------ identities and time

    @Test
    fun `the mailmap maps author identities`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write(".mailmap", "Proper Name <proper@example.test> <old@example.test>\n")
        repo.commit(
            "work",
            mapOf("a.txt" to "x\n"),
            author = "Old Alias",
            email = "old@example.test",
            date = "2026-01-01T10:00:00Z"
        )
        val c = read(repo).commits[0]
        assertThat(c.authorName).isEqualTo("Proper Name")
        assertThat(c.authorEmail).isEqualTo("proper@example.test")
    }

    @Test
    fun `a mailmap file of the user configuration does not change the identities`(
        @TempDir dir: Path,
        @TempDir other: Path
    ) {
        val repo = TestRepo(dir)
        val theirs = other.resolve("mailmap")
        Files.writeString(theirs, "Zed Zulu <zed@example.test> <old@example.test>\n")
        repo.git("config", "mailmap.file", theirs.toString())
        repo.commit(
            "work",
            mapOf("a.txt" to "x\n"),
            author = "Old Alias",
            email = "old@example.test",
            date = "2026-01-01T10:00:00Z"
        )
        val c = read(repo).commits[0]
        assertThat(c.authorName).isEqualTo("Old Alias")
        assertThat(c.authorEmail).isEqualTo("old@example.test")
    }

    @Test
    fun `a rename limit of the user configuration does not change the renames`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.git("config", "diff.renameLimit", "1")
        val body = (1..30).joinToString("\n") { "line $it" } + "\n"
        for (name in listOf("A", "B", "C")) repo.write("src/$name.java", body.replace("line 5", "line $name"))
        repo.commitAll("add", date = "2026-01-01T10:00:00Z")
        for (name in listOf("A", "B", "C")) {
            repo.git("mv", "src/$name.java", "src/$name$name.java")
            repo.write("src/$name$name.java", body.replace("line 5", "line $name").replace("line 9", "line nine"))
        }
        repo.commitAll("rename", date = "2026-01-02T10:00:00Z")
        val changes = read(repo).commits[0].changes
        assertThat(changes.map { it.changeType }).containsOnly(ChangeType.RENAMED)
        assertThat(changes).hasSize(3)
    }

    @Test
    fun `git's message about skipped rename detection is recognised`() {
        val message = "warning: exhaustive rename detection was skipped due to too many files.\n" +
            "warning: you may want to set your diff.renameLimit variable to at least 9 and retry the command.\n"
        assertThat(GitLogReader.renameDetectionSkipped(message)).isTrue()
        assertThat(GitLogReader.renameDetectionSkipped("")).isFalse()
        assertThat(GitLogReader.renameDetectionSkipped("warning: something else\n")).isFalse()
    }

    @Test
    fun `check mailmap maps other identities too`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write(".mailmap", "Proper Name <proper@example.test> <old@example.test>\n")
        repo.commit("work", mapOf("a.txt" to "x\n"), date = "2026-01-01T10:00:00Z")
        val mapped = GitCli.checkMailmap(
            repo.dir,
            listOf(Identity("Old Alias", "old@example.test"), Identity("Someone", "else@example.test"))
        )
        assertThat(
            mapped[Identity("Old Alias", "old@example.test")]
        ).isEqualTo(Identity("Proper Name", "proper@example.test"))
        assertThat(mapped[Identity("Someone", "else@example.test")]).isEqualTo(Identity("Someone", "else@example.test"))
    }

    @Test
    fun `the committer offset is kept for the local time`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("tokyo", mapOf("a.txt" to "x\n"), date = "2026-03-31T10:00:00+0900")
        repo.commit("la", mapOf("a.txt" to "y\n"), date = "2026-04-01T10:00:00-0800")
        val h = read(repo)
        assertThat(h.commits[0].committed.offsetSeconds).isEqualTo(-8 * 3600)
        assertThat(h.commits[0].committed.instant).isEqualTo(Instant.parse("2026-04-01T18:00:00Z"))
        assertThat(h.commits[1].committed.offsetSeconds).isEqualTo(9 * 3600)
        assertThat(h.commits[1].committed.instant).isEqualTo(Instant.parse("2026-03-31T01:00:00Z"))
    }

    @Test
    fun `the committer date and offset are read, not the author's`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit(
            "rebased",
            mapOf("a.txt" to "x"),
            date = "2026-01-10T10:00:00+0100",
            committer = TestRepo.Committer(date = "2026-03-02T10:00:00-0500")
        )
        val c = read(repo).commits.single()
        assertThat(c.committed.instant).isEqualTo(Instant.parse("2026-03-02T15:00:00Z"))
        assertThat(c.committed.offsetSeconds).isEqualTo(-5 * 3600)
    }

    @Test
    fun `the window follows the committer date, not the author date`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit(
            "rebased",
            mapOf("a.txt" to "x"),
            date = "2026-01-10T10:00:00Z",
            committer = TestRepo.Committer(date = "2026-03-02T10:00:00Z")
        )
        val march = ReadWindow(Instant.parse("2026-03-01T00:00:00Z"), null)
        val january = ReadWindow(null, Instant.parse("2026-01-31T23:59:59Z"))
        assertThat(read(repo, march).commits).hasSize(1)
        assertThat(read(repo, january).commits).isEmpty()
    }

    // ------------------------------------------------------------------ the window

    @Test
    fun `since keeps newer commits and counts only the window`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val h = read(repo, ReadWindow(Instant.parse("2025-12-31T00:00:00Z"), null))
        assertThat(h.commits.size).isEqualTo(1)
        assertThat(h.totalCommits).isEqualTo(1)
        assertThat(h.commits[0].message.trim()).isEqualTo("fix: handle empty invoice")
    }

    @Test
    fun `until includes the commits of its last second`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val h = read(repo, ReadWindow(null, Instant.parse("2025-03-31T23:59:59Z")))
        assertThat(h.commits.size).isEqualTo(1)
        assertThat(h.commits[0].message.trim()).isEqualTo("feat: add invoice service")
    }

    @Test
    fun `an empty window gives an empty history`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val h = read(repo, ReadWindow(Instant.parse("2030-01-01T00:00:00Z"), null))
        assertThat(h.commits).isEmpty()
        assertThat(h.totalCommits).isEqualTo(0)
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
        assertThat(h.totalCommits).isEqualTo(4)
        assertThat(h.mergeCommits).isEqualTo(1)
        assertThat(h.commits.size).isEqualTo(3)
        assertThat(h.commits.none { it.isMerge }).isTrue()
    }

    @Test
    fun `merges can be read with the changes against the first parent`(@TempDir dir: Path) {
        val repo = repoWithMerge(dir)
        val h = read(repo, ignoreMerges = false)
        assertThat(h.commits.size).isEqualTo(4)
        val merge = h.commits.single { it.isMerge }
        assertThat(merge.changes.map { it.path }).isEqualTo(listOf("b.txt"))
    }

    // ------------------------------------------------------------------ chunks and processes

    @Test
    fun `the result does not depend on the number of processes`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repeat(12) { i ->
            repo.commit(
                "commit $i",
                mapOf("f${i % 3}.txt" to "line $i\n".repeat(i + 1)),
                date = "2026-01-%02dT10:00:00Z".format(i + 1)
            )
        }
        val one = read(repo, processes = 1, minChunk = 100)
        val many = read(repo, processes = 6, minChunk = 1)
        assertThat(many.commits).isEqualTo(one.commits)
        assertThat(many.commits.size).isEqualTo(12)
    }

    @Test
    fun `more processes than commits are reduced`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(read(repo, processes = 14, minChunk = 1).commits.size).isEqualTo(2)
    }

    // ------------------------------------------------------------------ the repository itself

    @Test
    fun `a shallow clone is detected`(@TempDir dir: Path, @TempDir other: Path) {
        val origin = TestRepo.twoCommits(dir)
        val clone = other.resolve("clone")
        val p = ProcessBuilder(
            "git",
            "clone",
            "-q",
            "--depth",
            "1",
            dir.toUri().toString(),
            clone.toString()
        ).redirectErrorStream(true).start()
        p.inputStream.readAllBytes()
        assertThat(p.waitFor()).isEqualTo(0)
        val h = GitLogReader(clone, 1).read(origin.head(), none, true, 2)
        assertThat(h.shallow).isTrue()
        assertThat(h.commits.size).isEqualTo(1)
    }

    @Test
    fun `a normal repository is not shallow`(@TempDir dir: Path) {
        assertThat(read(TestRepo.twoCommits(dir)).shallow).isFalse()
    }

    @Test
    fun `a directory that is not a repository fails with a git message`(@TempDir dir: Path) {
        val e = assertThrows<GitException> { GitLogReader(dir).read("HEAD", none, true, 2) }
        assertThat(e.message).isNotNull()
    }

    // ------------------------------------------------------------------ git itself

    @Test
    fun `the git version is parsed`() {
        assertThat(GitCli.parseVersion("git version 2.45.1.windows.1")).isEqualTo(GitCli.GitVersion(2, 45))
        assertThat(GitCli.parseVersion("git version 2.31.0")).isEqualTo(GitCli.GitVersion(2, 31))
        assertThat(GitCli.parseVersion("not git")).isNull()
    }

    @Test
    fun `an old git is rejected by the comparison`() {
        assertThat(GitCli.GitVersion(2, 30) < GitCli.MIN_VERSION).isTrue()
        assertThat(GitCli.GitVersion(2, 31) >= GitCli.MIN_VERSION).isTrue()
        assertThat(GitCli.GitVersion(3, 0) > GitCli.MIN_VERSION).isTrue()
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
        assertThat(read(repo).commits).isEqualTo(plain.commits)
    }

    // ------------------------------------------------------------------ cases from the plan

    @Test
    fun `a submodule in the tree is an ordinary change and does not stop the reader`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("base", mapOf("a.txt" to "x\n"), date = "2026-01-01T10:00:00Z")
        repo.git("update-index", "--add", "--cacheinfo", "160000,953e057dc81d3458935a18d1184c386b0f6b5738,libs/sub")
        repo.git("commit", "-q", "-m", "add submodule", date = "2026-01-02T10:00:00Z")
        val c = read(repo).commits[0]
        assertThat(c.changes.map { it.path }).isEqualTo(listOf("libs/sub"))
    }

    @Test
    fun `a clock that is behind hides the newer parent at a since cut, a limit of git that the plan documents`(
        @TempDir dir: Path
    ) {
        val repo = TestRepo(dir)
        repo.commit("parent", mapOf("a.txt" to "1" + System.lineSeparator()), date = "2026-01-10T10:00:00Z")
        repo.commit(
            "child with a clock that is behind",
            mapOf("a.txt" to "2" + System.lineSeparator()),
            date = "2026-01-05T10:00:00Z"
        )
        // Without a window both commits are read.
        assertThat(read(repo).commits.size).isEqualTo(2)
        // Git compares the committer date of every commit with since. The tip is dated before since, so the walk stops
        // there and the parent, which is newer, is not reached (PLAN-PRD section 2.3, point 8: rebase and clock skew).
        val cut = read(repo, ReadWindow(Instant.parse("2026-01-08T00:00:00Z"), null))
        assertThat(cut.commits.size).isEqualTo(0)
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
        assertThat(h.mergeCommits).isEqualTo(1)
        assertThat(h.totalCommits).isEqualTo(3)
    }

    @Test
    fun `a missing git executable is reported with a clear message`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        GitCli.executable = "definitely-not-a-git"
        try {
            val e = assertThrows<GitException> { GitLogReader(repo.dir).read("HEAD", none, true, 2) }
            assertThat(e.message!!.contains("git")).describedAs("%s", e.message).isTrue()
        } finally {
            GitCli.executable = "git"
        }
    }

    // ------------------------------------------------------------------ the parser alone

    private fun record(
        sha: String,
        parents: String,
        message: String,
        raw: List<String>,
        numstat: List<String>,
        date: String = "2023-11-14T23:13:20+01:00"
    ): String {
        val header = listOf(sha, "Ann", "ann@x.test", "1700000000", date, parents)
        val files = if (raw.isEmpty()) {
            ""
        } else {
            "\n" + raw.joinToString("\u0000") + "\u0000" +
                numstat.joinToString("\u0000") + "\u0000"
        }
        return "\u0001" + header.joinToString("\u0000") + "\u0000" + message + "\u0002\u0000" + files
    }

    private fun parse(text: String) = LogParser.parse(StringReader(text))

    @Test
    fun `the parser reads a header, a message and the raw and numstat entries`() {
        val out = record(
            "abc",
            "p1",
            "subject\n\nbody",
            listOf(":000000 100644 0000000 1111111 A", "src/A.java", ":100644 100644 2222222 3333333 M", "img.png"),
            listOf("3\t1\tsrc/A.java", "-\t-\timg.png")
        )
        val c = parse(out).single()
        assertThat(c.sha).isEqualTo("abc")
        assertThat(c.message).isEqualTo("subject\n\nbody")
        assertThat(c.committed.offsetSeconds).isEqualTo(3600)
        assertThat(c.changes[0].changeType).isEqualTo(ChangeType.ADDED)
        assertThat(c.changes[0].linesAdded).isEqualTo(3)
        assertThat(c.changes[1].changeType).isEqualTo(ChangeType.MODIFIED)
        assertThat(c.changes[1].isBinary).isTrue()
        assertThat(c.isMerge).isFalse()
    }

    @Test
    fun `the parser reads the offset of the committer, also the largest Java accepts`() {
        fun offsetOf(date: String) = parse(record("abc", "p1", "m", emptyList(), emptyList(), date)).single().committed
        assertThat(offsetOf("2023-11-14T23:13:20+01:00").offsetSeconds).isEqualTo(3600)
        assertThat(offsetOf("2023-11-14T23:13:20-08:30").offsetSeconds).isEqualTo(-30600)
        assertThat(offsetOf("2023-11-14T23:13:20+18:00").offsetSeconds).isEqualTo(18 * 3600)
        assertThat(offsetOf("2023-11-14T23:13:20-18:00").offsetSeconds).isEqualTo(-18 * 3600)
    }

    @Test
    fun `the parser takes an offset beyond 18 hours as UTC and says so`() {
        val commits = parse(
            record("a", "p1", "m", emptyList(), emptyList(), "2023-11-14T23:13:20+19:30") +
                record("b", "p1", "m", emptyList(), emptyList(), "2023-11-14T23:13:20-23:00") +
                record("c", "p1", "m", emptyList(), emptyList(), "2023-11-14T23:13:20+01:00")
        )
        assertThat(commits.map { it.committed.offsetSeconds }).containsExactly(0, 0, 3600)
        assertThat(commits.map { it.offsetOutOfRange }).containsExactly(true, true, false)
    }

    @Test
    fun `the parser rejects a date without an offset`() {
        assertThatThrownBy { parse(record("a", "p1", "m", emptyList(), emptyList(), "yesterday")) }
            .isInstanceOf(GitException::class.java)
    }

    @Test
    fun `the parser reads a rename with its two paths, a deletion and a type change`() {
        val out = record(
            "abc",
            "",
            "m",
            listOf(
                ":100644 100644 1111111 1111111 R087",
                "a/old.txt",
                "b/new.txt",
                ":100644 000000 2222222 0000000 D",
                "gone.txt",
                ":100644 120000 3333333 4444444 T",
                "link"
            ),
            listOf("2\t1\t", "a/old.txt", "b/new.txt", "0\t4\tgone.txt", "1\t0\tlink")
        )
        val changes = parse(out).single().changes
        assertThat(changes.map { it.changeType }).containsExactly(
            ChangeType.RENAMED,
            ChangeType.DELETED,
            ChangeType.MODIFIED
        )
        assertThat(changes[0].oldPath).isEqualTo("a/old.txt")
        assertThat(changes[0].path).isEqualTo("b/new.txt")
        assertThat(changes[1].linesDeleted).isEqualTo(4)
    }

    @Test
    fun `the parser reads commits without files between commits with files`() {
        val out = record("c1", "p", "one", listOf(":000000 100644 0 1 A", "a.txt"), listOf("1\t0\ta.txt")) +
            record("c2", "p", "two", emptyList(), emptyList()) +
            record("c3", "p q", "three", listOf(":100644 100644 1 2 M", "b.txt"), listOf("0\t0\tb.txt"))
        val commits = parse(out)
        assertThat(commits.map { it.sha }).containsExactly("c1", "c2", "c3")
        assertThat(commits.map { it.changes.size }).containsExactly(1, 0, 1)
        assertThat(commits[2].isMerge).isTrue()
    }

    @Test
    fun `a tab in a path does not move the counts`() {
        val out = record("c1", "p", "m", listOf(":100644 100644 1 2 M", "a\tb.txt"), listOf("5\t2\ta\tb.txt"))
        val change = parse(out).single().changes.single()
        assertThat(change.path).isEqualTo("a\tb.txt")
        assertThat(change.linesAdded).isEqualTo(5)
        assertThat(change.linesDeleted).isEqualTo(2)
    }

    @Test
    fun `a message with carriage returns has plain line ends`() {
        val out = record("c1", "p", "subject\r\n\r\nbody\rlast", emptyList(), emptyList())
        assertThat(parse(out).single().message).isEqualTo("subject\n\nbody\nlast")
    }

    @Test
    fun `a record that is cut off or does not fit is an error that says so`() {
        val whole = record("c1", "p", "m", listOf(":100644 100644 1 2 M", "a.txt"), listOf("1\t0\ta.txt"))
        assertThrows<GitException> { parse(whole.dropLast(8)) }
        assertThrows<GitException> { parse("no marker\u0000") }
        val shifted = record("c1", "p", "m", listOf(":100644 100644 1 2 M", "a.txt"), listOf("1\t0\tother.txt"))
        assertThat(assertThrows<GitException> { parse(shifted) }.message).contains("do not belong to a.txt")
        val unknown = record("c1", "p", "m", listOf(":100644 100644 1 2 X", "a.txt"), listOf("1\t0\ta.txt"))
        assertThat(assertThrows<GitException> { parse(unknown) }.message).contains("'X'")
    }
}
