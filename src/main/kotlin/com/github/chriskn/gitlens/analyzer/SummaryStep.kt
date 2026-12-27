package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.KNOWN_INSIGHTS
import com.github.chriskn.gitlens.config.hash
import com.github.chriskn.gitlens.config.toJson
import com.github.chriskn.gitlens.model.FilteredByReason
import com.github.chriskn.gitlens.model.InsightResults
import com.github.chriskn.gitlens.model.Summary
import com.github.chriskn.gitlens.pipeline.FilterStage
import com.github.chriskn.gitlens.pipeline.HistoryStage
import com.github.chriskn.gitlens.pipeline.IssueTypeStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.WindowStage
import java.time.Clock

object SummaryStage {
    val SUMMARY = ResultKey<Summary>("summary")
}

/**
 * The summary: what was read, what the filters dropped and which insights ran. The tool version, the schema
 * version and the format of the timestamp come from the caller, because the analyzer must not know the export.
 */
class SummaryStep(
    private val toolVersion: String,
    private val schemaVersion: Int,
    private val timestamp: (Clock) -> String,
) : Step<Summary> {
    override val name = "BuildSummary"
    override val produces: ResultKey<Summary> = SummaryStage.SUMMARY
    override val needs: Set<ResultKey<*>> = setOf(
        RunInput.SETTINGS,
        RunInput.PARAMETERS,
        WindowStage.WINDOW,
        HistoryStage.LOADED,
        FilterStage.FILTERED,
        IssueTypeStage.LOADED,
        IssueTypeStage.COMMITS,
        MetricsStage.FACTS,
        MetricsStage.COUPLING,
        InsightStage.INSIGHTS,
    )

    override fun run(results: Results): Summary {
        val settings = results[RunInput.SETTINGS]
        val window = results[WindowStage.WINDOW]
        val loaded = results[HistoryStage.LOADED]
        val filtered = results[FilterStage.FILTERED]
        val merges = if (settings.filters.ignoreMergeCommits) loaded.history.mergeCommits else 0
        val coverage = results[IssueTypeStage.COMMITS].coverage
        val mainBranch = loaded.history.mainBranch
        val commitFacts = results[MetricsStage.FACTS].commitTotals
        return Summary(
            schemaVersion = schemaVersion,
            toolVersion = toolVersion,
            gitCommitSha = window.sha,
            branch = settings.analysis.branch,
            analysisTimestamp = timestamp(results[RunInput.PARAMETERS].clock),
            windowStartDate = window.start?.toString(),
            windowEndDate = window.end.toString(),
            totalCommitsScanned = loaded.history.totalCommits,
            commitsFilteredOut = merges + filtered.ignoredMessages,
            commitsFilteredOutByReason = FilteredByReason(merges = merges, ignoredMessages = filtered.ignoredMessages),
            couplingCommitsExcluded = results[MetricsStage.COUPLING].excludedCommits,
            bugfixPatternCount = settings.filters.bugfixPatterns.size,
            bugfixCommitsMatched = commitFacts.bugfixCommits,
            commitsWithIssueKeyRatio = if (commitFacts.count == 0) {
                null
            } else {
                commitFacts.commitsWithIssueKey.toDouble() / commitFacts.count
            },
            commitsKeyedByMerge = commitFacts.commitsKeyedByMerge,
            commitsWithTicket = commitFacts.commitsWithTicket,
            commitsWithPullRequest = commitFacts.commitsWithPullRequest,
            commitsWithAnyKey = commitFacts.commitsWithKey,
            commitsByAutomatedAuthors = commitFacts.commitsByAutomatedAuthors,
            mainBranchCommits = mainBranch.commits,
            mainBranchMergeCommits = mainBranch.merges,
            mainBranchSquashCommits = mainBranch.squashes,
            mainBranchDirectCommits = mainBranch.direct,
            commitsWithIssueType = coverage?.let { commitFacts.commitsWithIssueType },
            bugfixCommitsByTicket = coverage?.let { commitFacts.bugfixCommitsByTicket },
            issueTypesInFile = coverage?.inFile,
            issueTypesNotInHistory = coverage?.notInHistory,
            insightsRun = insightsRun(results[InsightStage.INSIGHTS]),
            anonymizationMode = settings.anonymize.mode,
            saltId = loaded.saltId,
            configHash = settings.hash(results[IssueTypeStage.LOADED].types?.contentHash),
            config = settings.toJson(),
        )
    }

    private fun insightsRun(insights: InsightResults): List<String> {
        val work = insights.work
        val ran = setOfNotNull(
            "churn_size".takeIf { insights.churnSize != null },
            "repeat_offenders".takeIf { insights.repeatOffenders != null },
            "bugfix_storms".takeIf { insights.bugfixStorms != null },
            "ownership_doa".takeIf { insights.ownershipDoa != null },
            "history_risk_score".takeIf { insights.historyRisk != null },
            "commit_risk".takeIf { work.commitRisk != null },
            "commit_messages".takeIf { work.commitMessages != null }, "features".takeIf { work.features != null },
            "authors".takeIf { work.authors != null }, "author_graphs".takeIf { work.authorEdges != null },
        )
        return KNOWN_INSIGHTS.filter { it in ran }
    }
}
