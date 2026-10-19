package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.RepositorySnapshot
import java.time.Instant

// ──────── DTOs ────────

data class FeatureFootprint(
    val key: String,               // issue key or feature tag
    val kind: String,              // "issue-key" | "feature-tag"
    val totalCommits: Int,
    val authors: Set<AuthorId>,
    val files: Set<String>,
    val modules: Set<String>,      // top-level directory segments
    val firstTouched: Instant?,
    val lastTouched: Instant?,
)

data class FeatureFootprintResult(
    val features: List<FeatureFootprint>,
) : AnalysisResult

// ──────── Analyzer ────────

class FeatureFootprintAnalyzer : Analyzer<FeatureFootprintResult> {

    override fun analyze(snapshot: RepositorySnapshot, config: GitlensConfig): FeatureFootprintResult {
        val commitInsightMap = CommitMessageAnalyzer().analyze(snapshot, config).commitInsights

        val issueFeatures = mutableMapOf<String, FeatureAccumulator>()
        val tagFeatures = mutableMapOf<String, FeatureAccumulator>()

        for (commit in snapshot.commits) {
            val insights = commitInsightMap[commit.sha] ?: continue
            val files = commit.changes.map { it.path }
            val modules = files.mapNotNull { it.substringBefore('/', "").ifEmpty { null } }.toSet()

            // Issue keys
            for (key in insights.issueKeys) {
                val acc = issueFeatures.getOrPut(key) { FeatureAccumulator(key, "issue-key") }
                acc.commitCount++
                acc.authors += commit.authorId
                acc.files += files
                acc.modules += modules
                acc.updateTimestamps(commit.timestamp)
            }

            // Feature tags: check if commit message mentions any configured feature keywords
            for ((tag, keywords) in config.featureTags) {
                if (keywords.any { commit.message.contains(it, ignoreCase = true) }) {
                    val acc = tagFeatures.getOrPut(tag) { FeatureAccumulator(tag, "feature-tag") }
                    acc.commitCount++
                    acc.authors += commit.authorId
                    acc.files += files
                    acc.modules += modules
                    acc.updateTimestamps(commit.timestamp)
                }
            }
        }

        val features = (issueFeatures.values + tagFeatures.values)
            .map { it.toFootprint() }
            .sortedByDescending { it.totalCommits }

        return FeatureFootprintResult(features)
    }
}

private class FeatureAccumulator(val key: String, val kind: String) {
    var commitCount = 0
    val authors = mutableSetOf<AuthorId>()
    val files = mutableSetOf<String>()
    val modules = mutableSetOf<String>()
    var firstTouched: Instant? = null
    var lastTouched: Instant? = null

    fun updateTimestamps(ts: Instant) {
        if (firstTouched == null || ts < firstTouched!!) firstTouched = ts
        if (lastTouched == null || ts > lastTouched!!) lastTouched = ts
    }

    fun toFootprint() = FeatureFootprint(key, kind, commitCount, authors, files, modules, firstTouched, lastTouched)
}
