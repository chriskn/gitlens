package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.AuthorEdgeRow
import com.github.chriskn.gitlens.model.AuthorRow
import com.github.chriskn.gitlens.model.BugfixStormRow
import com.github.chriskn.gitlens.model.ChurnSizeRow
import com.github.chriskn.gitlens.model.CommitClassRow
import com.github.chriskn.gitlens.model.CommitMessageRow
import com.github.chriskn.gitlens.model.CommitRiskRow
import com.github.chriskn.gitlens.model.CrossOwnerRow
import com.github.chriskn.gitlens.model.FeatureClassRow
import com.github.chriskn.gitlens.model.FeatureCommitRow
import com.github.chriskn.gitlens.model.FeatureRow
import com.github.chriskn.gitlens.model.HistoryRiskRow
import com.github.chriskn.gitlens.model.InsightResults
import com.github.chriskn.gitlens.model.LateNightRow
import com.github.chriskn.gitlens.model.RepeatOffenderRow
import com.github.chriskn.gitlens.pipeline.ResultKey

/** The four tables `features` writes. */
class FeatureRows(
    val features: List<FeatureRow>,
    val classes: List<FeatureClassRow>,
    val commits: List<FeatureCommitRow>,
    val commitClasses: List<CommitClassRow>
)

/** The three tables `author_graphs` writes. */
class AuthorGraphRows(
    val edges: List<AuthorEdgeRow>,
    val crossOwner: List<CrossOwnerRow>,
    val lateNight: List<LateNightRow>
)

/** The keys of the insight results. They live here, not in a step class, so no step knows another one. */
object InsightStage {
    val OWNERSHIP = ResultKey<OwnershipInsightResult>("ownership")
    val HISTORY_RISK = ResultKey<List<HistoryRiskRow>>("historyRisk")
    val WORK_CONTEXT = ResultKey<WorkContext>("workContext")

    /** The churn and size rows before the commit risk aggregates are added; also the input of `commit_risk`. */
    val CHURN_BASE = ResultKey<List<ChurnSizeRow>>("churnBase")
    val CHURN_SIZE = ResultKey<List<ChurnSizeRow>>("churnSize")
    val REPEAT_OFFENDERS = ResultKey<List<RepeatOffenderRow>>("repeatOffenders")
    val BUGFIX_STORMS = ResultKey<List<BugfixStormRow>>("bugfixStorms")
    val COMMIT_RISK = ResultKey<List<CommitRiskRow>>("commitRisk")
    val COMMIT_MESSAGES = ResultKey<List<CommitMessageRow>>("commitMessages")
    val FEATURES = ResultKey<FeatureRows>("features")
    val AUTHORS = ResultKey<List<AuthorRow>>("authors")
    val AUTHOR_GRAPHS = ResultKey<AuthorGraphRows>("authorGraphs")
    val INSIGHTS = ResultKey<InsightResults>("insights")
}
