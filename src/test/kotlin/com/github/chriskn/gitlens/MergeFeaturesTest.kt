package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** The commits of a branch belong to the feature of their merge, unless they have a key of their own. */
class MergeFeaturesTest {

    private val clock = Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC)
    private var oldHome: String? = null

    @BeforeEach
    fun isolateHome(@TempDir tmp: Path) {
        oldHome = System.getProperty("gitlens.home")
        System.setProperty("gitlens.home", tmp.resolve("home").toString())
    }

    @AfterEach
    fun restoreHome() {
        if (oldHome != null) System.setProperty("gitlens.home", oldHome!!) else System.clearProperty("gitlens.home")
    }

    private fun run(vararg args: String): Int {
        val oldOut = System.out
        val oldErr = System.err
        System.setOut(PrintStream(ByteArrayOutputStream(), true, Charsets.UTF_8))
        System.setErr(PrintStream(ByteArrayOutputStream(), true, Charsets.UTF_8))
        try {
            return runCli(GitlensCommand(clock), args.toList())
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
    }

    private fun java(name: String, version: Int) = "package a;\n\npublic class $name {\n    int v = $version;\n}\n"

    private fun file(name: String) = "src/main/java/a/$name.java"

    /** A repository with one branch that has [messages] as commit messages and is merged with [mergeMessage]. */
    private fun repoWithBranch(dir: Path, messages: List<String>, mergeMessage: String): TestRepo {
        val repo = TestRepo(dir)
        repo.commit("base", mapOf(file("Base") to java("Base", 1)), date = "2026-01-01T10:00:00Z")
        repo.git("checkout", "-q", "-b", "feature/login")
        messages.forEachIndexed { i, message ->
            repo.commit(
                message,
                mapOf(file("Login") to java("Login", i + 1)),
                date = "2026-01-0${i + 2}T10:00:00Z"
            )
        }
        repo.git("checkout", "-q", "main")
        repo.commit("on main", mapOf(file("Base") to java("Base", 2)), date = "2026-01-07T10:00:00Z")
        repo.git("merge", "-q", "--no-ff", "feature/login", "-m", mergeMessage, date = "2026-01-08T10:00:00Z")
        return repo
    }

    private fun features(out: Path): List<List<String>> =
        Files.readAllLines(out.resolve("csv/gitlens_insight_features.csv"))
            .drop(1).filter { it.isNotBlank() }.map { it.split(",") }

    @Test
    fun `the commits of a branch take the key of the merge when they have none`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithBranch(dir, listOf("add login", "fix login"), "Merge branch 'feature/PROJ-7'")

        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv")).isEqualTo(0)

        val rows = features(out)
        assertThat(rows.map { it[0] }).containsExactly("PROJ-7")
        assertThat(rows.single()[1]).isEqualTo("2")
        val classes = Files.readAllLines(out.resolve("csv/gitlens_insight_feature_classes.csv")).drop(1)
        assertThat(classes.single { it.isNotBlank() }).startsWith("PROJ-7,a.Login,a,2")
        assertThat(Files.readString(out.resolve("json/gitlens_summary.json"))).contains("\"commitsKeyedByMerge\": 2")
    }

    @Test
    fun `a pull request number is a key although the message of the merge is on the ignore list`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithBranch(dir, listOf("add login"), "Merge pull request #12 from org/login")
        val config = out.resolve("c.yml")
        Files.writeString(config, "filters:\n  ignoreCommitMessages: ['^Merge pull request']\n")

        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv", "-c", config.toString())
        ).isEqualTo(0)

        assertThat(features(out).map { it[0] }).containsExactly("#12")
        assertThat(Files.readString(out.resolve("json/gitlens_summary.json"))).contains("\"commitsKeyedByMerge\": 1")
    }

    @Test
    fun `a squash commit with the title of a merge counts, the merge itself does not`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithBranch(dir, listOf("add login"), "Merge pull request #12 from org/login")
        repo.commit(
            "Merge pull request #13 from org/logout",
            mapOf(file("Logout") to java("Logout", 1)),
            date = "2026-01-09T10:00:00Z"
        )

        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv")).isEqualTo(0)

        assertThat(features(out).associate { it[0] to it[1] }).isEqualTo(mapOf("#12" to "1", "#13" to "1"))
        assertThat(Files.readString(out.resolve("json/gitlens_summary.json")))
            .contains("\"merges\": 1", "\"ignoredMessages\": 0")
    }

    @Test
    fun `a key in the message of a commit wins over the key of the merge`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithBranch(dir, listOf("PROJ-8 add login", "fix login"), "Merge branch 'feature/PROJ-9'")

        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv")).isEqualTo(0)

        val byKey = features(out).associate { it[0] to it[1] }
        assertThat(byKey).containsOnlyKeys("PROJ-8", "PROJ-9")
        assertThat(byKey).containsEntry("PROJ-8", "1").containsEntry("PROJ-9", "1")
    }

    /** The kind, the commits by message and by merge, and the fixes of every key. */
    private fun kinds(out: Path): Map<String, List<String>> =
        features(out).associate { it[0] to listOf(it[7], it[9], it[10], it[8]) }

    @Test
    fun `a commit with a ticket also belongs to the pull request that brought it in`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val messages = listOf("PROJ-8 add login", "fix login", "see #3")
        val repo = repoWithBranch(dir, messages, "Merge pull request #12 from org/login")

        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv")).isEqualTo(0)

        assertThat(kinds(out)).isEqualTo(
            mapOf(
                "PROJ-8" to listOf("TICKET", "1", "0", "0"),
                "#12" to listOf("PULL_REQUEST", "0", "3", "1"),
                "#3" to listOf("UNKNOWN", "1", "0", "0"),
            )
        )
        val trace = Files.readAllLines(out.resolve("csv/gitlens_insight_feature_commits.csv"))
        assertThat(trace.first()).isEqualTo("Issue Key,Commit SHA,Key Source")
        assertThat(trace.count { it.startsWith("#12,") && it.endsWith(",MERGE") }).isEqualTo(3)
        assertThat(trace.count { it.endsWith(",MESSAGE") }).isEqualTo(2)
    }

    @Test
    fun `the summary says how commits came onto the main branch and what they name`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithBranch(dir, listOf("PROJ-8 add login", "fix login"), "Merge pull request #12 from org/login")
        repo.commit("Add logout (#13)", mapOf(file("Logout") to java("Logout", 1)), date = "2026-01-09T10:00:00Z")
        repo.commit("see #3", mapOf(file("Logout") to java("Logout", 2)), date = "2026-01-10T10:00:00Z")

        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv")).isEqualTo(0)

        // on the main branch: two commits, the merge, the squash and one more commit; the branch has two
        val summary = Files.readString(out.resolve("json/gitlens_summary.json"))
        assertThat(summary).contains(
            "\"mainBranchCommits\": 5",
            "\"mainBranchMergeCommits\": 1",
            "\"mainBranchSquashCommits\": 1",
            "\"mainBranchDirectCommits\": 3",
            "\"commitsWithTicket\": 1",
            "\"commitsWithPullRequest\": 3",
            "\"commitsWithAnyKey\": 4",
            "\"commitsByAutomatedAuthors\": 0"
        )
    }

    @Test
    fun `a commit keeps its own ticket and does not take the ticket of the merge`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val messages = listOf("PROJ-8 add login")
        val repo = repoWithBranch(dir, messages, "Merge pull request #12 from org/PROJ-9")

        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv")).isEqualTo(0)

        assertThat(kinds(out).keys).containsExactlyInAnyOrder("PROJ-8", "#12")
    }

    @Test
    fun `a commit dated before the period does not make commits of the mainline part of a merge`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo(dir)
        repo.commit("on main", mapOf(file("Base") to java("Base", 1)), date = "2026-01-01T10:00:00Z")
        repo.git("checkout", "-q", "-b", "feature/login")
        repo.commit("add login", mapOf(file("Login") to java("Login", 1)), date = "2026-01-02T10:00:00Z")
        repo.git("checkout", "-q", "main")
        repo.commit("clock behind", mapOf(file("Base") to java("Base", 2)), date = "2025-06-01T10:00:00Z")
        repo.git("merge", "-q", "--no-ff", "feature/login", "-m", "Merge PROJ-7", date = "2026-01-04T10:00:00Z")

        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv", "--since", "2025-12-01")
        ).isEqualTo(0)

        assertThat(features(out).associate { it[0] to it[1] }).isEqualTo(mapOf("PROJ-7" to "1"))
        assertThat(Files.readString(out.resolve("json/gitlens_summary.json")))
            .contains("\"totalCommitsScanned\": 3", "\"commitsKeyedByMerge\": 1")
    }

    @Test
    fun `a merge without a key gives no feature`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithBranch(dir, listOf("add login"), "Merge branch 'feature/login'")

        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv")).isEqualTo(0)

        assertThat(features(out)).isEmpty()
    }

    @Test
    fun `a second run from the cache gives the same features`(
        @TempDir dir: Path,
        @TempDir out: Path,
        @TempDir out2: Path
    ) {
        val repo = repoWithBranch(dir, listOf("add login", "fix login"), "Merge branch 'feature/PROJ-7'")

        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv")).isEqualTo(0)
        assertThat(run("-i", repo.dir.toString(), "-o", out2.toString(), "-f", "csv")).isEqualTo(0)

        assertThat(features(out2)).isEqualTo(features(out))
        assertThat(features(out2).map { it[0] }).containsExactly("PROJ-7")
    }
}
