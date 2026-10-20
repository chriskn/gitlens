package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.export.AppData

// ──────── DTOs ────────

enum class ThresholdSeverity { OK, WARN, FAIL }

data class ThresholdViolation(
    val rule: String,
    val severity: ThresholdSeverity,
    val message: String,
    val actual: String,
    val threshold: String,
)

data class ThresholdCheckResult(
    val violations: List<ThresholdViolation>,
    val passed: Boolean,          // true if no FAIL violations
    val exitCode: Int,            // 0=ok, 1=violation, 2=error
)

// ──────── Checker ────────

class ThresholdChecker {

    fun check(appData: AppData, config: GitlensConfig): ThresholdCheckResult {
        val violations = mutableListOf<ThresholdViolation>()
        val t = config.thresholds

        // Truck Factor
        val tf = appData.summary.projectTruckFactor
        if (tf != null && tf < 2) {
            violations += ThresholdViolation(
                rule = "truck-factor-min",
                severity = ThresholdSeverity.FAIL,
                message = "Truck Factor is critically low",
                actual = tf.toString(),
                threshold = "≥ 2",
            )
        }

        // Orphan files
        val orphanCount = appData.truckFactor?.orphanFiles?.size ?: 0
        val totalFiles = appData.summary.totalFiles.coerceAtLeast(1)
        val orphanRatio = orphanCount.toDouble() / totalFiles
        if (orphanRatio > 0.3) {
            violations += ThresholdViolation(
                rule = "orphan-file-ratio",
                severity = ThresholdSeverity.FAIL,
                message = "More than 30% of files have inactive main authors",
                actual = "%.0f%%".format(orphanRatio * 100),
                threshold = "≤ 30%",
            )
        } else if (orphanRatio > 0.15) {
            violations += ThresholdViolation(
                rule = "orphan-file-ratio",
                severity = ThresholdSeverity.WARN,
                message = "More than 15% of files have inactive main authors",
                actual = "%.0f%%".format(orphanRatio * 100),
                threshold = "≤ 15%",
            )
        }

        // Code Health: REFACTOR ratio
        val refactorCount = appData.codeHealth?.refactorCount ?: 0
        val refactorRatio = refactorCount.toDouble() / totalFiles
        if (refactorRatio > 0.4) {
            violations += ThresholdViolation(
                rule = "health-refactor-ratio",
                severity = ThresholdSeverity.FAIL,
                message = "More than 40% of files need refactoring",
                actual = "%.0f%%".format(refactorRatio * 100),
                threshold = "≤ 40%",
            )
        } else if (refactorRatio > 0.2) {
            violations += ThresholdViolation(
                rule = "health-refactor-ratio",
                severity = ThresholdSeverity.WARN,
                message = "More than 20% of files need refactoring",
                actual = "%.0f%%".format(refactorRatio * 100),
                threshold = "≤ 20%",
            )
        }

        // Minor contributor ratio
        val minorRatio = appData.summary.minorContributorCountRepo.toDouble() / appData.summary.totalAuthors.coerceAtLeast(1)
        if (minorRatio > 0.7) {
            violations += ThresholdViolation(
                rule = "minor-contributor-ratio",
                severity = ThresholdSeverity.WARN,
                message = "More than 70% of authors are minor contributors",
                actual = "%.0f%%".format(minorRatio * 100),
                threshold = "≤ 70%",
            )
        }

        // Knowledge islands
        val islandCount = appData.truckFactor?.knowledgeIslands?.size ?: 0
        val islandRatio = islandCount.toDouble() / totalFiles
        if (islandRatio > 0.2) {
            violations += ThresholdViolation(
                rule = "knowledge-island-ratio",
                severity = ThresholdSeverity.WARN,
                message = "More than 20% of files have only one lifetime author",
                actual = "%.0f%%".format(islandRatio * 100),
                threshold = "≤ 20%",
            )
        }

        val hasFail = violations.any { it.severity == ThresholdSeverity.FAIL }
        return ThresholdCheckResult(
            violations = violations,
            passed = !hasFail,
            exitCode = if (violations.isEmpty()) 0 else if (hasFail) 1 else 1,
        )
    }
}
