package com.github.chriskn.gitlens.model

/** The types of the tickets by their key in upper case, from the file of the run; [contentHash] is that of the file. */
class IssueTypes(val byKey: Map<String, String>, val contentHash: String)

/** The issue types of a run, null without a file. */
class LoadedIssueTypes(val types: IssueTypes?)

/** The filtered commits with the type of their ticket and the reason they are a fix. */
class TypedCommits(val commits: List<HistoryCommit>, val coverage: IssueTypeCoverage?)

/** How far the file of issue types reaches: the tickets in it and those of them that no commit names. */
data class IssueTypeCoverage(val inFile: Int, val notInHistory: Int)
