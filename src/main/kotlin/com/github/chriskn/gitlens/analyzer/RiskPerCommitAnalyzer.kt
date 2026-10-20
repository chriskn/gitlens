package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.RepositorySnapshot
import java.time.ZoneOffset

// ──────── DTOs ────────

data class CommitRisk(
    val sha: String,
    val score: Double,          // 0–10
    val isBigBang: Boolean,
    val isNightCommit: Boolean,
    val isHotspotTouch: Boolean,
    val lacksIssueKey: Boolean,
    val authorIsNewToModule: Boolean,
    val flags: List<String>,
)

data class RiskPerCommitResult(
    val commitRisks: List<CommitRisk>,  // sorted desc by score, top-500 only
    val avgRisk: Double,
    val highRiskCount: Int,             // score >= 6
) : AnalysisResult

// ──────── Analyzer ────────

class RiskPerCommitAnalyzer {

    fun analyze(
        snapshot: RepositorySnapshot,
        commitMessages: CommitMessageResult,
        hotspots: HotspotResult,
        config: GitlensConfig,
    ): RiskPerCommitResult {
        val hotspotPaths = hotspots.hotspots.take(50).map { it.path }.toSet()

        // Author first-commit timestamp per module (top-level directory)
        val authorFirstInModule = mutableMapOf<Pair<String, String>, Long>()  // (author, module) → epoch sec
        for (commit in snapshot.commits.sortedBy { it.timestamp }) {
            val module = commit.changes.firstOrNull()?.path?.split("/")?.firstOrNull() ?: ""
            val key = Pair(commit.authorId.canonical, module)
            authorFirstInModule.putIfAbsent(key, commit.timestamp.epochSecond)
        }

        val risks = snapshot.commits.map { commit ->
            val ci = commitMessages.commitInsights[commit.sha]
            val isBigBang = ci?.isBigBang ?: false
            val lacksIssueKey = ci?.issueKeys.isNullOrEmpty()
            val hour = commit.timestamp.atZone(ZoneOffset.UTC).hour
            val isNight = hour in 22..23 || hour in 0..5
            val isHotspot = commit.changes.any { it.path in hotspotPaths }
            val module = commit.changes.firstOrNull()?.path?.split("/")?.firstOrNull() ?: ""
            val key = Pair(commit.authorId.canonical, module)
            val firstTs = authorFirstInModule[key] ?: commit.timestamp.epochSecond
            val isNew = firstTs == commit.timestamp.epochSecond && commit.changes.size > 1

            val score = listOf(
                if (isBigBang) 3.0 else 0.0,
                if (isNight) 2.0 else 0.0,
                if (isHotspot) 2.0 else 0.0,
                if (lacksIssueKey) 1.5 else 0.0,
                if (isNew) 1.5 else 0.0,
            ).sum().coerceAtMost(10.0)

            val flags = buildList {
                if (isBigBang) add("big-bang")
                if (isNight) add("night")
                if (isHotspot) add("hotspot-touch")
                if (lacksIssueKey) add("no-issue-key")
                if (isNew) add("new-to-module")
            }

            CommitRisk(commit.sha, score, isBigBang, isNight, isHotspot, lacksIssueKey, isNew, flags)
        }

        val sorted = risks.sortedByDescending { it.score }.take(500)
        val avg = if (risks.isEmpty()) 0.0 else risks.sumOf { it.score } / risks.size
        return RiskPerCommitResult(sorted, avg, risks.count { it.score >= 6.0 })
    }
}
