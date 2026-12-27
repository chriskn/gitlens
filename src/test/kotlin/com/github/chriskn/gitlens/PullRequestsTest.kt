package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/** Which pull request a commit belongs to, in repositories with stacked branches and with patterns of their own. */
class PullRequestsTest {

    @TempDir
    lateinit var tmp: Path

    private val repo by lazy { TestRepo(Files.createDirectories(tmp.resolve("repo"))) }

    private fun work(name: String, date: String) =
        repo.commit(name, mapOf("src/$name.java" to "class $name {}\n"), date = "2026-01-${date}Z")

    private fun merge(branch: String, number: Int, date: String) {
        val message = "Merge pull request #$number from o/$branch"
        repo.git("merge", "-q", "--no-ff", branch, "-m", message, date = "2026-01-${date}Z")
    }

    private fun analyse(patterns: String? = null): Path = tmp.resolve("out").also {
        val args = if (patterns == null) {
            emptyArray()
        } else {
            val config = Files.writeString(tmp.resolve("c.yml"), "insights:\n  issueKeyPatterns: [$patterns]\n")
            arrayOf("-c", config.toString())
        }
        CliRun.analyse(tmp.resolve("home"), repo.dir, it, "-f", "json", "--no-cache", *args)
    }

    private fun keysBySubject(out: Path): Map<String, String?> {
        val subjects = repo.git("log", "--format=%H %s").lines().associate { it.take(40) to it.drop(41) }
        return CliRun.rows(out, "insight_feature_commits")
            .associate { subjects.getValue(it.text("commitSha")!!) to it.text("issueKey") }
    }

    @Test
    fun `stacked pull requests keep their own commits`() {
        work("base", "01T10:00:00")
        repo.git("checkout", "-q", "-b", "outer")
        work("outer", "02T10:00:00")
        repo.git("checkout", "-q", "-b", "inner")
        work("inner", "02T11:00:00")
        repo.git("checkout", "-q", "outer")
        merge("inner", 2, "03T10:00:00")
        repo.git("checkout", "-q", "main")
        merge("outer", 1, "04T10:00:00")

        assertThat(keysBySubject(analyse())).isEqualTo(mapOf("inner" to "#2", "outer" to "#1"))
    }

    @Test
    fun `an inner merge that is dated after the outer one keeps its commits`() {
        work("base", "01T10:00:00")
        repo.git("checkout", "-q", "-b", "outer")
        repo.git("checkout", "-q", "-b", "inner")
        work("inner", "02T10:00:00")
        repo.git("checkout", "-q", "outer")
        work("outer", "02T11:00:00")
        merge("inner", 2, "04T10:05:00")
        repo.git("checkout", "-q", "main")
        merge("outer", 1, "04T10:00:00")

        assertThat(keysBySubject(analyse())).isEqualTo(mapOf("inner" to "#2", "outer" to "#1"))
    }

    @Test
    fun `commits of pull requests are counted also when the patterns name only tickets`() {
        work("base", "01T10:00:00")
        repo.commit("SHOP-1 squash (#12)", mapOf("src/base.java" to "class base { }\n"), date = "2026-01-02T10:00:00Z")
        repo.git("checkout", "-q", "-b", "branch")
        work("merged", "03T10:00:00")
        repo.git("checkout", "-q", "main")
        merge("branch", 13, "04T10:00:00")

        for (patterns in listOf("'SHOP-\\d+'", "'SHOP-\\d+', '#\\d+'")) {
            val out = analyse(patterns)
            assertThat(CliRun.summary(out).text("commitsWithPullRequest")).describedAs(patterns).isEqualTo("2")
        }
        assertThat(CliRun.rows(analyse("'SHOP-\\d+'"), "insight_features").map { it.text("issueKey") })
            .containsExactly("SHOP-1")
    }

    @Test
    fun `a pattern with a group finds a pull request, and another number stays a ticket`() {
        repo.commit("login (#12)", mapOf("a.txt" to "1"), date = "2026-01-01T10:00:00Z")
        repo.commit("refs 7", mapOf("a.txt" to "2"), date = "2026-01-02T10:00:00Z")

        val rows = CliRun.rows(analyse("'\\(#(\\d+)\\)', 'refs (\\d+)'"), "insight_features")

        assertThat(rows.associate { it.text("issueKey") to it.text("issueKeyKind") })
            .isEqualTo(mapOf("12" to "PULL_REQUEST", "7" to "TICKET"))
    }
}
