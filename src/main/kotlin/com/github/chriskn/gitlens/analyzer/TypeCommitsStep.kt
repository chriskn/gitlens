package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.FixSource
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.IssueTypeCoverage
import com.github.chriskn.gitlens.model.IssueTypes
import com.github.chriskn.gitlens.model.TypedCommits
import com.github.chriskn.gitlens.pipeline.FilterStage
import com.github.chriskn.gitlens.pipeline.IssueTypeStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step

/**
 * The one rule that says what a fix is. The ticket decides: a commit is a fix when one of its tickets, of its own or of
 * its merge, has a type of `insights.issueTypes.bugTypes`. Only when no ticket has a known type does the message
 * decide. The type shown is that of the bug among several tickets, otherwise that of the first.
 */
class IssueTypeRule(private val types: IssueTypes, bugTypes: List<String>) {

    private val bugs = bugTypes.map { it.trim().lowercase() }.toSet()

    fun apply(commit: HistoryCommit): HistoryCommit {
        val known = CommitFactsBuilder.keysOf(commit).mapNotNull { types.byKey[it.key] }
        if (known.isEmpty()) return commit
        val bug = known.firstOrNull { it.lowercase() in bugs }
        return commit.copy(issueType = bug ?: known.first(), fixSource = if (bug != null) FixSource.TICKET else null)
    }
}

/** Applies the file of issue types to the filtered commits; it runs after the cache, so a new file is read at once. */
class TypeCommitsStep : Step<TypedCommits> {
    override val name = "TypeCommits"
    override val produces: ResultKey<TypedCommits> = IssueTypeStage.COMMITS
    override val needs: Set<ResultKey<*>> =
        setOf(RunInput.SETTINGS, RunInput.WARNINGS, FilterStage.FILTERED, IssueTypeStage.LOADED)

    override fun run(results: Results): TypedCommits {
        val commits = results[FilterStage.FILTERED].commits
        val types = results[IssueTypeStage.LOADED].types ?: return TypedCommits(commits, null)
        val named = commits.flatMap { c -> CommitFactsBuilder.keysOf(c).map { it.key } }.toSet()
        val missing = types.byKey.keys.count { it !in named }
        if (missing == types.byKey.size) {
            results[RunInput.WARNINGS] += "No commit of the run names a key of insights.issueTypes.file; the message " +
                "alone decides what a fix is."
        }
        val rule = IssueTypeRule(types, results[RunInput.SETTINGS].insights.issueTypes.bugTypes)
        return TypedCommits(commits.map(rule::apply), IssueTypeCoverage(types.byKey.size, missing))
    }
}
