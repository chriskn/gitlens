package com.github.chriskn.gitlens.model

import java.time.LocalDate

/**
 * Everything that follows from the history of one file along its renames, computed once per run. Plain data:
 * no formula sits in a getter, a consumer reads the value instead of deriving it again from the commits.
 */
data class FileFacts(
    val path: String,
    /** The commits that touched the file, once each, in the order of the first touch (the oldest first). */
    val commits: List<HistoryCommit>,
    /** The same commits ordered by committer time, then sha. */
    val commitsChronological: List<HistoryCommit>,
    /** The UTC dates of [commits], ascending. */
    val changeDates: List<LocalDate>,
    val commitCount: Int,
    /** Summed over all touches of the file, as `numstat` reports them. */
    val linesAdded: Long,
    val linesDeleted: Long,
    val linesChurned: Long,
    /** The bug fixes among [commitsChronological]; their number is [bugfixCommits]. */
    val bugfixes: List<HistoryCommit>,
    val bugfixCommits: Int,
    /** The fixes divided by the commits; null without a commit. */
    val bugfixRatio: Double?,
    val firstChange: LocalDate?,
    val lastChange: LocalDate?,
    /** The days from the first and the last change to the end of the read period, never below 0. */
    val daysSinceFirstCommit: Int?,
    val daysSinceLastChange: Int?,
    val authors: AuthorStats,
    /** The shas of the commits that touch the file and count for Change Coupling, see [CommitFact.countedFiles]. */
    val couplingCommits: Set<String>,
)

/**
 * What the commits of all classes of one package give; the commits are the union, not the sum of the classes.
 */
data class PackageFacts(
    val packageName: String,
    val classCount: Int,
    val commits: List<HistoryCommit>,
    val commitCount: Int,
    val linesChurned: Long,
    val bugfixCommits: Int,
    /** The fixes divided by the commits; null without a commit. */
    val bugfixRatio: Double?,
    val linesOfCode: Long,
    /** The days from the last change of any class to the end of the read period; null without a commit. */
    val daysSinceLastChange: Int?,
    val authors: AuthorStats,
)

/**
 * What the filtered commits give for the summary: how many there are, how many fix a bug, how many name a
 * ticket, how many take the ticket of their merge and how many have one either way.
 */
data class CommitFacts(
    val count: Int,
    val bugfixCommits: Int,
    val commitsWithIssueKey: Int,
    val commitsKeyedByMerge: Int,
    val commitsWithKey: Int,
    val commitsWithTicket: Int,
    val commitsWithPullRequest: Int,
    val commitsByAutomatedAuthors: Int,
    val commitsWithIssueType: Int,
    val bugfixCommitsByTicket: Int,
)

/**
 * What follows from one filtered commit and the settings of the run, computed once per run. The commit messages, the
 * risk, the features and the authors read it.
 */
data class CommitFact(
    val commit: HistoryCommit,
    /**
     * The files that `filters.maxFilesPerCommit` counts: those the path filter accepts, and those it does not accept
     * but whose file is analysed under a later path.
     */
    val countedFiles: Int,
    /** Lines added plus lines deleted over all files of the commit. */
    val linesChanged: Long,
    val bugfix: Boolean,
    /** More files or more lines than `insights.bigBang` allows. */
    val bigBang: Boolean,
    /** Written within `insights.lateNightHours` in the author's local time. */
    val lateNight: Boolean,
    /** Written on a Saturday or a Sunday in the author's local time. */
    val weekend: Boolean,
    /** The message of the commit itself names a key. */
    val hasOwnKey: Boolean,
    /**
     * The keys of the message, then those keys of the merge whose kind the message does not name: a commit with a
     * ticket still belongs to the pull request that brought it in.
     */
    val keys: List<CommitKey>,
    /** The classes of the analysed commit that the commit changed, along their renames. */
    val classes: List<SourceFile>,
) {
    val hasKey: Boolean get() = keys.isNotEmpty()

    fun has(kind: IssueKeyKind): Boolean = keys.any { it.kind == kind }
}

/** The filtered commits of one author, in the order of the history; the dates are UTC author dates. */
data class AuthorFacts(
    val author: Identity,
    val commits: List<CommitFact>,
    val firstCommit: LocalDate,
    val lastCommit: LocalDate,
    /** The author is a bot. */
    val automated: Boolean,
)

/** The facts of a run: for every file of the analysed commit, for every package and for the commits. */
class Facts(
    private val byPath: Map<String, FileFacts>,
    val packages: List<PackageFacts>,
    /** Every filtered commit, in the order of the history. */
    val commits: List<CommitFact>,
    val commitTotals: CommitFacts,
    val authors: List<AuthorFacts>,
) {
    val paths: Set<String> get() = byPath.keys

    /** The facts of [path]; a path without history has facts with no commits. */
    operator fun get(path: String): FileFacts = byPath[path] ?: FileFactsFactory.empty(path)
}

/** The facts of a file without any commit. */
object FileFactsFactory {
    fun empty(path: String) = FileFacts(
        path = path,
        commits = emptyList(),
        commitsChronological = emptyList(),
        changeDates = emptyList(),
        commitCount = 0,
        linesAdded = 0, linesDeleted = 0, linesChurned = 0,
        bugfixes = emptyList(), bugfixCommits = 0, bugfixRatio = null,
        firstChange = null, lastChange = null, daysSinceFirstCommit = null, daysSinceLastChange = null,
        authors = AuthorStats.of(emptyList()), couplingCommits = emptySet(),
    )
}
