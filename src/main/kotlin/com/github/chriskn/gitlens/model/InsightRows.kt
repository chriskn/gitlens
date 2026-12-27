package com.github.chriskn.gitlens.model

import java.time.LocalDate

/** One row of `gitlens_insight_churn_size`. */
data class ChurnSizeRow(
    val classFqn: String,
    val packageName: String,
    val loc: Int,
    val commitCountTotal: Int,
    val daysSinceLastChange: Int?,
    /** Mean of the days between the first and the last commit divided by the gaps; null below two commits. */
    val meanDaysBetweenChanges: Double?,
    /** The mean is at least `insights.stableMeanPeriod`. */
    val stable: Boolean,
    val churnSizeScore: Double,
    val churnSizeRank: Int,
    /** Mean and maximum `risk_score` of the commits that touched the class; null unless `commit_risk` ran. */
    val avgRiskScore: Double? = null,
    val maxRiskScore: Double? = null,
    /** Not a column: the key of the file, since two files can have the same `class_fqn`. */
    val repoPath: String = "",
)

/** One row of `gitlens_insight_repeat_offenders`: a class with many commits of which some are bug fixes. */
data class RepeatOffenderRow(
    val classFqn: String,
    val packageName: String,
    val commitCountTotal: Int,
    val bugfixCommitCount: Int,
    val bugfixRatio: Double,
    val repeatOffenderRank: Int,
    /** Not a column: the key of the file, since two files can have the same `class_fqn`. */
    val repoPath: String = "",
)

/** One row of `gitlens_insight_bugfix_storms`: a class with at least one storm of bug fixes inside the storm window. */
data class BugfixStormRow(
    val classFqn: String,
    val packageName: String,
    val stormCount: Int,
    val bugfixCommitCount: Int,
    val firstStormStart: LocalDate,
    val lastStormEnd: LocalDate,
    /** Not a column: the key of the file, since two files can have the same `class_fqn`. */
    val repoPath: String = "",
)

/**
 * One line of `gitlens_metrics_legend`: one column of a table or one summary field. [position] keeps the order of the
 * lines.
 */
data class LegendRow(
    val position: Int,
    val table: String,
    val column: String,
    val type: String,
    val unit: String,
    val description: String,
)

/** The insights of a run. A null list means the insight did not run (it is not in `insights_run`). */
data class InsightResults(
    val churnSize: List<ChurnSizeRow>? = null,
    val repeatOffenders: List<RepeatOffenderRow>? = null,
    val bugfixStorms: List<BugfixStormRow>? = null,
    val ownershipDoa: List<OwnershipRow>? = null,
    val truckFactor: List<TruckFactorRow>? = null,
    val historyRisk: List<HistoryRiskRow>? = null,
    val work: WorkInsightResults = WorkInsightResults(),
)

/**
 * One row of `gitlens_insight_ownership_doa`. [classFqn] is the `class_fqn` of a class
 * or, for a file without a JVM class, its `repo_path`. The blame columns are null when the file was not blamed.
 */
data class OwnershipRow(
    val classFqn: String,
    val packageName: String,
    val repoPath: String,
    val doaMainAuthor: String?,
    val doaMainValue: Double?,
    val doaAuthorCount: Int,
    /** The names of the authors by Avelino et al., separated by `;` (the input of `gitlens offboard`). */
    val doaAuthors: String,
    val mainAuthorInactive: Boolean,
    val singleAuthorFile: Boolean,
    val minorContributorsBlame: Int?,
    val blameLines: Int?,
)

/**
 * One row of `gitlens_insight_truck_factor`: the Truck Factor of the project and of every package (Avelino et al.
 * 2016).
 */
data class TruckFactorRow(
    val scope: String,
    val name: String,
    val fileCount: Int,
    val truckFactor: Int,
    val authorCount: Int,
)

enum class HistoryRiskClass { OK, SUPERVISE, REFACTOR }

/** One row of `gitlens_insight_history_risk_score` (deprecated). */
data class HistoryRiskRow(
    val classFqn: String,
    val packageName: String,
    val relChurn: Double,
    val minorContributorsBlame: Int?,
    val doaAuthorCount: Int,
    val fractalValue: Double?,
    val mainAuthorInactive: Boolean,
    val historyRiskScore: Double,
    val historyRiskClass: HistoryRiskClass,
    /** Not a column: the key of the file, since two files can have the same `class_fqn`. */
    val repoPath: String = "",
)
