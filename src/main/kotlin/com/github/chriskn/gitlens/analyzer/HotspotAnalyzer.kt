package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.RepositorySnapshot
import kotlin.math.exp
import kotlin.math.ln

// ──────── DTOs ────────

data class HotspotScore(
    val path: String,
    val score: Double,       // revisions × log(1 + loc), recency-decayed
    val revisions: Int,
    val loc: Int,            // current line count from blame (0 if blame skipped)
    val daysSinceLastChange: Long?,
)

data class HotspotResult(
    val hotspots: List<HotspotScore>,  // sorted descending by score
) : AnalysisResult

// ──────── Analyzer ────────

class HotspotAnalyzer {

    /** Recency decay: half-life of 180 days (score halves if file untouched for 180 d). */
    private val halfLifeDays = 180.0

    fun analyze(
        snapshot: RepositorySnapshot,
        basic: BasicMetricsResult,
        config: GitlensConfig,
    ): HotspotResult {
        val now = basic.repoLastCommit
        val scores = basic.fileMetrics.values
            .filter { !it.isBinary }
            .map { fm ->
                val loc = snapshot.blameEntries[fm.path]?.totalLines ?: 0
                val revisions = fm.totalCommits
                val daysSince = now?.let { n ->
                    fm.lastCommit?.let { lc ->
                        java.time.Duration.between(lc, n).toDays().coerceAtLeast(0)
                    }
                }
                val decay = if (daysSince != null) exp(-ln(2.0) / halfLifeDays * daysSince) else 1.0
                val raw = revisions * ln(1.0 + loc.toDouble())
                HotspotScore(
                    path = fm.path,
                    score = (raw * decay * 10000).toLong().toDouble() / 10000,
                    revisions = revisions,
                    loc = loc,
                    daysSinceLastChange = daysSince,
                )
            }
            .sortedByDescending { it.score }
        return HotspotResult(scores)
    }
}
