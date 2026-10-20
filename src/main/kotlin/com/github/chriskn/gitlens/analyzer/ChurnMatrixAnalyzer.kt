package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.RepositorySnapshot

// ──────── DTOs ────────

/** authorA changed code that authorB "owns" (main author). */
data class ChurnEntry(val author: AuthorId, val count: Int)

data class ChurnMatrixResult(
    /** ownerB → list of (churnAuthorA, count): who's changing B's code and how often. */
    val churnersByOwner: Map<AuthorId, List<ChurnEntry>>,
    /** churnAuthorA → list of (ownerB, count): whose code A is changing. */
    val ownersChurnedByAuthor: Map<AuthorId, List<ChurnEntry>>,
) : AnalysisResult

// ──────── Analyzer ────────

class ChurnMatrixAnalyzer {

    fun analyze(
        snapshot: RepositorySnapshot,
        ownership: OwnershipResult,
        config: GitlensConfig,
    ): ChurnMatrixResult {
        // Matrix: (churner, owner) → commit count
        val matrix = mutableMapOf<Pair<AuthorId, AuthorId>, Int>()

        for (commit in snapshot.commits) {
            val churner = commit.authorId
            for (change in commit.changes) {
                val owner = ownership.fileOwnership[change.path]?.mainAuthor ?: continue
                if (owner == churner) continue  // own-code churn excluded
                val key = Pair(churner, owner)
                matrix[key] = (matrix[key] ?: 0) + 1
            }
        }

        // Group by owner
        val churnersByOwner = mutableMapOf<AuthorId, MutableList<ChurnEntry>>()
        val ownersChurnedByAuthor = mutableMapOf<AuthorId, MutableList<ChurnEntry>>()

        for ((pair, count) in matrix) {
            val (churner, owner) = pair
            churnersByOwner.getOrPut(owner) { mutableListOf() } += ChurnEntry(churner, count)
            ownersChurnedByAuthor.getOrPut(churner) { mutableListOf() } += ChurnEntry(owner, count)
        }

        // Sort each list descending
        return ChurnMatrixResult(
            churnersByOwner = churnersByOwner.mapValues { (_, v) -> v.sortedByDescending { it.count } },
            ownersChurnedByAuthor = ownersChurnedByAuthor.mapValues { (_, v) -> v.sortedByDescending { it.count } },
        )
    }
}
