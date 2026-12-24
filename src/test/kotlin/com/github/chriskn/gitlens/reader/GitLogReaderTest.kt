package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.ReadWindow
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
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

    @Test
    fun `the parents and the messages of the merges are read although merges are left out`(@TempDir dir: Path) {
        val repo = repoWithMerge(dir)

        val h = read(repo)

        val merge = h.merges.single()
        assertThat(merge.message.trim()).isEqualTo("Merge branch feature")
        assertThat(h.parents.getValue(merge.sha)).hasSize(2)
        assertThat(h.parents).hasSize(4)
        assertThat(h.commits.none { it.isMerge }).isTrue()
    }

    @Test
    fun `a history without a merge reads no parents`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("a", mapOf("a.txt" to "1\n"), date = "2026-01-01T10:00:00Z")
        repo.commit("b", mapOf("a.txt" to "2\n"), date = "2026-01-02T10:00:00Z")

        val h = read(repo)

        assertThat(h.parents).isEmpty()
        assertThat(h.merges).isEmpty()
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
    fun `a commit dated before the period does not hide the newer commits below it`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("too old", mapOf("a.txt" to "0\n"), date = "2026-01-01T10:00:00Z")
        repo.commit("in the period", mapOf("a.txt" to "1\n"), date = "2026-01-10T10:00:00Z")
        repo.commit("clock that is behind", mapOf("a.txt" to "2\n"), date = "2026-01-05T10:00:00Z")
        repo.commit("tip", mapOf("a.txt" to "3\n"), date = "2026-01-12T10:00:00Z")

        val h = read(repo, ReadWindow(Instant.parse("2026-01-08T00:00:00Z"), null))

        assertThat(h.commits.map { it.message.trim() }).containsExactly("tip", "in the period")
        assertThat(h.totalCommits).isEqualTo(2)
    }

    @Test
    fun `only a commit dated before the period on top of a newer one hides commits`(@TempDir dir: Path) {
        val since = Instant.parse("2026-01-03T00:00:00Z")
        val repo = repoWithMerge(dir) // the merge brings in a commit of the day before the period
        assertThat(GitLogReader(repo.dir).hidesCommits(repo.head(), since)).isFalse()

        repo.commit("clock that is behind", mapOf("a.txt" to "2\n"), date = "2025-12-01T10:00:00Z")

        assertThat(GitLogReader(repo.dir).hidesCommits(repo.head(), since)).isTrue()
        assertThat(GitLogReader(repo.dir).hidesCommits(repo.head(), Instant.parse("2025-01-01T00:00:00Z"))).isFalse()
    }

    @Test
    fun `a merge below a commit dated before the period is read, with its message`(@TempDir dir: Path) {
        val repo = repoWithMerge(dir)
        repo.commit("clock that is behind", mapOf("a.txt" to "2\n"), date = "2025-12-01T10:00:00Z")
        repo.commit("tip", mapOf("a.txt" to "3\n"), date = "2026-01-05T10:00:00Z")

        val h = read(repo, ReadWindow(Instant.parse("2026-01-01T00:00:00Z"), null))

        assertThat(h.totalCommits).isEqualTo(5)
        assertThat(h.mergeCommits).isEqualTo(1)
        assertThat(h.merges.single().message.trim()).isEqualTo("Merge branch feature")
    }

    @Test
    fun `the merges of the history before the period are not read as merges of the period`(@TempDir dir: Path) {
        val repo = repoWithMerge(dir)
        repo.git("checkout", "-q", "-b", "second")
        repo.commit("on second", mapOf("d.txt" to "4\n"), date = "2026-02-01T10:00:00Z")
        repo.git("checkout", "-q", "main")
        repo.git("merge", "-q", "--no-ff", "second", "-m", "Merge branch second", date = "2026-02-02T10:00:00Z")

        val h = read(repo, ReadWindow(Instant.parse("2026-01-15T00:00:00Z"), null))

        assertThat(h.merges.map { it.message.trim() }).containsExactly("Merge branch second")
        assertThat(h.mergeCommits).isEqualTo(1)
        assertThat(h.totalCommits).isEqualTo(2)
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

    @Test
    fun `author and committer time of a commit are read from the repository`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit(
            "work",
            mapOf("a.txt" to "x\n"),
            date = "2026-01-10T10:00:00+0200",
            committer = TestRepo.Committer(date = "2026-03-02T22:30:00-0500")
        )

        val c = read(repo).commits.single()

        assertThat(c.authored.instant).isEqualTo(Instant.parse("2026-01-10T08:00:00Z"))
        assertThat(c.authored.offsetSeconds).isEqualTo(2 * 3600)
        assertThat(c.committed.instant).isEqualTo(Instant.parse("2026-03-03T03:30:00Z"))
        assertThat(c.committed.offsetSeconds).isEqualTo(-5 * 3600)
    }

    @Test
    fun `the first commit has its files when the user hides them in git log`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        repo.commit("add", mapOf("p/Foo.java" to "package p;\nclass Foo {}\n"), date = "2025-01-01T10:00:00Z")
        repo.git("config", "log.showRoot", "false")
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir, out)

        assertThat(CliRun.rows(out, "classes").single().text("commits")).isEqualTo("1")
    }

    @Test
    fun `the mailmap of a bare repository is applied`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        repo.write(".mailmap", "Ann Smith <ann@x.test> Annie <annie@y.test>\n")
        repo.commit(
            "add",
            mapOf("p/Foo.java" to "package p;\nclass Foo {}\n"),
            "Annie",
            "annie@y.test",
            "2025-01-01T10:00:00Z"
        )
        val bare = tmp.resolve("bare.git")
        repo.git("clone", "-q", "--bare", dir.toString(), bare.toString())
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), bare, out)

        assertThat(CliRun.rows(out, "insight_authors").single().text("author")).isEqualTo("Ann Smith")
    }

    @Test
    fun `git answers in English and blame reads no configuration of the user`(@TempDir dir: Path) {
        val repo = TestRepo(dir)

        val plain = GitCli.builder(repo.dir, listOf("log"))
        val blame = GitCli.builder(repo.dir, listOf("blame"), ownConfigOnly = true)

        assertThat(plain.environment()["LC_ALL"]).isEqualTo("C")
        assertThat(blame.environment()["LC_ALL"]).isEqualTo("C")
        assertThat(Files.size(Path.of(blame.environment().getValue("GIT_CONFIG_GLOBAL")))).isZero()
        assertThat(blame.command()).anyMatch { it.startsWith("safe.directory=") }
    }

    @Test
    fun `messages with control characters are read`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        val message = tmp.resolve("message.txt")
        fun source(name: String) = mapOf("p/$name.java" to "package p;\nclass $name {}\n")
        repo.commit("add", source("Foo"), date = "2025-01-01T10:00:00Z")
        repo.git("checkout", "-q", "-b", "side")
        Files.writeString(message, "PROJ-1 side \u0001 one \u0002 two\n\nbody \u0001 \u0002 PROJ-2\n")
        repo.write("p/Bar.java", "package p;\nclass Bar {}\n")
        repo.git("add", "-A")
        repo.git("commit", "-q", "-F", message.toString(), date = "2025-01-02T10:00:00Z")
        repo.git("checkout", "-q", "main")
        Files.writeString(message, "merge \u0001 side \u0002 PROJ-3\n")
        repo.git("merge", "-q", "--no-ff", "side", "-F", message.toString(), date = "2025-01-03T10:00:00Z")
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir, out)

        assertThat(CliRun.summary(out).text("totalCommitsScanned")).isEqualTo("3")
        assertThat(CliRun.rows(out, "insight_features").map { it.text("issueKey") })
            .containsExactlyInAnyOrder("PROJ-1", "PROJ-2")
    }
}
