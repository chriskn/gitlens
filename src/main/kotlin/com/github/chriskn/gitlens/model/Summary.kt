package com.github.chriskn.gitlens.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class FilteredByReason(
    val merges: Int,
    @SerialName("ignored_messages") val ignoredMessages: Int,
)

/**
 * `gitlens_summary.json` (PLAN-PRD §2.9). The field order is the order in the file; [config] is the resolved
 * configuration as a JSON tree.
 */
@Serializable
data class Summary(
    @SerialName("schema_version") val schemaVersion: Int,
    @SerialName("tool_version") val toolVersion: String,
    @SerialName("git_commit_sha") val gitCommitSha: String,
    val branch: String,
    @SerialName("analysis_timestamp") val analysisTimestamp: String,
    @SerialName("window_start_date") val windowStartDate: String?,
    @SerialName("window_end_date") val windowEndDate: String,
    @SerialName("total_commits_scanned") val totalCommitsScanned: Int,
    @SerialName("commits_filtered_out") val commitsFilteredOut: Int,
    @SerialName("commits_filtered_out_by_reason") val commitsFilteredOutByReason: FilteredByReason,
    @SerialName("coupling_commits_excluded") val couplingCommitsExcluded: Int,
    @SerialName("bugfix_pattern_count") val bugfixPatternCount: Int,
    @SerialName("bugfix_commits_matched") val bugfixCommitsMatched: Int,
    @SerialName("commits_with_issue_key_ratio") val commitsWithIssueKeyRatio: Double?,
    @SerialName("insights_run") val insightsRun: List<String>,
    @SerialName("anonymization_mode") val anonymizationMode: String,
    @SerialName("salt_id") val saltId: String?,
    @SerialName("config_hash") val configHash: String,
    val config: JsonElement,
)
