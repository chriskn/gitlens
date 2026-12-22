package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class FileHistoryTest {

    private val author = Identity("A", "a@example.org")

    private fun commit(sha: String, date: String, vararg changes: FileChange) = HistoryCommit(
        sha,
        author,
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        false,
        null,
        MessageFeatures(false, false, emptyList(), null, emptyList(), 5, false),
        changes.toList(),
    )

    private fun added(path: String) = FileChange(path, null, ChangeType.ADDED, 10, 0, false)
    private fun modified(path: String) = FileChange(path, null, ChangeType.MODIFIED, 1, 0, false)
    private fun deleted(path: String) = FileChange(path, null, ChangeType.DELETED, 0, 5, false)
    private fun renamed(from: String, to: String) = FileChange(to, from, ChangeType.RENAMED, 0, 0, false)

    private fun shas(history: Map<String, List<Touch>>, path: String) = history.getValue(path).map { it.commit.sha }

    @Test
    fun `a rename moves the history to the new path`() {
        val commits = listOf(
            commit("c3", "2026-01-03", modified("New.java")),
            commit("c2", "2026-01-02", renamed("Old.java", "New.java")),
            commit("c1", "2026-01-01", added("Old.java")),
        )

        val history = FileHistory.build(commits, setOf("New.java"))

        assertThat(shas(history, "New.java")).containsExactly("c1", "c2", "c3")
    }

    @Test
    fun `a change of a path that a rename removed belongs to the renamed file`() {
        // The commits are listed newest first; c3 is on main and changes the path that c2 (a branch) renamed.
        val commits = listOf(
            commit("c4", "2026-01-04", modified("New.java")),
            commit("c3", "2026-01-03", modified("Old.java")),
            commit("c2", "2026-01-02", renamed("Old.java", "New.java")),
            commit("c1", "2026-01-01", added("Old.java")),
        )

        val history = FileHistory.build(commits, setOf("New.java"))

        assertThat(shas(history, "New.java")).containsExactly("c1", "c2", "c3", "c4")
    }

    @Test
    fun `a deletion of a path that a rename removed belongs to the renamed file`() {
        val commits = listOf(
            commit("c3", "2026-01-03", deleted("Old.java")),
            commit("c2", "2026-01-02", renamed("Old.java", "New.java")),
            commit("c1", "2026-01-01", added("Old.java")),
        )

        val history = FileHistory.build(commits, setOf("New.java"))

        assertThat(shas(history, "New.java")).containsExactly("c1", "c2", "c3")
    }

    @Test
    fun `a path that is added again after its rename is a new file`() {
        val commits = listOf(
            commit("c4", "2026-01-04", modified("Old.java")),
            commit("c3", "2026-01-03", added("Old.java")),
            commit("c2", "2026-01-02", renamed("Old.java", "New.java")),
            commit("c1", "2026-01-01", added("Old.java")),
        )

        val history = FileHistory.build(commits, setOf("New.java", "Old.java"))

        assertThat(shas(history, "New.java")).containsExactly("c1", "c2")
        assertThat(shas(history, "Old.java")).containsExactly("c3", "c4")
    }

    private fun source(lines: Int) =
        "package p;\nclass Foo {\n" + (1..lines).joinToString("") { "  int f$it;\n" } + "}\n"

    private fun commitsOfTheOnlyClass(repo: TestRepo, tmp: Path): String? {
        val out = tmp.resolve("out")
        CliRun.analyse(tmp.resolve("home"), repo.dir, out)
        return CliRun.rows(out, "classes").single().text("commits")
    }

    @Test
    fun `a file that a second branch adds as well keeps its history`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        repo.commit("start", mapOf("README.md" to "x\n"), date = "2025-01-01T10:00:00Z")
        repo.git("branch", "side")
        for (i in 1..3) repo.commit("main $i", mapOf("p/Foo.java" to source(i)), date = "2025-01-0${i + 1}T10:00:00Z")
        repo.git("checkout", "-q", "side")
        repo.commit("backport", mapOf("p/Foo.java" to source(2)), date = "2025-01-08T10:00:00Z")
        repo.git("checkout", "-q", "main")
        repo.git("merge", "-q", "--no-ff", "-X", "ours", "side", "-m", "merge", date = "2025-01-10T10:00:00Z")

        assertThat(commitsOfTheOnlyClass(repo, tmp)).isEqualTo("4")
    }

    @Test
    fun `a file that a branch deleted and the merge kept has its history`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        repo.commit("add", mapOf("p/Foo.java" to source(1)), date = "2025-01-01T10:00:00Z")
        repo.git("checkout", "-q", "-b", "side")
        repo.git("checkout", "-q", "main")
        repo.commit("change", mapOf("p/Foo.java" to source(2)), date = "2025-01-02T10:00:00Z")
        repo.git("checkout", "-q", "side")
        Files.delete(dir.resolve("p/Foo.java"))
        repo.commitAll("delete", date = "2025-01-03T10:00:00Z")
        repo.git("checkout", "-q", "main")
        repo.git("merge", "-q", "--no-ff", "-s", "ours", "side", "-m", "keep it", date = "2025-01-10T10:00:00Z")

        assertThat(commitsOfTheOnlyClass(repo, tmp)).isEqualTo("3")
    }

    @Test
    fun `a file that is added again after its deletion is a new file`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        repo.commit("add", mapOf("p/Foo.java" to source(1)), date = "2025-01-01T10:00:00Z")
        Files.delete(dir.resolve("p/Foo.java"))
        repo.commitAll("delete", date = "2025-01-02T10:00:00Z")
        repo.commit("again", mapOf("p/Foo.java" to source(2)), date = "2025-01-03T10:00:00Z")

        assertThat(commitsOfTheOnlyClass(repo, tmp)).isEqualTo("1")
    }

    @Test
    fun `a rename in a commit that the message filter drops does not cut the history`(
        @TempDir dir: Path,
        @TempDir tmp: Path
    ) {
        val repo = TestRepo(dir)
        repo.commit("add", mapOf("p/Foo.java" to source(20)), date = "2025-01-01T10:00:00Z")
        repo.commit("change", mapOf("p/Foo.java" to source(21)), date = "2025-01-02T10:00:00Z")
        repo.git("mv", "p/Foo.java", "p/Moved.java")
        repo.commitAll("Merge pull request #7 from org/move", date = "2025-01-03T10:00:00Z")

        assertThat(commitsOfTheOnlyClass(repo, tmp)).isEqualTo("2")
    }

    @Test
    fun `the history follows a rename from outside of the included paths`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        repo.commit("add", mapOf("old/Foo.java" to source(20)), date = "2025-01-01T10:00:00Z")
        repo.commit("change", mapOf("old/Foo.java" to source(21)), date = "2025-01-02T10:00:00Z")
        Files.createDirectories(dir.resolve("new"))
        repo.git("mv", "old/Foo.java", "new/Foo.java")
        repo.commitAll("move", date = "2025-01-03T10:00:00Z")
        val config = tmp.resolve("c.yml")
        Files.writeString(config, "analysis:\n  includePaths: ['new/**']\n")
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir, out, "-c", config.toString())

        val row = CliRun.rows(out, "classes").single()
        assertThat(row.text("commits")).isEqualTo("3")
        assertThat(row.text("linesAdded")).isEqualTo("24")
    }
}
