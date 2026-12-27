package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.HistoryRiskClass
import com.github.chriskn.gitlens.model.HistoryRiskRow
import com.github.chriskn.gitlens.model.OwnershipRow
import com.github.chriskn.gitlens.model.SourceFile
import kotlin.math.max
import kotlin.math.sqrt

/**
 * `history_risk_score` (deprecated): a weighted score from the history of a class, 0 is calm and 10 is critical.
 * It is called
 * history risk because it says nothing about the quality of the code (CodeScene uses "Code Health" for that).
 * Components: relative churn after Nagappan and Ball (`lines_churned / loc`), `minor_contributors_blame`, the inverse
 * of the number of authors by Avelino et al., the Fractal Value and `main_author_inactive`. Each component is turned
 * into a Z-score over all classes, summed with `insights.historyRisk.weights` and scaled to 0 to 10 between the worst
 * and the best class. A value that is not defined (no blame, no commit) counts as 0 in the score and stays empty in the
 * row. A score above `refactorAbove` is REFACTOR, above `superviseAbove` SUPERVISE, else OK. The weights
 * are own choices without a source and the calibration is open.
 */
class HistoryRiskInsight(private val settings: Settings) {

    private class Raw(
        val file: SourceFile,
        val relChurn: Double,
        val minor: Int?,
        val authors: Int,
        val fractal: Double?,
        val inactive: Boolean
    )

    fun analyze(files: List<SourceFile>, facts: Facts, ownership: Map<String, OwnershipRow>): List<HistoryRiskRow> {
        val raws = files.map { f ->
            val fileFacts = facts[f.path]
            val own = ownership[f.path]
            Raw(
                f,
                fileFacts.linesChurned.toDouble() / max(1, f.loc),
                own?.minorContributorsBlame,
                own?.doaAuthorCount ?: 0,
                fileFacts.authors.fractalValue,
                own?.mainAuthorInactive ?: false,
            )
        }
        if (raws.isEmpty()) return emptyList()
        val w = settings.insights.historyRisk.weights
        val zRel = z(raws.map { it.relChurn })
        val zMinor = z(raws.map { (it.minor ?: 0).toDouble() })
        val zInv = z(raws.map { 1.0 / max(1, it.authors) })
        val zFractal = z(raws.map { it.fractal ?: 0.0 })
        val zInactive = z(raws.map { if (it.inactive) 1.0 else 0.0 })
        val bad = raws.indices.map { i ->
            w.relChurn * zRel[i] + w.minorCount * zMinor[i] + w.invDoaAuthorCount * zInv[i] +
                w.fractalValue * zFractal[i] + w.mainAuthorInactive * zInactive[i]
        }
        val lo = bad.min()
        val range = (bad.max() - lo).coerceAtLeast(MIN_RANGE)
        return raws.mapIndexed { i, r ->
            val score = MAX_SCORE * (bad[i] - lo) / range
            val cls = when {
                score > settings.insights.historyRisk.refactorAbove -> HistoryRiskClass.REFACTOR
                score > settings.insights.historyRisk.superviseAbove -> HistoryRiskClass.SUPERVISE
                else -> HistoryRiskClass.OK
            }
            HistoryRiskRow(
                r.file.classFqn,
                r.file.packageName,
                r.relChurn,
                r.minor,
                r.authors,
                r.fractal,
                r.inactive,
                score,
                cls,
                r.file.path
            )
        }
    }

    private fun z(values: List<Double>): List<Double> {
        val mean = values.average()
        val std = sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
        return values.map { if (std == 0.0) 0.0 else (it - mean) / std }
    }
}

private const val MIN_RANGE = 1e-9
private const val MAX_SCORE = 10.0
