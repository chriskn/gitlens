package com.github.chriskn.gitlens.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class FilteredByReason(
    val merges: Int,
    val ignoredMessages: Int,
)

/**
 * `gitlens_summary.json` (PLAN-PRD §2.9). The field order is the order in the file; [config] is the resolved
 * configuration as a JSON tree.
 */
@Serializable
data class Summary(
    val schemaVersion: Int,
    val toolVersion: String,
    val gitCommitSha: String,
    val branch: String,
    val analysisTimestamp: String,
    @SerialName("readPeriodStart") val windowStartDate: String?,
    @SerialName("readPeriodEnd") val windowEndDate: String,
    val totalCommitsScanned: Int,
    val commitsFilteredOut: Int,
    val commitsFilteredOutByReason: FilteredByReason,
    val couplingCommitsExcluded: Int,
    val bugfixPatternCount: Int,
    val bugfixCommitsMatched: Int,
    val commitsWithIssueKeyRatio: Double?,
    val commitsKeyedByMerge: Int,
    val insightsRun: List<String>,
    val anonymizationMode: String,
    val saltId: String?,
    val configHash: String,
    val config: JsonElement,
)
