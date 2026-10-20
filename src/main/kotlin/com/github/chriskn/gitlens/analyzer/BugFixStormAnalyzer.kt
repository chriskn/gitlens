package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.RepositorySnapshot
import java.time.Instant

// ──────── DTOs ────────

data class BugFixStorm(
    val path: String,
    val stormCount: Int,          // number of storms (clusters of ≥3 fix commits in window)
    val totalFixCommits: Int,
    val stormWindows: List<Pair<Instant, Instant>>,  // (start, end) of each storm
)

data class BugFixStormResult(
    val storms: List<BugFixStorm>,  // sorted desc by stormCount
) : AnalysisResult

// ──────── Analyzer ────────

class BugFixStormAnalyzer {

    fun analyze(
        snapshot: RepositorySnapshot,
        commitMessages: CommitMessageResult,
        config: GitlensConfig,
    ): BugFixStormResult {
        val windowDays = 30L
        val minClusterSize = 3

        // Collect fix-commit timestamps per file
        val fixCommitsByFile = mutableMapOf<String, MutableList<Instant>>()

        for (commit in snapshot.commits) {
            val isFix = commitMessages.commitInsights[commit.sha]?.conventionalCommit?.type == "fix"
            if (!isFix) continue
            for (change in commit.changes) {
                fixCommitsByFile.getOrPut(change.path) { mutableListOf() } += commit.timestamp
            }
        }

        val storms = fixCommitsByFile.mapNotNull { (path, times) ->
            val sorted = times.sorted()
            if (sorted.size < minClusterSize) return@mapNotNull null

            val windows = mutableListOf<Pair<Instant, Instant>>()
            var i = 0
            while (i < sorted.size) {
                val windowStart = sorted[i]
                val windowEnd = windowStart.plusSeconds(windowDays * 86400)
                val cluster = sorted.drop(i).takeWhile { !it.isAfter(windowEnd) }
                if (cluster.size >= minClusterSize) {
                    windows += Pair(windowStart, cluster.last())
                    i += cluster.size
                } else {
                    i++
                }
            }
            if (windows.isEmpty()) return@mapNotNull null

            BugFixStorm(path, windows.size, sorted.size, windows)
        }.sortedByDescending { it.stormCount }

        return BugFixStormResult(storms)
    }
}
