package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.ReadWindow
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * The acceptance test of Phase 10 (PLAN-PRD, Phase 8, D3, point 6): the reader returns exactly the numbers of the
 * measurement prototype on two real repositories at fixed commits. It needs clones of both repositories and takes about
 * half a minute, so it only runs with
 * `gradlew test -Dgitlens.equivalence=true -Dgitlens.equivalence.checkstyle=<path> -Dgitlens.equivalence.beam=<path>`.
 */
class EquivalenceTest {

    private class Totals(
        val commits: Int,
        val changes: Int,
        val added: Long,
        val deleted: Long,
        val renames: Int,
        val binaries: Int,
        val total: Int,
        val merges: Int,
    )

    private fun measure(repo: Path, sha: String): Totals {
        val h = GitLogReader(repo).read(sha, ReadWindow(null, null), true, 8)
        val changes = h.commits.flatMap { it.changes }
        return Totals(
            commits = h.commits.size,
            changes = changes.size,
            added = changes.sumOf { it.linesAdded.toLong() },
            deleted = changes.sumOf { it.linesDeleted.toLong() },
            renames = changes.count { it.changeType == ChangeType.RENAMED },
            binaries = changes.count { it.isBinary },
            total = h.totalCommits,
            merges = h.mergeCommits,
        )
    }

    private fun check(property: String, sha: String, expected: Totals) {
        assumeTrue(System.getProperty("gitlens.equivalence") == "true", "set -Dgitlens.equivalence=true to run")
        val path = System.getProperty(property).orEmpty()
        assumeTrue(path.isNotEmpty(), "set -D$property=<path of the clone> to run")
        val repo = Path.of(path)
        assumeTrue(Files.isDirectory(repo.resolve(".git")), "repository not found: $path")
        val t = measure(repo, sha)
        assertThat(t.commits).describedAs("commits without merges").isEqualTo(expected.commits)
        assertThat(t.changes).describedAs("file changes").isEqualTo(expected.changes)
        assertThat(t.added).describedAs("lines added").isEqualTo(expected.added)
        assertThat(t.deleted).describedAs("lines deleted").isEqualTo(expected.deleted)
        assertThat(t.renames).describedAs("renames").isEqualTo(expected.renames)
        assertThat(t.binaries).describedAs("binary files").isEqualTo(expected.binaries)
        assertThat(t.total).describedAs("all commits").isEqualTo(expected.total)
        assertThat(t.merges).describedAs("merge commits").isEqualTo(expected.merges)
    }

    @Test
    fun `checkstyle at the commit of the measurement gives the numbers of the prototype`() = check(
        "gitlens.equivalence.checkstyle",
        "7092d5fe55832a2eb554604266b63f9824207407",
        Totals(
            commits = 18018,
            changes = 127075,
            added = 2749941,
            deleted = 1258124,
            renames = 6213,
            binaries = 175,
            total = 18037,
            merges = 19
        ),
    )

    @Test
    fun `beam at the commit of the measurement gives the numbers of the prototype`() = check(
        "gitlens.equivalence.beam",
        "f168ee3f6def2e8cf325d40337c3796375366806",
        Totals(
            commits = 36826,
            changes = 236288,
            added = 7743570,
            deleted = 4256291,
            renames = 17540,
            binaries = 1066,
            total = 49197,
            merges = 12371
        ),
    )
}
