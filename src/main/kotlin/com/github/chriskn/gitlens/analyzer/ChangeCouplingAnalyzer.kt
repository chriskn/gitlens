package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.RepositorySnapshot

// ──────── DTOs ────────

data class CouplingPair(
    val fileA: String,
    val fileB: String,
    val support: Int,           // commits where both appear
    val confidenceAB: Double,   // P(B | A)
    val confidenceBA: Double,   // P(A | B)
    val lift: Double,           // confidence / expected
    val socA: Double,           // Sum of Coupling for A
    val socB: Double,
)

data class ChangeCouplingResult(
    val pairs: List<CouplingPair>,   // capped at 5000
    val socByFile: Map<String, Double>,
) : AnalysisResult

// ──────── Analyzer ────────

class ChangeCouplingAnalyzer : Analyzer<ChangeCouplingResult> {

    override fun analyze(snapshot: RepositorySnapshot, config: GitlensConfig): ChangeCouplingResult {
        val minSupport = config.thresholds.coChangeMinSupport
        val maxFilesPerCommit = config.thresholds.coChangeMaxFilesPerCommit

        // Filter: exclude merges and big-bang commits
        val eligibleCommits = snapshot.commits.filter { commit ->
            !commit.isMerge && commit.changes.size in 2..maxFilesPerCommit
        }

        // Count how often each file appears (for confidence denominator)
        val fileCommitCount = mutableMapOf<String, Int>()
        val pairSupport = mutableMapOf<Pair<String, String>, Int>()

        for (commit in eligibleCommits) {
            val files = commit.changes.map { it.path }.distinct().sorted()
            for (file in files) {
                fileCommitCount[file] = (fileCommitCount[file] ?: 0) + 1
            }
            // All pairs in this commit
            for (i in files.indices) {
                for (j in i + 1 until files.size) {
                    val pair = Pair(files[i], files[j])
                    pairSupport[pair] = (pairSupport[pair] ?: 0) + 1
                }
            }
        }

        val totalCommits = eligibleCommits.size.coerceAtLeast(1)

        // Build pairs with support >= minSupport and confidence >= 0.5
        val pairs = mutableListOf<CouplingPair>()
        for ((pair, support) in pairSupport) {
            if (support < minSupport) continue
            val countA = fileCommitCount[pair.first] ?: continue
            val countB = fileCommitCount[pair.second] ?: continue
            val confAB = support.toDouble() / countA
            val confBA = support.toDouble() / countB
            if (confAB < 0.5 && confBA < 0.5) continue
            val expectedProb = (countA.toDouble() / totalCommits) * (countB.toDouble() / totalCommits)
            val lift = if (expectedProb > 0) (support.toDouble() / totalCommits) / expectedProb else 0.0
            pairs += CouplingPair(pair.first, pair.second, support, confAB, confBA, lift, 0.0, 0.0)
        }

        // Sort by support desc, apply cap
        val sortedPairs = pairs.sortedByDescending { it.support }
        val cappedPairs = sortedPairs.take(5000)

        // Compute SOC = sum of confidence for each file
        val socByFile = mutableMapOf<String, Double>()
        for (p in cappedPairs) {
            socByFile[p.fileA] = (socByFile[p.fileA] ?: 0.0) + p.confidenceAB
            socByFile[p.fileB] = (socByFile[p.fileB] ?: 0.0) + p.confidenceBA
        }

        // Enrich pairs with SOC values
        val enriched = cappedPairs.map { p ->
            p.copy(socA = socByFile[p.fileA] ?: 0.0, socB = socByFile[p.fileB] ?: 0.0)
        }

        return ChangeCouplingResult(pairs = enriched, socByFile = socByFile)
    }
}
