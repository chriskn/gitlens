package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/** A bot is recognised by name or address, before a pseudonym hides both, and a person is a bot or none. */
class HistoryBuilderAutomationTest {

    private fun repo(dir: Path) {
        val repo = TestRepo(dir)
        listOf(
            Triple("dependabot[bot]", "49699333+dependabot[bot]@users.noreply.github.com", "bump a"),
            Triple("Renovate Bot", "bot@renovateapp.com", "bump b"),
            Triple("ci", "41898282+github-actions[bot]@users.noreply.github.com", "bump c"),
            Triple("Travis Jenkins", "travis@example.test", "add d"),
            Triple("Renovated Name", "renovated@example.test", "add e"),
            // one person: the second name matches, the address is the same
            Triple("Helper", "helper@example.test", "add f"),
            Triple("helper[bot]", "helper@example.test", "add g"),
        ).forEachIndexed { i, (name, email, message) ->
            repo.commit(
                message,
                mapOf("src/A.java" to "class A { int v = $i; }\n"),
                name,
                email,
                "2026-03-0${i + 1}T10:00:00Z"
            )
        }
    }

    @Test
    fun `bots are marked by commit and by author`(@TempDir dir: Path, @TempDir out: Path, @TempDir home: Path) {
        repo(dir)
        CliRun.analyse(home, dir, out, "-f", "json")

        val authors = CliRun.rows(out, "insight_authors").associate { it.text("author") to it.text("automatedAuthor") }
        assertThat(authors.filterValues { it == "true" }.keys)
            .containsExactlyInAnyOrder("dependabot[bot]", "Renovate Bot", "ci", "Helper")
        assertThat(
            authors.filterValues { it == "false" }.keys
        ).containsExactlyInAnyOrder("Travis Jenkins", "Renovated Name")
        val commits = CliRun.rows(out, "insight_commit_messages")
        assertThat(commits.count { it.text("automatedAuthor") == "true" }).isEqualTo(5)
    }

    @Test
    fun `the mark is the same with pseudonyms and from the cache, and names nobody`(
        @TempDir dir: Path,
        @TempDir out: Path,
        @TempDir home: Path
    ) {
        repo(dir)
        repeat(2) {
            CliRun.analyse(home, dir, out, "--anonymize", "pseudonymize", "-f", "json")

            val authors = CliRun.rows(out, "insight_authors")
            assertThat(authors.count { it.text("automatedAuthor") == "true" }).isEqualTo(4)
            assertThat(authors.map { it.text("author")!! }).allMatch { it.startsWith("author-") }
            val traces = listOf("insight_feature_commits", "insight_commit_classes").map {
                Files.readString(out.resolve("json/gitlens_$it.json"))
            }
            assertThat(traces).noneMatch { "example.test" in it || "bump" in it || "Helper" in it }
        }
    }
}
