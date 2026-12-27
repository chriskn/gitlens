package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.AuthorFacts
import com.github.chriskn.gitlens.model.AuthorStats
import com.github.chriskn.gitlens.model.CommitFact
import com.github.chriskn.gitlens.model.CommitFacts
import com.github.chriskn.gitlens.model.CommitKey
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.FileFacts
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.IssueKeyKind
import com.github.chriskn.gitlens.model.KeySource
import com.github.chriskn.gitlens.model.PackageFacts
import com.github.chriskn.gitlens.model.SourceFile
import com.github.chriskn.gitlens.pipeline.FilterStage
import com.github.chriskn.gitlens.pipeline.IndexStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.WindowStage
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The only place that reads the touches of [FileHistory] and removes the duplicate commits of a file: a commit
 * that changes a file twice along a rename chain is one commit of the file but two touches, whose lines both count.
 */
object FactsBuilder {

    fun build(
        files: List<SourceFile>,
        history: Map<String, List<Touch>>,
        commits: List<HistoryCommit>,
        settings: Settings,
        windowEnd: LocalDate
    ): Facts {
        val couplingLimit = settings.filters.maxFilesPerCommit
        val byPath = LinkedHashMap<String, FileFacts>()
        for ((path, touches) in history) byPath[path] = fileFacts(path, touches, couplingLimit, windowEnd)
        val packages = files.groupBy { it.packageName }.map { (name, members) ->
            val packageCommits = members.flatMap { byPath[it.path]?.commits.orEmpty() }.distinctBy { it.sha }
            PackageFacts(
                packageName = name,
                classCount = members.size,
                commits = packageCommits,
                commitCount = packageCommits.size,
                linesChurned = members.sumOf { byPath[it.path]?.linesChurned ?: 0L },
                bugfixCommits = packageCommits.count { it.features.bugfix },
                authors = AuthorStats.of(packageCommits),
            )
        }
        val classes = classesByCommit(files, byPath)
        val commitFacts = commits.map { commitFact(it, classes[it.sha].orEmpty(), settings) }
        return Facts(byPath, packages, commitFacts, totals(commitFacts), authorFacts(commitFacts))
    }

    /** For every commit the classes it changed, along their renames. */
    private fun classesByCommit(
        files: List<SourceFile>,
        byPath: Map<String, FileFacts>
    ): Map<String, List<SourceFile>> {
        val result = HashMap<String, MutableList<SourceFile>>()
        for (file in files) for (commit in byPath[file.path]?.commits.orEmpty()) {
            result.getOrPut(commit.sha) { ArrayList() }.add(file)
        }
        return result
    }

    private fun commitFact(commit: HistoryCommit, classes: List<SourceFile>, settings: Settings): CommitFact {
        val lines = commit.changes.sumOf { it.linesAdded.toLong() + it.linesDeleted }
        val limits = settings.insights.bigBang
        val written = commit.authored.local()
        return CommitFact(
            commit = commit,
            linesChanged = lines,
            bugfix = commit.features.bugfix,
            bigBang = commit.changes.size > limits.maxFiles || lines > limits.maxLines,
            lateNight = settings.typed.lateNightHours.contains(written.hour),
            weekend = written.dayOfWeek == DayOfWeek.SATURDAY || written.dayOfWeek == DayOfWeek.SUNDAY,
            hasOwnKey = commit.features.issueKeys.isNotEmpty(),
            keys = keysOf(commit),
            classes = classes,
        )
    }

    private fun keysOf(commit: HistoryCommit): List<CommitKey> {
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

    private fun authorFacts(commits: List<CommitFact>): List<AuthorFacts> =
        commits.groupBy { it.commit.author }.map { (author, own) ->
            val dates = own.map { it.commit.authored.utcDate() }
            AuthorFacts(author, own, dates.min(), dates.max())
        }

    private fun totals(commits: List<CommitFact>) = CommitFacts(
        count = commits.size,
        bugfixCommits = commits.count { it.bugfix },
        commitsWithIssueKey = commits.count { it.hasOwnKey },
        commitsKeyedByMerge = commits.count { it.hasKey && !it.hasOwnKey },
        commitsWithKey = commits.count { it.hasKey },
    )

    /**
     * The history of [paths] along the renames of [chain], with the commits of [counted] only. A commit that the filter
     * dropped still carries a rename forward; [counted] holds each commit with the files that count.
     */
    fun history(
        chain: List<HistoryCommit>,
        counted: List<HistoryCommit>,
        paths: Set<String>
    ): Map<String, List<Touch>> {
        val bySha = counted.associateBy { it.sha }
        return FileHistory.build(chain, paths).mapValues { (_, touches) ->
            touches.mapNotNull { touch -> bySha[touch.commit.sha]?.let { Touch(it, touch.change) } }
        }
    }

    /**
     * The commits that touch each of [paths], counted over [commitsNewestFirst], which are all commits and not only the
     * filtered ones. A path no commit touches has an empty list.
     */
    fun touchingCommits(commitsNewestFirst: List<HistoryCommit>, paths: Collection<String>): Map<String, List<String>> {
        val touches = FileHistory.build(commitsNewestFirst, paths.toSet())
        return paths.associateWith { path -> touches[path].orEmpty().map { it.commit.sha }.distinct() }
    }

    private fun fileFacts(path: String, touches: List<Touch>, couplingLimit: Int, windowEnd: LocalDate): FileFacts {
        val commits = touches.map { it.commit }.distinctBy { it.sha }
        val chronological = commits.sortedWith(compareBy({ it.committed.instant }, { it.sha }))
        val bugfixes = chronological.filter { it.features.bugfix }
        val dates = commits.map { it.utcDate() }.sorted()
        val added = touches.sumOf { it.change.linesAdded.toLong() }
        val deleted = touches.sumOf { it.change.linesDeleted.toLong() }
        return FileFacts(
            path = path,
            commits = commits,
            commitsChronological = chronological,
            changeDates = dates,
            commitCount = commits.size,
            linesAdded = added,
            linesDeleted = deleted,
            linesChurned = added + deleted,
            bugfixes = bugfixes,
            bugfixCommits = bugfixes.size,
            bugfixRatio = if (commits.isEmpty()) null else bugfixes.size.toDouble() / commits.size,
            firstChange = dates.firstOrNull(),
            lastChange = dates.lastOrNull(),
            daysSinceFirstCommit = dates.firstOrNull()?.let { daysBefore(it, windowEnd) },
            daysSinceLastChange = dates.lastOrNull()?.let { daysBefore(it, windowEnd) },
            authors = AuthorStats.of(commits),
            couplingCommits = touches.filter { it.commit.changes.size <= couplingLimit }.map { it.commit.sha }.toSet(),
        )
    }
}

/** A key that is only a number says nothing about its kind: GitHub counts issues and pull requests in one line. */
private val NUMBER = Regex("""(#|GH-)\d+""")

/** The facts of the files of the analysed commit, from the history of the filtered commits along the renames. */
class FactsStep : Step<Facts> {
    override val name = "Facts"
    override val produces: ResultKey<Facts> = MetricsStage.FACTS
    override val needs: Set<ResultKey<*>> = setOf(
        RunInput.SETTINGS,
        FilterStage.FILTERED,
        IndexStage.SOURCES,
        WindowStage.WINDOW
    )

    override fun run(results: Results): Facts {
        val sources = results[IndexStage.SOURCES]
        val filtered = results[FilterStage.FILTERED]
        val commits = filtered.commits
        val paths = (sources.files.map { it.path } + sources.otherPaths).toSet()
        val history = FactsBuilder.history(filtered.chain, commits, paths)
        return FactsBuilder.build(
            sources.files,
            history,
            commits,
            results[RunInput.SETTINGS],
            results[WindowStage.WINDOW].end
        )
    }
}
