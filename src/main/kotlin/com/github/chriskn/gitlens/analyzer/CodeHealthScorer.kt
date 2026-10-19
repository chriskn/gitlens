package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.RepositorySnapshot
import kotlin.math.max

// ──────── DTOs ────────

enum class HealthClass { OK, SUPERVISE, REFACTOR }

data class FileHealth(
    val path: String,
    val score: Double,       // 0–10 (10 = healthy, 0 = critical), WARNING: "beta" until Phase 6
    val healthClass: HealthClass,
    val componentZScores: ComponentZScores,
)

data class ComponentZScores(
    val relChurnZ: Double,
    val minorCountZ: Double,
    val invTruckFactorZ: Double,
    val fragmentationZ: Double,
    val orphanZ: Double,
)

data class CodeHealthResult(
    val fileHealth: Map<String, FileHealth>,
    val repoHealthClass: HealthClass,
    val refactorFiles: List<String>,
    val superviseFiles: List<String>,
    val beta: Boolean = true,  // Unvalidated until Phase 6 calibration
) : AnalysisResult

// ──────── Scorer ────────

/**
 * Computes a composite 0–10 health score per file using weighted Z-scores.
 * Higher = healthier. Marked BETA until Phase 6 calibration on real repos.
 *
 * Method: for each component metric, compute Z-score across all files in the repo,
 * then apply signed weight (+ = high value is bad → flip sign), sum, rescale to 0–10.
 */
class CodeHealthScorer {

    fun score(
        snapshot: RepositorySnapshot,
        basicMetrics: BasicMetricsResult,
        ownershipResult: OwnershipResult,
        truckFactorResult: TruckFactorResult,
        config: GitlensConfig,
    ): CodeHealthResult {
        val weights = config.codeHealth.weights
        val thresholds = config.thresholds

        // Collect raw component values for each file
        data class RawValues(
            val relChurn: Double,
            val minorCount: Double,
            val invTF: Double,      // 1 / truck factor (number of owners)
            val fragmentation: Double,
            val orphan: Double,     // 0 or 1
        )

        val rawByFile = mutableMapOf<String, RawValues>()
        for (path in basicMetrics.fileMetrics.keys) {
            val fm = basicMetrics.fileMetrics[path] ?: continue
            val own = ownershipResult.fileOwnership[path]
            val tfFile = truckFactorResult.fileFactors[path]
            val ownerCount = tfFile?.owners?.size ?: 1
            rawByFile[path] = RawValues(
                relChurn = fm.relChurn,
                minorCount = (own?.minorContributorCount ?: 0).toDouble(),
                invTF = 1.0 / max(1, ownerCount).toDouble(),
                fragmentation = own?.fragmentation ?: 0.0,
                orphan = if (tfFile?.isOrphan == true) 1.0 else 0.0,
            )
        }

        if (rawByFile.isEmpty()) return CodeHealthResult(emptyMap(), HealthClass.OK, emptyList(), emptyList())

        // Compute Z-scores per dimension
        fun Map<String, RawValues>.zScores(extractor: (RawValues) -> Double): Map<String, Double> {
            val values = values.map(extractor)
            val mean = values.average()
            val variance = values.map { (it - mean) * (it - mean) }.average()
            val std = if (variance > 0) Math.sqrt(variance) else 1.0
            return keys.associateWith { path -> (extractor(this[path]!!) - mean) / std }
        }

        val zRelChurn = rawByFile.zScores { it.relChurn }
        val zMinorCount = rawByFile.zScores { it.minorCount }
        val zInvTF = rawByFile.zScores { it.invTF }
        val zFragmentation = rawByFile.zScores { it.fragmentation }
        val zOrphan = rawByFile.zScores { it.orphan }

        // Weighted sum (higher = worse), then flip and normalise to 0–10
        val rawScores = rawByFile.keys.associateWith { path ->
            weights.relChurn * (zRelChurn[path] ?: 0.0) +
                weights.minorCount * (zMinorCount[path] ?: 0.0) +
                weights.invTruckFactor * (zInvTF[path] ?: 0.0) +
                weights.fragmentation * (zFragmentation[path] ?: 0.0) +
                weights.orphan * (zOrphan[path] ?: 0.0)
        }

        val minRaw = rawScores.values.minOrNull() ?: 0.0
        val maxRaw = rawScores.values.maxOrNull() ?: 1.0
        val range = (maxRaw - minRaw).coerceAtLeast(1e-9)

        val fileHealth = rawByFile.keys.associateWith { path ->
            val raw = rawScores[path] ?: 0.0
            // Flip: lower raw (less bad) → higher score
            val score = 10.0 * (1.0 - (raw - minRaw) / range)
            val rounded = (score * 100).toLong().toDouble() / 100
            val hClass = when {
                rounded >= thresholds.healthSupervise -> HealthClass.OK
                rounded >= thresholds.healthRefactor -> HealthClass.SUPERVISE
                else -> HealthClass.REFACTOR
            }
            FileHealth(
                path = path,
                score = rounded,
                healthClass = hClass,
                componentZScores = ComponentZScores(
                    relChurnZ = zRelChurn[path] ?: 0.0,
                    minorCountZ = zMinorCount[path] ?: 0.0,
                    invTruckFactorZ = zInvTF[path] ?: 0.0,
                    fragmentationZ = zFragmentation[path] ?: 0.0,
                    orphanZ = zOrphan[path] ?: 0.0,
                ),
            )
        }

        val refactorFiles = fileHealth.values.filter { it.healthClass == HealthClass.REFACTOR }.map { it.path }
        val superviseFiles = fileHealth.values.filter { it.healthClass == HealthClass.SUPERVISE }.map { it.path }
        val repoHealth = when {
            refactorFiles.size > fileHealth.size / 3 -> HealthClass.REFACTOR
            superviseFiles.size + refactorFiles.size > fileHealth.size / 2 -> HealthClass.SUPERVISE
            else -> HealthClass.OK
        }

        return CodeHealthResult(fileHealth, repoHealth, refactorFiles, superviseFiles)
    }
}
