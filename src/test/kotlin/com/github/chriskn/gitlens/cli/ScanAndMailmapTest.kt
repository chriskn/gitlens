package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.GitlensCommand
import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import com.github.chriskn.gitlens.runCli
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Path
import java.time.Instant

/** `scan` and `suggest-mailmap` on the new reader. */
class ScanAndMailmapTest {

    private class Result(val exit: Int, val out: String, val err: String)

    private fun run(vararg args: String): Result {
        val oldOut = System.out
        val oldErr = System.err
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        System.setOut(PrintStream(out, true, Charsets.UTF_8))
        System.setErr(PrintStream(err, true, Charsets.UTF_8))
        try {
            val exit = runCli(GitlensCommand(), args.toList())
            return Result(
                exit,
                out.toString(Charsets.UTF_8).replace("\r\n", "\n"),
                err.toString(Charsets.UTF_8).replace("\r\n", "\n")
            )
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
    }

    private fun commit(name: String, email: String) = HistoryCommit(
        "sha-$name-$email",
        Identity(name, email),
        GitTime(Instant.parse("2026-01-01T10:00:00Z"), 0),
        GitTime(Instant.parse("2026-01-01T10:00:00Z"), 0),
        false,
        null,
        MessageFeatures(false, false, emptyList(), null, emptyList(), 5, false),
        listOf(FileChange("A.java", null, ChangeType.MODIFIED, 1, 0, false)),
    )

    // ------------------------------------------------------------------ scan

    @Test
    fun `scan prints the numbers of the history`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("scan", "-i", repo.dir.toString())
        assertThat(r.exit).isEqualTo(0)
        assertThat(
            r.out
        ).contains(
            "Commit     : ${repo.head().take(12)}",
            "Commits    : 2 (0 merge commits left out)",
            "Authors    : 2",
            "Files      : 1 touched",
            "Time range : 2025-03-31 to 2026-03-31"
        )
    }

    @Test
    fun `scan reads only the chosen period`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("scan", "-i", repo.dir.toString(), "-s", "2026-01-01")
        assertThat(r.out).contains("Commits    : 1 ", "Time range : 2026-03-31 to 2026-03-31")
    }

    @Test
    fun `scan with an unknown branch exits with 1 and a bad period with 2`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(run("scan", "-i", repo.dir.toString(), "-b", "does-not-exist").exit).isEqualTo(1)
        assertThat(run("scan", "-i", repo.dir.toString(), "-s", "banana").exit).isEqualTo(2)
    }

    @Test
    fun `scan with a start after the end names the empty period and exits with 2`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("scan", "-i", repo.dir.toString(), "-s", "2026-03-20", "--until", "2026-03-01")
        assertThat(r.exit).isEqualTo(2)
        assertThat(r.err).contains("The read period is empty", "2026-03-20", "2026-03-01")
    }

    @Test
    fun `scan of a period without commits has no time range`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("scan", "-i", repo.dir.toString(), "--until", "2025-01-01")
        assertThat(r.exit).isEqualTo(0)
        assertThat(r.out).contains("Commits    : 0", "Time range : - to -")
    }

    @Test
    fun `scan of a shallow clone warns about the missing history`(@TempDir dir: Path, @TempDir other: Path) {
        TestRepo.twoCommits(dir)
        val clone = other.resolve("clone")
        val p = ProcessBuilder("git", "clone", "-q", "--depth", "1", dir.toUri().toString(), clone.toString())
            .redirectErrorStream(true).start()
        p.inputStream.readAllBytes()
        assertThat(p.waitFor()).isEqualTo(0)
        val r = run("scan", "-i", clone.toString())
        assertThat(r.exit).isEqualTo(0)
        assertThat(r.out).contains("Commits    : 1 ").doesNotContain("shallow")
        assertThat(r.err).contains("Warning: shallow clone")
    }

    // ------------------------------------------------------------------ suggest-mailmap

    @Test
    fun `the same address under two names gives one line with the more frequent name first`() {
        val commits = listOf(
            commit("Ann Smith", "ann@x.test"),
            commit("Ann Smith", "ann@x.test"),
            commit("A. Smith", "ann@x.test")
        )
        assertThat(MailmapSuggester.suggest(commits)).containsExactly("Ann Smith <ann@x.test> A. Smith <ann@x.test>")
    }

    @Test
    fun `the same name under two addresses gives one line`() {
        val commits = listOf(
            commit("Bob", "bob@home.test"),
            commit("Bob", "bob@work.test"),
            commit("Bob", "bob@work.test")
        )
        assertThat(MailmapSuggester.suggest(commits)).containsExactly("Bob <bob@work.test> Bob <bob@home.test>")
    }

    @Test
    fun `different people produce no suggestion`() {
        assertThat(MailmapSuggester.suggest(listOf(commit("Ann", "ann@x.test"), commit("Bob", "bob@x.test")))).isEmpty()
    }

    @Test
    fun `suggest-mailmap prints the lines for a repository`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit(
            "one",
            mapOf("A.java" to "x\n"),
            author = "Cy",
            email = "cy@home.test",
            date = "2026-01-01T10:00:00Z"
        )
        repo.commit(
            "two",
            mapOf("A.java" to "y\n"),
            author = "Cy",
            email = "cy@work.test",
            date = "2026-01-02T10:00:00Z"
        )
        repo.commit(
            "three",
            mapOf("A.java" to "z\n"),
            author = "Cy",
            email = "cy@work.test",
            date = "2026-01-03T10:00:00Z"
        )
        val r = run("suggest-mailmap", "-i", repo.dir.toString())
        assertThat(r.exit).isEqualTo(0)
        assertThat(r.out).contains("Cy <cy@work.test> Cy <cy@home.test>")
    }

    @Test
    fun `suggest-mailmap says so when there is nothing to merge`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(
            run("suggest-mailmap", "-i", repo.dir.toString()).out
        ).contains("No author appears under more than one name or address.")
    }

    @Test
    fun `suggest-mailmap names a person with two names under one address`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        repo.commit("a", mapOf("p/Foo.java" to "1\n"), "Ann Smith", "ann@x.test", "2025-01-01T10:00:00Z")
        repo.commit("b", mapOf("p/Foo.java" to "2\n"), "Ann Smith", "Ann@X.test", "2025-01-02T10:00:00Z")
        repo.commit("c", mapOf("p/Foo.java" to "3\n"), "asmith", "ann@x.test", "2025-01-03T10:00:00Z")

        val result = CliRun.run("suggest-mailmap", "-i", dir.toString())

        assertThat(result.out.lines().filter { '<' in it })
            .containsExactly("Ann Smith <ann@x.test> asmith <ann@x.test>")
    }

    @Test
    fun `a person with two names and two addresses is one after the suggested lines`(@TempDir dir: Path) {
        val repo = TestRepo(dir)
        val forms = List(2) { "jd" to "home@x.test" } + List(3) { "John Doe" to "home@x.test" } +
            List(4) { "John Doe" to "work@x.test" }
        forms.forEachIndexed { i, (name, mail) ->
            repo.commit("c$i", mapOf("a.txt" to "$i\n"), name, mail, "2025-01-0${i + 1}T10:00:00Z")
        }

        repo.write(".mailmap", CliRun.run("suggest-mailmap", "-i", dir.toString()).out)

        assertThat(CliRun.run("scan", "-i", dir.toString()).out).contains("Authors    : 1")
        assertThat(CliRun.run("suggest-mailmap", "-i", dir.toString()).out).contains("No author appears")
    }
}
