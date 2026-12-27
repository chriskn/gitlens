package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/** Repositories and commits that Git accepts and that a run has to read, or to refuse with a message. */
class UnusualRepositoriesTest {

    @TempDir
    lateinit var tmp: Path

    private val foo = "src/main/java/p/Foo.java"
    private val valid = "A <a@x.test> 1735819200 +0000"
    private val out get() = tmp.resolve("out")

    private fun repo(name: String = "repo") = TestRepo(Files.createDirectories(tmp.resolve(name)))

    private fun java(value: Int) = "package p;\nclass Foo { int v = $value; }\n"

    private fun analyse(input: Path, vararg args: String, to: Path = out) =
        CliRun.analyse(tmp.resolve("home"), input, to, "-f", "json", "--no-cache", *args)

    private fun commits(from: Path = out) = CliRun.rows(from, "classes").single().text("commits")

    private fun git(dir: Path, vararg args: String) {
        val p = ProcessBuilder(listOf("git", "-C", dir.toString()) + args).redirectErrorStream(true).start()
        val text = String(p.inputStream.readAllBytes(), Charsets.UTF_8)
        check(p.waitFor() == 0) { text }
    }

    /** Three commits; the lines of author and committer of the second one are written as given. */
    private fun withOddCommit(author: String, committer: String): TestRepo {
        val repo = repo()
        val first = repo.commit("one", mapOf(foo to java(1)), date = "2025-01-01T10:00:00Z")
        repo.write(foo, java(2))
        repo.git("add", "-A")
        val tree = repo.git("write-tree").trim()
        val text = "tree $tree\nparent $first\nauthor $author\ncommitter $committer\n\nodd\n"
        val file = Files.writeString(tmp.resolve("commit"), text)
        val odd = repo.git("hash-object", "-t", "commit", "-w", "--literally", file.toString()).trim()
        repo.git("update-ref", "refs/heads/main", odd)
        repo.commit("three", mapOf(foo to java(3)), date = "2025-01-03T10:00:00Z")
        return repo
    }

    @Test
    fun `a commit without a valid date counts and is named in a warning`() {
        val odd = listOf(
            "A <a@x.test>" to valid,
            valid to "A <a@x.test>",
            "A <a@x.test> 99999999999999999999 +0000" to valid,
            valid to "A <a@x.test> 99999999999999999999 +0000",
            "A <a@x.test> 1735819200" to "A <a@x.test> 1735819200",
            "A <a@x.test> -5 +0000" to "A <a@x.test> -5 +0000",
        )
        for ((author, committer) in odd) {
            val result = analyse(withOddCommit(author, committer).dir)

            assertThat(commits()).describedAs("$author, $committer").isEqualTo("3")
            assertThat(result.err).describedAs("$author, $committer").contains("1 commits have a time zone offset")
            tmp.resolve("repo").toFile().deleteRecursively()
        }
    }

    @Test
    fun `a missing author date is the committer date`() {
        analyse(withOddCommit("A <a@x.test>", valid).dir)

        val author = CliRun.rows(out, "insight_authors").single { it.text("author") == "A" }
        assertThat(author.text("firstCommitDate")).isEqualTo("2025-01-02")
    }

    @Test
    fun `a merge without a committer date does not stop a run that leaves merges out`() {
        val repo = repo()
        val first = repo.commit("one", mapOf(foo to java(1)), date = "2025-01-01T10:00:00Z")
        val second = repo.commit("two", mapOf(foo to java(2)), date = "2025-01-02T10:00:00Z")
        val tree = repo.git("rev-parse", "HEAD^{tree}").trim()
        val text = "tree $tree\nparent $first\nparent $second\nauthor $valid\ncommitter A <a@x.test>\n\nmerge\n"
        val file = Files.writeString(tmp.resolve("commit"), text)
        repo.git(
            "update-ref",
            "refs/heads/main",
            repo.git("hash-object", "-t", "commit", "-w", "--literally", "$file").trim()
        )

        analyse(repo.dir)

        assertThat(commits()).isEqualTo("2")
    }

    @Test
    fun `a bare repository whose HEAD names no branch is read with --branch`() {
        val repo = repo()
        repo.commit("one", mapOf(foo to java(1)), date = "2025-01-01T10:00:00Z")
        val bare = tmp.resolve("bare.git")
        repo.git("clone", "-q", "--bare", repo.dir.toString(), bare.toString())
        git(bare, "symbolic-ref", "HEAD", "refs/heads/master")

        analyse(bare, "--branch", "main")

        assertThat(commits()).isEqualTo("1")
    }

    @Test
    fun `a branch goes before a tag of the same name`() {
        val repo = repo()
        repo.commit("one", mapOf(foo to java(1)), date = "2025-01-01T10:00:00Z")
        repo.git("tag", "main")
        repo.commit("two", mapOf(foo to java(2)), date = "2025-01-02T10:00:00Z")

        analyse(repo.dir, "--branch", "main")
        assertThat(commits()).isEqualTo("2")
        analyse(repo.dir, "--branch", "refs/tags/main")
        assertThat(commits()).isEqualTo("1")
    }

    @Test
    fun `a repository with SHA-256 ids is refused with a message`() {
        val dir = Files.createDirectories(tmp.resolve("sha256"))
        git(dir, "init", "-q", "-b", "main", "--object-format=sha256")
        TestRepo(dir).commit("one", mapOf(foo to java(1)), date = "2025-01-01T10:00:00Z")

        val result = CliRun.run("-i", dir.toString(), "-o", out.toString(), "--anonymize", "off", "--no-cache")

        assertThat(result.exit).isEqualTo(1)
        assertThat(result.err).contains("The repository uses sha256 commit ids").doesNotContain("\tat ")
    }

    @Test
    fun `a class whose path is not UTF-8 has its commits`() {
        val repo = repo()
        val blob = Files.writeString(tmp.resolve("blob"), java(1))
        val sha = repo.git("hash-object", "-w", blob.toString()).trim()
        val index = tmp.resolve("index")
        Files.write(index, "100644 $sha 0\tsrc/Stra".toByteArray() + 0xDF.toByte() + "e.java\n".toByteArray())
        val p = ProcessBuilder("git", "-C", repo.dir.toString(), "update-index", "--index-info")
            .redirectInput(index.toFile()).start()
        check(p.waitFor() == 0)
        repo.commitStaged("one", "2025-01-01T10:00:00Z")

        analyse(repo.dir)

        assertThat(commits()).isEqualTo("1")
    }

    @Test
    fun `an until after the tip counts a commit whose clock was ahead of the tip`() {
        val repo = repo()
        repo.commit("one", mapOf(foo to java(1)), date = "2025-01-01T10:00:00Z")
        repo.commit("clock ahead", mapOf(foo to java(2)), date = "2025-01-10T10:00:00Z")
        repo.commit("tip", mapOf(foo to java(3)), date = "2025-01-05T10:00:00Z")

        analyse(repo.dir, "--until", "2025-02-01")

        assertThat(commits()).isEqualTo("3")
        assertThat(CliRun.summary(out).text("readPeriodEnd")).isEqualTo("2025-01-05")
    }

    @Test
    fun `worktrees, clones and submodules give the numbers of the repository`() {
        val repo = repo()
        repo.commit("one", mapOf(foo to java(1)), date = "2025-01-01T10:00:00Z")
        repo.commit("two", mapOf(foo to java(2)), "Bob", "bob@x.test", date = "2025-01-02T10:00:00Z")
        val mailmap = mapOf(".mailmap" to "Robert <r@x.test> <bob@x.test>\n")
        repo.commit("map", mailmap, date = "2025-01-03T10:00:00Z")
        val source = repo.dir.toString()
        val bare = tmp.resolve("bare.git")
        repo.git("clone", "-q", "--bare", source, bare.toString())
        repo.git("clone", "-q", "--shared", source, tmp.resolve("shared").toString())
        repo.git("worktree", "add", "-q", "-b", "wt", tmp.resolve("worktree").toString())
        git(bare, "worktree", "add", "-q", "-b", "wt", tmp.resolve("bare-worktree").toString())
        val parent = repo("parent")
        val url = repo.dir.toUri().toString()
        parent.git("-c", "protocol.file.allow=always", "submodule", "add", "-q", url, "sub")
        analyse(repo.dir, "--blame")

        for (name in listOf("bare.git", "shared", "worktree", "bare-worktree", "parent/sub")) {
            val other = tmp.resolve("out-" + name.replace('/', '-'))
            analyse(tmp.resolve(name), "--blame", to = other)
            for (table in listOf("classes", "insight_ownership_doa", "insight_authors")) {
                assertThat(CliRun.rows(other, table)).describedAs("$name $table").isEqualTo(CliRun.rows(out, table))
            }
        }
    }
}
