package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.AuthorFacts
import com.github.chriskn.gitlens.model.CommitFact
import com.github.chriskn.gitlens.model.CommitFacts
import com.github.chriskn.gitlens.model.CommitKey
import com.github.chriskn.gitlens.model.FixSource
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.IssueKeyKind
import com.github.chriskn.gitlens.model.KeySource
import com.github.chriskn.gitlens.model.SourceFile
import java.time.DayOfWeek

/** What follows from single commits: the marks and keys of each, their totals and the commits by author. */
object CommitFactsBuilder {

    fun of(commit: HistoryCommit, countedFiles: Int, classes: List<SourceFile>, settings: Settings): CommitFact {
        val lines = commit.changes.sumOf { it.linesAdded.toLong() + it.linesDeleted }
        val limits = settings.insights.bigBang
        val written = commit.authored.local()
        return CommitFact(
            commit = commit,
            countedFiles = countedFiles,
            linesChanged = lines,
            bugfix = commit.fixSource != null,
            bigBang = commit.changes.size > limits.maxFiles || lines > limits.maxLines,
            lateNight = settings.typed.lateNightHours.contains(written.hour),
            weekend = written.dayOfWeek == DayOfWeek.SATURDAY || written.dayOfWeek == DayOfWeek.SUNDAY,
            hasOwnKey = commit.features.issueKeys.isNotEmpty(),
            keys = keysOf(commit),
            classes = classes,
        )
    }

    /** The keys of the message, then those of the merge whose kind the message does not name. */
    fun keysOf(commit: HistoryCommit): List<CommitKey> {
        fun keys(names: List<String>, source: KeySource) = names.map { CommitKey(it, kindOf(it, commit), source) }
        val own = keys(commit.features.issueKeys, KeySource.MESSAGE)
        val named = own.map { it.kind }.toSet()
        return own + keys(commit.mergeKeys, KeySource.MERGE)
            .filter { it.kind !in named && it.key !in commit.features.issueKeys }
    }

    private fun kindOf(key: String, commit: HistoryCommit): IssueKeyKind = when {
        key in commit.pullRequests -> IssueKeyKind.PULL_REQUEST
        NUMBER.matches(key) -> IssueKeyKind.UNKNOWN
        else -> IssueKeyKind.TICKET
    }

    fun byAuthor(commits: List<CommitFact>): List<AuthorFacts> =
        commits.groupBy { it.commit.author }.map { (author, own) ->
            val dates = own.map { it.commit.authored.utcDate() }
            AuthorFacts(author, own, dates.min(), dates.max(), own.any { it.commit.automated })
        }

    fun totals(commits: List<CommitFact>) = CommitFacts(
        count = commits.size,
        bugfixCommits = commits.count { it.bugfix },
        commitsWithIssueKey = commits.count { it.hasOwnKey },
        commitsKeyedByMerge = commits.count { it.hasKey && !it.hasOwnKey },
        commitsWithKey = commits.count { it.hasKey },
        commitsWithTicket = commits.count { it.has(IssueKeyKind.TICKET) },
        commitsWithPullRequest = commits.count { it.commit.fromPullRequest || it.has(IssueKeyKind.PULL_REQUEST) },
        commitsWithIssueType = commits.count { it.commit.issueType != null },
        bugfixCommitsByTicket = commits.count { it.commit.fixSource == FixSource.TICKET },
        commitsByAutomatedAuthors = commits.count { it.commit.automated },
    )
}

/** A key that is only a number says nothing about its kind: GitHub counts issues and pull requests in one line. */
private val NUMBER = Regex("""(#|GH-)\d+""")
