package com.github.chriskn.gitlens.model

import java.time.LocalDate

/** One row of `gitlens_insight_commit_messages`: the hygiene of one commit message. */
data class CommitMessageRow(
    val commitSha: String,
    val author: String,
    val commitDate: LocalDate,
    val filesChanged: Int,
    val linesChanged: Long,
    val conventionalType: String?,
    val bugfix: Boolean,
    val hasIssueKey: Boolean,
    /** The ticket keys of the commit, separated by `;`. */
    val issueKeys: String,
    val subjectLength: Int,
    val shortMessage: Boolean,
    val hasBody: Boolean,
    val coAuthorCount: Int,
    val bigBang: Boolean,
    val automatedAuthor: Boolean,
    val issueType: String?,
    val fixSource: FixSource?,
)

/** One row of `gitlens_insight_commit_risk`: a heuristic score from 0 to 10, not validated. */
data class CommitRiskRow(
    val commitSha: String,
    val author: String,
    val commitDate: LocalDate,
    val riskScore: Double,
    val bigBang: Boolean,
    val lateNight: Boolean,
    val churnSizeTouch: Boolean,
    /** Null when too few commits of the run have a key, so that a missing one says nothing. */
    val noIssueKey: Boolean?,
    val newToModule: Boolean,
)

/**
 * One row of `gitlens_insight_features`: a feature is the set of commits with the same ticket key.
 */
data class FeatureRow(
    val issueKey: String,
    val commitCount: Int,
    val authorCount: Int,
    val classCount: Int,
    val packageCount: Int,
    val firstCommitDate: LocalDate,
    val lastCommitDate: LocalDate,
    val kind: IssueKeyKind,
    val bugfixCommits: Int,
    val commitsFromMessage: Int,
    val commitsFromMerge: Int,
    /** The type of the key in the file of issue types. */
    val issueType: String?,
)

/** One row of `gitlens_insight_feature_classes`, the join table from tickets to classes. */
data class FeatureClassRow(
    val issueKey: String,
    val classFqn: String,
    val packageName: String,
    val commitCount: Int,
)

/** One row of `gitlens_insight_feature_commits`, the trace from a key to its commits. */
data class FeatureCommitRow(
    val issueKey: String,
    val commitSha: String,
    val source: KeySource,
)

/** One row of `gitlens_insight_commit_classes`, the trace from a commit to the classes it changed. */
data class CommitClassRow(
    val commitSha: String,
    val classFqn: String,
    val repoPath: String,
)

/** One row of `gitlens_insight_authors`: the life cycle of an author in the read period. */
data class AuthorRow(
    val author: String,
    val firstCommitDate: LocalDate,
    val lastCommitDate: LocalDate,
    val commitCount: Int,
    val classCount: Int,
    val automatedAuthor: Boolean,
)

/** One edge of `gitlens_insight_author_graph`: two authors who worked on the same files (Code Maat `communication`). */
data class AuthorEdgeRow(
    val authorA: String,
    val authorB: String,
    val sharedFiles: Int,
    val coCommits: Int,
    val coordinationGapRatio: Double,
)

/**
 * One row of `gitlens_insight_cross_owner_changes`: commits of an author on files whose main author is someone else.
 */
data class CrossOwnerRow(
    val author: String,
    val owner: String,
    val commitCount: Int,
)

/**
 * One row of `gitlens_insight_late_night_commits`: commits in the late-night window and at the weekend, in the
 * author's local time.
 */
data class LateNightRow(
    val author: String,
    val commitCount: Int,
    val lateNightCommits: Int,
    val lateNightRatio: Double,
    val weekendCommits: Int,
)

/** The work insights of a run; null means the insight did not run. */
data class WorkInsightResults(
    val commitMessages: List<CommitMessageRow>? = null,
    val commitRisk: List<CommitRiskRow>? = null,
    val features: List<FeatureRow>? = null,
    val featureClasses: List<FeatureClassRow>? = null,
    val featureCommits: List<FeatureCommitRow>? = null,
    val commitClasses: List<CommitClassRow>? = null,
    val authors: List<AuthorRow>? = null,
    val authorEdges: List<AuthorEdgeRow>? = null,
    val crossOwnerChanges: List<CrossOwnerRow>? = null,
    val lateNight: List<LateNightRow>? = null,
)
