package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.export.AppData
import com.github.chriskn.gitlens.export.AppFile

// ──────── DTOs ────────

data class FileDelta(val path: String, val field: String, val before: String, val after: String, val trend: String)

data class DeltaReport(
    val reportA: String,      // path/timestamp of first report
    val reportB: String,
    // Top-level changes
    val truckFactorDelta: Int?,   // B - A
    val totalFilesDelta: Int,
    val totalAuthorsDelta: Int,
    val minorContributorDelta: Int,
    // New risk files (not in A, health=REFACTOR in B or new orphan)
    val newRiskFiles: List<String>,
    // Resolved risk files (were REFACTOR in A, now OK/SUPERVISE in B)
    val resolvedRiskFiles: List<String>,
    // Health distribution shift
    val refactorCountDelta: Int?,
    val superviseCountDelta: Int?,
    // Notable per-file deltas
    val biggestChurnGainers: List<FileDelta>,
)

// ──────── Analyzer ────────

class DeltaAnalyzer {

    fun diff(a: AppData, b: AppData): DeltaReport {
        val aFiles = a.files.associateBy { it.path }
        val bFiles = b.files.associateBy { it.path }
        val newPaths = bFiles.keys - aFiles.keys
        val allPaths = aFiles.keys + bFiles.keys

        // New risk files: appeared in B with REFACTOR health or orphan
        val newRisk = (newPaths + bFiles.keys.filter { p ->
            val af = aFiles[p]
            val bf = bFiles[p] ?: return@filter false
            (bf.healthClass == "REFACTOR" && af?.healthClass != "REFACTOR") ||
                (bf.isOrphan && af?.isOrphan != true)
        }).distinct().sorted()

        // Resolved: were REFACTOR/orphan in A, now OK in B
        val resolved = aFiles.keys.filter { p ->
            val af = aFiles[p] ?: return@filter false
            val bf = bFiles[p] ?: return@filter false
            (af.healthClass == "REFACTOR" && bf.healthClass == "OK") ||
                (af.isOrphan && !bf.isOrphan)
        }.sorted()

        // Biggest churn gainers
        val churnGainers = allPaths.mapNotNull { p ->
            val af = aFiles[p]; val bf = bFiles[p] ?: return@mapNotNull null
            val delta = (bf.absChurnAdded + bf.absChurnDeleted) - ((af?.absChurnAdded ?: 0) + (af?.absChurnDeleted ?: 0))
            if (delta <= 0) null
            else FileDelta(p, "abs-churn", af?.let { (it.absChurnAdded + it.absChurnDeleted).toString() } ?: "—",
                (bf.absChurnAdded + bf.absChurnDeleted).toString(), "+$delta")
        }.sortedByDescending { it.after.toIntOrNull() ?: 0 }.take(10)

        return DeltaReport(
            reportA = "${a.metadata.repoPath}@${a.metadata.headSha.take(8)} (${a.metadata.generatedAt.take(10)})",
            reportB = "${b.metadata.repoPath}@${b.metadata.headSha.take(8)} (${b.metadata.generatedAt.take(10)})",
            truckFactorDelta = if (a.summary.projectTruckFactor != null && b.summary.projectTruckFactor != null)
                b.summary.projectTruckFactor - a.summary.projectTruckFactor else null,
            totalFilesDelta = b.summary.totalFiles - a.summary.totalFiles,
            totalAuthorsDelta = b.summary.totalAuthors - a.summary.totalAuthors,
            minorContributorDelta = b.summary.minorContributorCountRepo - a.summary.minorContributorCountRepo,
            newRiskFiles = newRisk,
            resolvedRiskFiles = resolved,
            refactorCountDelta = if (a.codeHealth != null && b.codeHealth != null)
                b.codeHealth.refactorCount - a.codeHealth.refactorCount else null,
            superviseCountDelta = if (a.codeHealth != null && b.codeHealth != null)
                b.codeHealth.superviseCount - a.codeHealth.superviseCount else null,
            biggestChurnGainers = churnGainers,
        )
    }
}
