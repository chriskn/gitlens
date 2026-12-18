package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.filter.PathFilter
import com.github.chriskn.gitlens.index.SourceIndex
import org.assertj.core.api.Assertions.assertThat
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.ObjectId
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.time.temporal.ChronoUnit

/**
 * The measurement of Phase 14b (PLAN-PRD, Phase 8, D3, point 7): how long native parallel `git blame` takes on the
 * production sources of a real repository, with and without `since`, and how far it deviates from JGit's `BlameCommand`
 * on a sample. Opt-in, one repository per run:
 * `gradlew test -Dgitlens.blame.bench=<path of the repository> --tests "*BlameBenchTest*"`.
 */
class BlameBenchTest {

    private val repoProperty = System.getProperty("gitlens.blame.bench").orEmpty()

    @Test
    // an opt-in measurement kept in one piece
    @Suppress("LongMethod")
    fun `measure native blame on the production sources`() {
        assumeTrue(repoProperty.isNotEmpty(), "set -Dgitlens.blame.bench=<repo> to run")
        val repo = Path.of(repoProperty)
        val sha = GitCli.resolveCommit(repo, "HEAD")
        val filter = PathFilter(
            emptyList(),
            listOf("**/src/*[Tt]est*/**", "**/generated/**", "**/build/**", "**/target/**", "**/node_modules/**")
        )
        val textFiles = GitCli.textFiles(repo, sha).filter { filter.accepts(it) }
        val sources = textFiles.filter { SourceIndex.isSource(it) }
        val scope = System.getProperty("gitlens.blame.scope") ?: "all"
        val paths = if (scope == "source") sources else textFiles
        println(
            "BENCH repo=$repo scope=$scope files=${paths.size} (text files ${textFiles.size}, sources ${sources.size})"
        )

        var t = System.nanoTime()
        val full = GitBlame.blameFiles(repo, sha, paths, null, 8)
        val fullSeconds = (System.nanoTime() - t) / 1e9
        val lines = full.linesByCommit.values.sumOf { it.values.sum().toLong() }
        println(
            "BENCH full 8 processes: %.1f s, blamed=%d failed=%d lines=%d".format(
                fullSeconds,
                full.linesByCommit.size,
                full.failed.size,
                lines
            )
        )

        val since = GitCli.committerDate(repo, sha).minus(365, ChronoUnit.DAYS)
        t = System.nanoTime()
        val recent = GitBlame.blameFiles(repo, sha, paths, since, 8)
        val recentSeconds = (System.nanoTime() - t) / 1e9
        val recentLines = recent.linesByCommit.values.sumOf { it.values.sum().toLong() }
        println(
            "BENCH since 1 year, 8 processes: %.1f s, failed=%d lines=%d (%.0f %% of all)".format(
                recentSeconds,
                recent.failed.size,
                recentLines,
                100.0 * recentLines / lines
            )
        )

        // Deviation from JGit on every 40th file
        val sample = paths.filterIndexed { i, _ -> i % 40 == 0 }.filter { it in full.linesByCommit }
        var identical = 0
        var linesDiff = 0L
        var linesTotal = 0L
        t = System.nanoTime()
        Git.open(repo.toFile()).use { git ->
            for (path in sample) {
                val result = git.blame().setFilePath(
                    path
                ).setStartCommit(ObjectId.fromString(sha)).setFollowFileRenames(true).call()
                val jgit = HashMap<String, Int>()
                for (i in 0 until result.resultContents.size()) jgit.merge(result.getSourceCommit(i).name, 1, Int::plus)
                val native = full.linesByCommit.getValue(path)
                if (jgit == native) identical++
                val keys = jgit.keys + native.keys
                linesDiff += keys.sumOf { kotlin.math.abs((jgit[it] ?: 0) - (native[it] ?: 0)).toLong() } / 2
                linesTotal += jgit.values.sum()
            }
        }
        println(
            (
                "BENCH jgit sample: files=${sample.size} identical=$identical " +
                    "misattributed lines=$linesDiff of $linesTotal (%.2f %%), jgit %.1f s"
                ).format(
                100.0 * linesDiff / linesTotal.coerceAtLeast(1),
                (System.nanoTime() - t) / 1e9
            )
        )
        assertThat(full.failed).isEmpty()
    }
}
