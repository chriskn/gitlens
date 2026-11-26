package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.ChangeType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * The acceptance test of Phase 10 (PLAN-PRD, Phase 8, D3, point 6): the reader returns exactly the numbers of the
 * measurement prototype on two real repositories at fixed commits. It needs the repositories next to this project and
 * takes about half a minute, so it only runs with `gradlew test -Dgitlens.equivalence=true`.
 */
class EquivalenceTest {

    private class Totals(
        val commits: Int, val changes: Int, val added: Long, val deleted: Long, val renames: Int, val binaries: Int,
        val total: Int, val merges: Int,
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

    private fun check(path: String, sha: String, expected: Totals) {
        assumeTrue(System.getProperty("gitlens.equivalence") == "true", "set -Dgitlens.equivalence=true to run")
        val repo = Path.of(path)
        assumeTrue(Files.isDirectory(repo.resolve(".git")), "repository not found: $path")
        val t = measure(repo, sha)
        assertEquals(expected.commits, t.commits, "commits without merges")
        assertEquals(expected.changes, t.changes, "file changes")
        assertEquals(expected.added, t.added, "lines added")
        assertEquals(expected.deleted, t.deleted, "lines deleted")
        assertEquals(expected.renames, t.renames, "renames")
        assertEquals(expected.binaries, t.binaries, "binary files")
        assertEquals(expected.total, t.total, "all commits")
        assertEquals(expected.merges, t.merges, "merge commits")
    }

    @Test
    fun `checkstyle at the commit of the measurement gives the numbers of the prototype`() = check(
        "C:/workspace/examples/checkstyle", "7092d5fe55832a2eb554604266b63f9824207407",
        Totals(commits = 18018, changes = 127075, added = 2749941, deleted = 1258124, renames = 6213, binaries = 175, total = 18037, merges = 19),
    )

    @Test
    fun `beam at the commit of the measurement gives the numbers of the prototype`() = check(
        "C:/workspace/examples/beam", "f168ee3f6def2e8cf325d40337c3796375366806",
        Totals(commits = 36826, changes = 236288, added = 7743570, deleted = 4256291, renames = 17540, binaries = 1066, total = 49197, merges = 12371),
    )
}
