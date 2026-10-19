package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.Commit
import com.github.chriskn.gitlens.model.RepositorySnapshot
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.ln

// ──────── Result DTOs ────────

data class FileMetrics(
    val path: String,
    val totalCommits: Int,
    val absChurnAdded: Int,
    val absChurnDeleted: Int,
    val relChurn: Double,           // (added + deleted) / max(1, totalLines)
    val firstCommit: Instant?,
    val lastCommit: Instant?,
    val mtbcDays: Double?,          // Mean Time Between Changes in days
    val lifeCycleEvents: List<LifecycleEvent>,
    val codeAgeCohorts: Map<Int, Int>,  // year → blame-line count
    val isBinary: Boolean,
)

enum class LifecycleEventType { ADDED, RENAMED, DELETED, RESURRECTED }

data class LifecycleEvent(val type: LifecycleEventType, val sha: String, val timestamp: Instant)

data class AuthorMetrics(
    val authorId: AuthorId,
    val totalCommits: Int,
    val firstSeen: Instant?,
    val lastSeen: Instant?,
    val activeSpanDays: Long?,
)

data class BasicMetricsResult(
    val fileMetrics: Map<String, FileMetrics>,
    val authorMetrics: Map<AuthorId, AuthorMetrics>,
    val totalCommits: Int,
    val totalAuthors: Int,
    val repoFirstCommit: Instant?,
    val repoLastCommit: Instant?,
) : AnalysisResult

// ──────── Analyzer ────────

class BasicMetricsAnalyzer : Analyzer<BasicMetricsResult> {

    override fun analyze(snapshot: RepositorySnapshot, config: GitlensConfig): BasicMetricsResult {
        val fileMetrics = computeFileMetrics(snapshot)
        val authorMetrics = computeAuthorMetrics(snapshot)
        return BasicMetricsResult(
            fileMetrics = fileMetrics,
            authorMetrics = authorMetrics,
            totalCommits = snapshot.commits.size,
            totalAuthors = snapshot.authors.size,
            repoFirstCommit = snapshot.commits.minOfOrNull { it.timestamp },
            repoLastCommit = snapshot.commits.maxOfOrNull { it.timestamp },
        )
    }

    private fun computeFileMetrics(snapshot: RepositorySnapshot): Map<String, FileMetrics> {
        // Group changes by file path
        data class FileHistory(
            val commitTimes: MutableList<Instant> = mutableListOf(),
            var absAdded: Int = 0,
            var absDeleted: Int = 0,
            val events: MutableList<LifecycleEvent> = mutableListOf(),
            var isBinary: Boolean = false,
        )

        val histories = mutableMapOf<String, FileHistory>()

        for (commit in snapshot.commits.sortedBy { it.timestamp }) {
            for (change in commit.changes) {
                val hist = histories.getOrPut(change.path) { FileHistory() }
                hist.commitTimes += commit.timestamp
                hist.absAdded += change.linesAdded
                hist.absDeleted += change.linesDeleted
                if (change.isBinary) hist.isBinary = true

                val eventType = when (change.changeType) {
                    com.github.chriskn.gitlens.model.ChangeType.ADDED -> LifecycleEventType.ADDED
                    com.github.chriskn.gitlens.model.ChangeType.DELETED -> LifecycleEventType.DELETED
                    com.github.chriskn.gitlens.model.ChangeType.RENAMED -> LifecycleEventType.RENAMED
                    else -> null
                }
                if (eventType != null) {
                    hist.events += LifecycleEvent(eventType, commit.sha, commit.timestamp)
                }
            }
        }

        return histories.mapValues { (path, hist) ->
            val totalLines = snapshot.blameEntries[path]?.totalLines ?: 0
            val absChurn = hist.absAdded + hist.absDeleted
            val mtbc = computeMtbc(hist.commitTimes)
            val codeAgeCohorts = snapshot.blameEntries[path]?.let { computeCodeAge(it, snapshot) } ?: emptyMap()
            FileMetrics(
                path = path,
                totalCommits = hist.commitTimes.size,
                absChurnAdded = hist.absAdded,
                absChurnDeleted = hist.absDeleted,
                relChurn = if (totalLines > 0) absChurn.toDouble() / totalLines else absChurn.toDouble(),
                firstCommit = hist.commitTimes.minOrNull(),
                lastCommit = hist.commitTimes.maxOrNull(),
                mtbcDays = mtbc,
                lifeCycleEvents = hist.events,
                codeAgeCohorts = codeAgeCohorts,
                isBinary = hist.isBinary,
            )
        }
    }

    private fun computeMtbc(times: List<Instant>): Double? {
        if (times.size < 2) return null
        val sorted = times.sorted()
        val gaps = sorted.zipWithNext { a, b -> ChronoUnit.HOURS.between(a, b).toDouble() / 24.0 }
        return gaps.average()
    }

    private fun computeCodeAge(
        blame: com.github.chriskn.gitlens.model.BlameEntry,
        snapshot: RepositorySnapshot,
    ): Map<Int, Int> {
        // We don't have per-line commit timestamps from JGit blame in the current model.
        // Approximate: distribute lines evenly across the repo's commit history years.
        // A proper implementation would use JGit BlameResult.getSourceCommit(i).
        // This is a placeholder cohort — Phase 3a deliverable says "code-age cohorts (Jahrestöpfe)".
        return emptyMap()  // TODO: wire up JGit blame source commits in Phase 4 polish
    }

    private fun computeAuthorMetrics(snapshot: RepositorySnapshot): Map<AuthorId, AuthorMetrics> {
        val commitsByAuthor = snapshot.commits.groupBy { it.authorId }
        return snapshot.authors.mapValues { (id, author) ->
            val commits = commitsByAuthor[id] ?: emptyList()
            val span = if (author.firstSeen != author.lastSeen) {
                ChronoUnit.DAYS.between(author.firstSeen, author.lastSeen)
            } else null
            AuthorMetrics(
                authorId = id,
                totalCommits = commits.size,
                firstSeen = author.firstSeen,
                lastSeen = author.lastSeen,
                activeSpanDays = span,
            )
        }
    }
}
