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

/** Blame in a borrowed repository gives the lines of blame in the repository itself, or is not used. */
class BorrowedRepositoryTest {

    @TempDir
    lateinit var tmp: Path

    private val old = "src/p q/Ä.java"
    private val new = "src/p q/Ö.java"

    /** Six commits, a rename, a branch with a merge, and a folder with a blank and an umlaut. */
    private fun repo(): TestRepo {
        val repo = TestRepo(Files.createDirectories(tmp.resolve("some folder ü")))
        fun text(n: Int) = (1..12).joinToString("") { "line $it ${if (it <= n) "of $n" else ""}\n" }
        for (n in 1..4) repo.commit("c$n", mapOf(old to text(n), "b.txt" to "$n\n"), date = "2025-01-0${n}T10:00:00Z")
        repo.git("mv", old, new)
        repo.commitAll("rename", date = "2025-01-05T10:00:00Z")
        repo.git("checkout", "-q", "-b", "side")
        repo.commit("side", mapOf("c.txt" to "c\n"), date = "2025-01-06T10:00:00Z")
        repo.git("checkout", "-q", "main")
        repo.commit("main", mapOf(new to text(6)), date = "2025-01-07T10:00:00Z")
        repo.git("merge", "-q", "--no-ff", "side", "-m", "merge", date = "2025-01-08T10:00:00Z")
        return repo
    }

    private fun blame(repo: Path, borrow: Boolean, since: Instant? = null): BlameScan {
        val sha = GitCli.resolveCommit(repo, "HEAD")
        val paths = listOf(new, "b.txt", "c.txt", "gone.txt")
        val borrowed = if (borrow) BorrowedRepository.of(repo, sha) else null
        return borrowed.use { GitBlame.blameFiles(it?.dir ?: repo, sha, paths, since, 2) }
    }

    private fun leftOvers() = Files.list(Path.of(System.getProperty("java.io.tmpdir"))).use { files ->
        files.map { it.fileName.toString() }.filter { it.startsWith("gitlens-blame") }.toList().toSet()
    }

    private fun assertSame(repo: Path, since: Instant? = null) {
        val here = blame(repo, borrow = false, since)
        val there = blame(repo, borrow = true, since)
        assertThat(here.linesByCommit).describedAs(repo.toString()).hasSize(3)
        assertThat(there.linesByCommit).describedAs(repo.toString()).isEqualTo(here.linesByCommit)
        assertThat(there.failed).containsExactly("gone.txt").isEqualTo(here.failed)
    }

    @Test
    fun `the lines are the same, with and without a period, and nothing is left behind`() {
        val repo = repo()
        val before = leftOvers()

        assertSame(repo.dir)
        assertSame(repo.dir, Instant.parse("2025-01-03T00:00:00Z"))

        assertThat(leftOvers()).isEqualTo(before)
        assertThat(repo.dir.resolve(".git/objects/info/commit-graph")).doesNotExist()
    }

    @Test
    fun `bare, shallow and borrowing clones and worktrees give the same lines`() {
        val repo = repo()
        val url = repo.dir.toUri().toString()
        repo.git("clone", "-q", "--bare", url, tmp.resolve("bare.git").toString())
        repo.git("clone", "-q", "--shared", repo.dir.toString(), tmp.resolve("shared").toString())
        repo.git("clone", "-q", "--depth", "3", url, tmp.resolve("shallow").toString())
        repo.git("worktree", "add", "-q", "-b", "wt", tmp.resolve("worktree").toString())

        for (name in listOf("bare.git", "shared", "shallow", "worktree")) {
            val sha = GitCli.resolveCommit(tmp.resolve(name), "HEAD")
            BorrowedRepository.of(tmp.resolve(name), sha).use { assertThat(it).describedAs(name).isNotNull() }
            assertSame(tmp.resolve(name))
        }
    }

    @Test
    fun `a clone that replaces commits or fetches objects later is not borrowed from`() {
        val repo = repo()
        val url = repo.dir.toUri().toString()
        repo.git("config", "uploadpack.allowFilter", "true")
        repo.git("clone", "-q", "--filter=blob:none", url, tmp.resolve("partial").toString())
        assertThat(BorrowedRepository.of(tmp.resolve("partial"), repo.head())).isNull()
        assertSame(tmp.resolve("partial"))

        repo.git("replace", "--graft", repo.git("rev-parse", "HEAD~3").trim())
        assertThat(BorrowedRepository.of(repo.dir, repo.head())).isNull()
        assertSame(repo.dir)
    }

    @Test
    fun `a run with many files has the blamed lines of each`() {
        val repo = TestRepo(Files.createDirectories(tmp.resolve("many")))
        val files = (1..200).associate { "src/C$it.java" to "class C$it {\n}\n" }
        repo.commit("all", files, date = "2025-01-01T10:00:00Z")
        repo.commit("one", mapOf("src/C1.java" to "class C1 {\n\n}\n"), date = "2025-01-02T10:00:00Z")
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), repo.dir, out, "-f", "json", "--blame")

        val lines = CliRun.rows(out, "insight_ownership_doa").groupingBy { it.text("blameLines") }.eachCount()
        assertThat(lines).isEqualTo(mapOf("2" to 199, "3" to 1))
    }

    @Test
    fun `a commit that does not exist leads to the repository itself`() {
        assertThat(BorrowedRepository.of(repo().dir, "0".repeat(40))).isNull()
    }
}
