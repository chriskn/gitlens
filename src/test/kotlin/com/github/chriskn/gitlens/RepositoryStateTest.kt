package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/**
 * The report describes a commit. What the working tree, the user or this clone says about it changes the numbers only
 * where the documentation says so, and then a snapshot of the state before is not used again.
 */
class RepositoryStateTest {

    @TempDir
    lateinit var tmp: Path

    private val foo = "src/main/java/p/Foo.java"

    private fun repo(name: String = "repo") = TestRepo(Files.createDirectories(tmp.resolve(name)))

    private fun java(lines: Int) =
        "package p;\nclass Foo {\n" + (1..lines).joinToString("") { "  int f$it = $it;\n" } + "}\n"

    private fun oneClass() = repo().also { it.commit("a fix", mapOf(foo to java(5)), date = "2025-01-01T10:00:00Z") }

    /** The value of [key] of the only class; the runs of a test share one cache. */
    private fun classValue(repo: TestRepo, key: String, vararg args: String): String? {
        val out = Files.createTempDirectory(tmp, "out")
        CliRun.analyse(tmp.resolve("home"), repo.dir, out, "-f", "json", *args)
        return CliRun.rows(out, "classes").single().text(key)
    }

    private fun blameLines(repo: TestRepo): String? {
        val out = Files.createTempDirectory(tmp, "out")
        CliRun.analyse(tmp.resolve("home"), repo.dir, out, "-f", "json", "--blame", "--no-cache")
        return CliRun.rows(out, "insight_ownership_doa").single { it.text("filePath") == foo }.text("blameLines")
    }

    @Test
    fun `one pattern with a comma and two patterns do not share a snapshot`() {
        val repo = oneClass()

        assertThat(classValue(repo, "bugfixCommits", "--bugfix-pattern", "fix, bug")).isEqualTo("0")
        assertThat(classValue(repo, "bugfixCommits", "--bugfix-pattern", "fix", "--bugfix-pattern", "bug"))
            .isEqualTo("1")
    }

    @Test
    fun `an older history that is joined later is read although a snapshot exists`() {
        val repo = repo()
        val old = repo.commit("old", mapOf(foo to java(1)), date = "2024-01-01T10:00:00Z")
        repo.git("checkout", "-q", "--orphan", "new")
        val root = repo.commit("new root", mapOf(foo to java(2)), date = "2025-01-01T10:00:00Z")
        repo.commit("new", mapOf(foo to java(3)), date = "2025-01-02T10:00:00Z")
        assertThat(classValue(repo, "commits")).isEqualTo("2")

        repo.git("replace", "--graft", root, old)

        assertThat(classValue(repo, "commits")).isEqualTo("3")
    }

    @Test
    fun `an attributes file in the working tree changes nothing`() {
        val repo = oneClass()
        repo.write(".gitattributes", "*.java -diff\n")

        assertThat(classValue(repo, "linesAdded")).isEqualTo("8")
        assertThat(blameLines(repo)).isEqualTo("8")
    }

    @Test
    fun `an attributes file of the user changes nothing`() {
        val repo = oneClass()
        val file = Files.writeString(tmp.resolve("attributes"), "*.java -diff\n")
        repo.git("config", "core.attributesFile", file.toString().replace('\\', '/'))

        assertThat(classValue(repo, "linesAdded")).isEqualTo("8")
        assertThat(blameLines(repo)).isEqualTo("8")
    }

    @Test
    fun `the attributes of the analysed commit count also when another branch is checked out`() {
        val repo = repo()
        val files = mapOf(foo to java(5), ".gitattributes" to "*.java -diff\n")
        repo.commit("attributes", files, date = "2025-01-01T10:00:00Z")
        repo.git("checkout", "-q", "-b", "other")
        Files.delete(repo.dir.resolve(".gitattributes"))
        repo.commitAll("no attributes", date = "2025-01-02T10:00:00Z")

        assertThat(classValue(repo, "linesAdded", "--branch", "main")).isEqualTo("0")
        assertThat(classValue(repo, "linesAdded", "--branch", "other")).isEqualTo("8")
    }

    @Test
    fun `attributes of the clone itself are noticed although a snapshot exists`() {
        val repo = oneClass()
        assertThat(classValue(repo, "linesAdded")).isEqualTo("8")

        repo.write(".git/info/attributes", "*.java -diff\n")

        assertThat(classValue(repo, "linesAdded")).isEqualTo("0")
    }

    @Test
    fun `a text conversion of the repository does not change the blamed lines`() {
        val repo = repo()
        val files = mapOf(foo to java(5), ".gitattributes" to "*.java diff=j\n")
        repo.commit("one", files, date = "2025-01-01T10:00:00Z")
        repo.git("config", "diff.j.textconv", "head -n 2")

        assertThat(blameLines(repo)).isEqualTo("8")
    }

    @Test
    fun `settings of git change nothing`() {
        val repo = oneClass()
        repo.commit("more", mapOf("b.txt" to "1\n", foo to java(7)), date = "2025-01-04T10:00:00Z")
        fun run(name: String) = tmp.resolve(name).also {
            CliRun.analyse(tmp.resolve("home"), repo.dir, it, "--blame", "--no-cache", "-f", "json")
        }
        val before = run("before")
        val order = Files.writeString(tmp.resolve("order"), "*.txt\n").toString().replace('\\', '/')
        val settings = mapOf(
            "diff.orderFile" to order, "log.follow" to "true", "diff.relative" to "true", "diff.submodule" to "log",
            "log.date" to "relative", "log.mailmap" to "false", "color.ui" to "always", "grep.lineNumber" to "true",
            "grep.fullName" to "false", "blame.date" to "relative", "log.diffMerges" to "separate",
            "format.pretty" to "oneline", "i18n.logOutputEncoding" to "latin1", "blame.blankBoundary" to "true",
            "grep.column" to "true", "diff.mnemonicPrefix" to "true", "submodule.recurse" to "true",
        )
        settings.forEach { (key, value) -> repo.git("config", key, value) }
        val after = run("after")

        for (table in listOf("classes", "insight_ownership_doa", "insight_commit_messages")) {
            assertThat(CliRun.rows(after, table)).describedAs(table).isEqualTo(CliRun.rows(before, table))
        }
    }

    @Test
    fun `blame runs when git searches submodules by default`() {
        val library = repo("library")
        library.commit("lib", mapOf("lib/S.java" to "class S {}\n"), date = "2025-01-01T10:00:00Z")
        val repo = oneClass()
        val url = library.dir.toUri().toString()
        repo.git("-c", "protocol.file.allow=always", "submodule", "add", "-q", url, "libs/sub")
        repo.commitAll("submodule", date = "2025-01-02T10:00:00Z")
        repo.git("config", "submodule.recurse", "true")

        assertThat(blameLines(repo)).isEqualTo("8")
    }
}
