package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class GitBlameTest {

    private val a = "a".repeat(40)
    private val b = "b".repeat(40)

    @Test
    fun `the lines per commit are summed over the hunks of a file`() {
        val out = """
            $a 1 1 2
            author Ann
            summary first
            filename F.java
            $b 1 3 1
            author Bob
            summary second
            filename F.java
            $a 3 4 3
            filename F.java
        """.trimIndent()
        assertThat(GitBlame.parseIncremental(out)).containsExactlyInAnyOrderEntriesOf(mapOf(a to 5, b to 1))
    }

    @Test
    fun `with a period a boundary commit is not counted, also for its later hunks`() {
        val out = """
            $a 1 1 2
            author Ann
            boundary
            filename F.java
            $b 1 3 1
            author Bob
            filename F.java
            $a 3 4 3
            filename F.java
        """.trimIndent()
        assertThat(
            GitBlame.parseIncremental(out, skipBoundary = true)
        ).containsExactlyInAnyOrderEntriesOf(mapOf(b to 1))
        assertThat(GitBlame.parseIncremental(out)).containsExactlyInAnyOrderEntriesOf(mapOf(a to 5, b to 1))
    }

    @Test
    fun `an empty output has no lines`() {
        assertThat(GitBlame.parseIncremental("")).isEmpty()
    }

    @Test
    fun `blame of a real file counts every line once, after a rename too`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit(
            "one",
            mapOf("A.java" to "l1\nl2\nl3\n"),
            author = "Ann",
            email = "ann@example.test",
            date = "2026-01-01T10:00:00Z"
        )
        val first = repo.head()
        repo.commit(
            "two",
            mapOf("A.java" to "l1\nl2 changed\nl3\nl4\n"),
            author = "Bob",
            email = "bob@example.test",
            date = "2026-02-01T10:00:00Z"
        )
        val second = repo.head()
        repo.git("mv", "A.java", "B.java")
        repo.commitAll("move", author = "Ann", email = "ann@example.test", date = "2026-03-01T10:00:00Z")
        val scan = GitBlame.blameFiles(repo.dir, repo.head(), listOf("B.java"), null, 2)
        assertThat(scan.failed).isEmpty()
        assertThat(
            scan.linesByCommit.getValue("B.java")
        ).containsExactlyInAnyOrderEntriesOf(mapOf(first to 2, second to 2))
    }

    @Test
    fun `since leaves out the lines from before the period`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit(
            "one",
            mapOf("A.java" to "l1\nl2\nl3\n"),
            author = "Ann",
            email = "ann@example.test",
            date = "2026-01-01T10:00:00Z"
        )
        repo.commit(
            "two",
            mapOf("A.java" to "l1\nl2 changed\nl3\nl4\n"),
            author = "Bob",
            email = "bob@example.test",
            date = "2026-02-01T10:00:00Z"
        )
        val second = repo.head()
        val scan = GitBlame.blameFiles(
            repo.dir,
            repo.head(),
            listOf("A.java"),
            Instant.parse("2026-01-15T00:00:00Z"),
            1
        )
        assertThat(scan.linesByCommit.getValue("A.java")).containsExactlyInAnyOrderEntriesOf(mapOf(second to 2))
    }

    @Test
    fun `a commit dated before the period does not take the lines of the newer commits below it`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("too old", mapOf("a.txt" to "1\n"), date = "2026-01-01T10:00:00Z")
        val inPeriod = repo.commit("in the period", mapOf("a.txt" to "1\n2\n"), date = "2026-01-10T10:00:00Z")
        repo.commit("clock that is behind", mapOf("a.txt" to "1\n2\n3\n"), date = "2026-01-05T10:00:00Z")
        val tip = repo.commit("tip", mapOf("a.txt" to "1\n2\n3\n4\n"), date = "2026-01-12T10:00:00Z")

        val scan = GitBlame.blameFiles(repo.dir, tip, listOf("a.txt"), Instant.parse("2026-01-08T00:00:00Z"), 1)

        assertThat(scan.linesByCommit.getValue("a.txt")).isEqualTo(mapOf(inPeriod to 1, tip to 1))
    }

    @Test
    fun `text files are listed without binaries and empty files`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.write("src/A.java", "x\n")
        repo.write("docs/readme.md", "hello\n")
        repo.write("empty.txt", "")
        repo.writeBytes("img/logo.png", byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0, 0, 1, 2, 0, 3))
        repo.commitAll("all", date = "2026-01-01T10:00:00Z")
        assertThat(GitCli.textFiles(repo.dir, repo.head())).containsExactly("docs/readme.md", "src/A.java")
    }

    @Test
    fun `a file that does not exist is reported as failed`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("one", mapOf("A.java" to "x\n"), date = "2026-01-01T10:00:00Z")
        val scan = GitBlame.blameFiles(repo.dir, repo.head(), listOf("A.java", "Missing.java"), null, 2)
        assertThat(scan.failed).containsExactly("Missing.java")
        assertThat(scan.linesByCommit).containsOnlyKeys("A.java")
    }

    @Test
    fun `with a since before the first commit the lines of that commit count`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        val five = "  int a;\n".repeat(5)
        repo.commit("add", mapOf("p/Foo.java" to "package p;\nclass Foo {\n$five}\n"), date = "2025-01-01T10:00:00Z")
        repo.commit("more", mapOf("p/Bar.java" to "package p;\nclass Bar {\n$five}\n"), date = "2025-01-02T10:00:00Z")
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir, out, "--blame", "--since", "2020-01-01")

        val lines = CliRun.rows(out, "insight_ownership_doa").associate { it.text("class") to it.text("blameLines") }
        assertThat(lines).isEqualTo(mapOf("p.Bar" to "8", "p.Foo" to "8"))
    }

    private fun repoWithIgnoreList(dir: Path, file: String): TestRepo {
        val repo = TestRepo(dir)
        val path = "p/Foo.java"
        repo.commit(
            "add",
            mapOf(path to "package p;\nclass Foo {\n  int beta = 1;\n}\n"),
            date = "2025-01-01T10:00:00Z"
        )
        repo.commit(
            "format",
            mapOf(path to "package p;\nclass Foo {\n  int beta = 2;\n}\n"),
            "Bob",
            "bob@x.test",
            "2025-01-02T10:00:00Z"
        )
        repo.write("revs", repo.head() + "\n")
        repo.git("config", "blame.ignoreRevsFile", file)
        return repo
    }

    @Test
    fun `a list of ignored commits that the repository configures changes nothing`(
        @TempDir dir: Path,
        @TempDir tmp: Path
    ) {
        repoWithIgnoreList(dir, "revs")
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir, out, "--blame", "--since", "2025-01-02")

        assertThat(CliRun.rows(out, "insight_ownership_doa").single().text("blameLines")).isEqualTo("1")
    }

    @Test
    fun `a list of ignored commits that is missing is named in the warning`(@TempDir dir: Path, @TempDir tmp: Path) {
        repoWithIgnoreList(dir, "not-there")

        val run = CliRun.analyse(tmp.resolve("home"), dir, tmp.resolve("out"), "--blame")

        assertThat(run.out + run.err).contains("blame.ignoreRevsFile")
    }

    @Test
    fun `a directory inside the repository as input gives the numbers of the repository`(
        @TempDir dir: Path,
        @TempDir tmp: Path
    ) {
        val repo = TestRepo(dir)
        val five = "  int a;\n".repeat(5)
        repo.commit(
            "add",
            mapOf("src/p/Foo.java" to "package p;\nclass Foo {\n$five}\n"),
            date = "2025-01-01T10:00:00Z"
        )
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir.resolve("src"), out, "--blame")

        assertThat(CliRun.rows(out, "insight_ownership_doa").single().text("blameLines")).isEqualTo("8")
    }

    @Test
    fun `a salt file in the repository is refused also when the input is below its top`(@TempDir dir: Path) {
        TestRepo.twoCommits(dir)
        val config = dir.resolve("src/c.yml")
        Files.writeString(config, "anonymize:\n  saltFile: '${dir.resolve("salt").toString().replace('\\', '/')}'\n")
        val out = dir.resolveSibling(dir.fileName.toString() + "-out")

        val run = CliRun.run("-i", dir.resolve("src").toString(), "-o", out.toString(), "-c", config.toString())

        assertThat(run.exit).isEqualTo(1)
        assertThat(run.out + run.err).contains("salt")
        assertThat(dir.resolve("salt")).doesNotExist()
    }
}
