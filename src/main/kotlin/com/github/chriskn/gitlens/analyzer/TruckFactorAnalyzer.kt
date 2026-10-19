package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.RepositorySnapshot
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.ln

// ──────── DTOs ────────

data class FileTruckFactor(
    val path: String,
    val owners: List<AuthorId>,     // DoA > 3.293 AND DoA > 0.75 * max(DoA)
    val isOrphan: Boolean,          // main author inactive > threshold months
    val isKnowledgeIsland: Boolean, // only 1 lifetime author
    val hasExpertiseGap: Boolean,   // no active main author
    val successorSuggestion: AuthorId?,
)

data class TruckFactorResult(
    val projectTruckFactor: Int,
    val fileFactors: Map<String, FileTruckFactor>,
    val orphanFiles: List<String>,
    val knowledgeIslands: List<String>,
) : AnalysisResult

// ──────── Analyzer ────────

class TruckFactorAnalyzer : Analyzer<TruckFactorResult> {

    override fun analyze(snapshot: RepositorySnapshot, config: GitlensConfig): TruckFactorResult {
        val coverage = config.thresholds.truckFactorCoverage
        val orphanMonths = config.thresholds.orphanInactiveMonths.toLong()
        val now = snapshot.commits.maxOfOrNull { it.timestamp } ?: Instant.now()
        val orphanCutoff = now.minus(orphanMonths * 30, ChronoUnit.DAYS)

        // Recompute DoA per file from commit history (mirrors OwnershipAnalyzer logic)
        val fileFirstAuthor = mutableMapOf<String, AuthorId>()
        val deliveredLines = mutableMapOf<Pair<String, AuthorId>, Int>()
        val acceptedChanges = mutableMapOf<Pair<String, AuthorId>, Int>()

        for (commit in snapshot.commits.sortedBy { it.timestamp }) {
            for (change in commit.changes) {
                if (!fileFirstAuthor.containsKey(change.path)) fileFirstAuthor[change.path] = commit.authorId
                val key = Pair(change.path, commit.authorId)
                acceptedChanges[key] = (acceptedChanges[key] ?: 0) + 1
                deliveredLines[key] = (deliveredLines[key] ?: 0) + change.linesAdded
            }
        }

        val allFiles = snapshot.commits.flatMap { it.changes }.map { it.path }.toSet()
        val fileFactors = mutableMapOf<String, FileTruckFactor>()

        for (path in allFiles) {
            val authorsForFile = (acceptedChanges.keys.filter { it.first == path }.map { it.second } +
                snapshot.blameEntries[path]?.linesByAuthor?.keys.orEmpty()).toSet()

            val doaMap = authorsForFile.associateWith { authorId ->
                val fa = if (fileFirstAuthor[path] == authorId) 1 else 0
                val dl = deliveredLines[Pair(path, authorId)] ?: 0
                val ac = acceptedChanges[Pair(path, authorId)] ?: 0
                3.293 + 1.098 * fa + 0.164 * dl - 0.321 * ln(1.0 + ac)
            }

            val maxDoa = doaMap.values.maxOrNull() ?: 0.0
            val owners = doaMap.entries
                .filter { (_, doa) -> doa > 3.293 && doa > 0.75 * maxDoa }
                .map { it.key }

            val lastCommitByAuthor = mutableMapOf<AuthorId, Instant>()
            for (commit in snapshot.commits) {
                for (change in commit.changes.filter { it.path == path }) {
                    val existing = lastCommitByAuthor[commit.authorId]
                    if (existing == null || commit.timestamp > existing) {
                        lastCommitByAuthor[commit.authorId] = commit.timestamp
                    }
                }
            }

            val mainAuthor = doaMap.maxByOrNull { it.value }?.key
            val isOrphan = mainAuthor?.let { lastCommitByAuthor[it]?.isBefore(orphanCutoff) } ?: false
            val isKnowledgeIsland = authorsForFile.size == 1
            val hasExpertiseGap = owners.isEmpty() || owners.all {
                lastCommitByAuthor[it]?.isBefore(orphanCutoff) == true
            }

            val successorSuggestion = if (isOrphan || hasExpertiseGap) {
                // Second-highest DoA author that is still active
                doaMap.entries.sortedByDescending { it.value }
                    .filter { it.key != mainAuthor }
                    .firstOrNull { lastCommitByAuthor[it.key]?.isAfter(orphanCutoff) == true }
                    ?.key
            } else null

            fileFactors[path] = FileTruckFactor(path, owners, isOrphan, isKnowledgeIsland, hasExpertiseGap, successorSuggestion)
        }

        // Project TF: min number of authors to remove so that >50% of files become ownerless
        val projectTF = computeProjectTruckFactor(fileFactors, coverage)

        return TruckFactorResult(
            projectTruckFactor = projectTF,
            fileFactors = fileFactors,
            orphanFiles = fileFactors.values.filter { it.isOrphan }.map { it.path },
            knowledgeIslands = fileFactors.values.filter { it.isKnowledgeIsland }.map { it.path },
        )
    }

    private fun computeProjectTruckFactor(
        fileFactors: Map<String, FileTruckFactor>,
        coverage: Double,
    ): Int {
        val totalFiles = fileFactors.size.coerceAtLeast(1)
        val allAuthors = fileFactors.values.flatMap { it.owners }.toSet()

        // Greedy: iteratively remove the author who covers the most un-covered files
        val remaining = fileFactors.toMutableMap()
        var removed = 0
        val removedAuthors = mutableSetOf<AuthorId>()

        while (remaining.values.count { it.owners.isNotEmpty() }.toDouble() / totalFiles >= coverage) {
            if (allAuthors.size == removedAuthors.size) break
            // Pick the author covering the most remaining owned files
            val candidate = (allAuthors - removedAuthors).maxByOrNull { candidate ->
                remaining.values.count { candidate in it.owners }
            } ?: break
            removedAuthors += candidate
            removed++
            // Update remaining: remove candidate from owners
            for ((path, ff) in remaining) {
                remaining[path] = ff.copy(owners = ff.owners.filter { it != candidate })
            }
        }

        return removed.coerceAtLeast(1)
    }
}
