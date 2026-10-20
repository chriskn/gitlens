package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.RepositorySnapshot

// ──────── DTOs ────────

/** Author pair with high file-overlap but few explicit co-commits → undetected coordination need. */
data class GravityPair(
    val authorA: AuthorId,
    val authorB: AuthorId,
    val sharedFiles: Int,
    val coCommits: Int,
    /** sharedFiles / max(1, coCommits) — higher = more implicit coupling, less explicit collaboration */
    val gravityRatio: Double,
)

data class SocialGravityResult(
    val highGravityPairs: List<GravityPair>,  // sorted desc by gravityRatio, ratio > 2
) : AnalysisResult

// ──────── Analyzer ────────

class SocialGravityAnalyzer {

    fun analyze(
        snapshot: RepositorySnapshot,
        graph: CoAuthorGraphResult,
        config: GitlensConfig,
    ): SocialGravityResult {
        val minSharedFiles = 3
        val pairs = graph.edges
            .filter { it.sharedFiles >= minSharedFiles }
            .map { edge ->
                GravityPair(
                    authorA = edge.authorA,
                    authorB = edge.authorB,
                    sharedFiles = edge.sharedFiles,
                    coCommits = edge.coCommits,
                    gravityRatio = edge.sharedFiles.toDouble() / (edge.coCommits.coerceAtLeast(1)),
                )
            }
            .filter { it.gravityRatio >= 2.0 }
            .sortedByDescending { it.gravityRatio }

        return SocialGravityResult(pairs)
    }
}
