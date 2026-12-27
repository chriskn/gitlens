package com.github.chriskn.gitlens.fixtures

import com.github.chriskn.gitlens.export.table.SCHEMA_VERSION
import com.github.chriskn.gitlens.model.FilteredByReason
import com.github.chriskn.gitlens.model.Summary
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The summary of a made-up run, for tests that read a report. */
object Summaries {

    fun summary(
        sha: String,
        end: String,
        mode: String = "off",
        saltId: String? = null,
        start: String? = null
    ) = Summary(
        schemaVersion = SCHEMA_VERSION,
        toolVersion = "0.2.0",
        gitCommitSha = sha,
        branch = "main",
        analysisTimestamp = "2026-11-27T10:00:00Z",
        windowStartDate = start,
        windowEndDate = end,
        totalCommitsScanned = 10,
        commitsFilteredOut = 0,
        commitsFilteredOutByReason = FilteredByReason(0, 0),
        couplingCommitsExcluded = 0,
        bugfixPatternCount = 3,
        bugfixCommitsMatched = 1,
        commitsWithIssueKeyRatio = 0.5,
        commitsKeyedByMerge = 0,
        commitsWithTicket = 0,
        commitsWithPullRequest = 0,
        commitsWithAnyKey = 0,
        commitsByAutomatedAuthors = 0,
        mainBranchCommits = 0,
        mainBranchMergeCommits = 0,
        mainBranchSquashCommits = 0,
        mainBranchDirectCommits = 0,
        commitsWithIssueType = null,
        bugfixCommitsByTicket = null,
        issueTypesInFile = null,
        issueTypesNotInHistory = null,
        insightsRun = listOf("ownership_doa"),
        anonymizationMode = mode,
        saltId = saltId,
        configHash = "hash",
        config = JsonObject(
            mapOf("insights" to JsonObject(mapOf("truckFactor" to JsonObject(mapOf("coverage" to JsonPrimitive(0.5))))))
        ),
    )
}
