package com.github.chriskn.gitlens.model

/** One row of `gitlens_insight_churn_size` (PLAN-PRD §6 and §2.7, point 8). */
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
)

/** One row of `gitlens_insight_repeat_offenders`: a class with many commits of which some are bug fixes. */
data class RepeatOffenderRow(
    val classFqn: String,
    val packageName: String,
    val commitCountTotal: Int,
    val bugfixCommitCount: Int,
    val bugfixRatio: Double,
    val repeatOffenderRank: Int,
)

/** One row of `gitlens_insight_bugfix_storms`: a class with at least one storm of bug fixes inside the storm window. */
data class BugfixStormRow(
    val classFqn: String,
    val packageName: String,
    val stormCount: Int,
    val bugfixCommitCount: Int,
    val firstStormStart: String,
    val lastStormEnd: String,
)

/** The insights of a run. A null list means the insight did not run (it is not in `insights_run`). */
data class InsightResults(
    val churnSize: List<ChurnSizeRow>? = null,
    val repeatOffenders: List<RepeatOffenderRow>? = null,
    val bugfixStorms: List<BugfixStormRow>? = null,
)
