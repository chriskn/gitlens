package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.AuthorStats
import com.github.chriskn.gitlens.model.CommitFacts
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.FileFacts
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.PackageFacts
import com.github.chriskn.gitlens.model.SourceFile
import com.github.chriskn.gitlens.pipeline.FilterStage
import com.github.chriskn.gitlens.pipeline.IndexStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step

/**
 * The only place that reads the touches of [FileHistory] and removes the duplicate commits of a file (R1): a commit that
 * changes a file twice along a rename chain is one commit of the file but two touches, whose lines both count.
 */
object FactsBuilder {

    fun build(files: List<SourceFile>, history: Map<String, List<Touch>>, couplingLimit: Int, commits: List<HistoryCommit> = emptyList()): Facts {
        val byPath = LinkedHashMap<String, FileFacts>()
        for ((path, touches) in history) byPath[path] = fileFacts(path, touches, couplingLimit)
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
        val commitFacts = CommitFacts(commits.size, commits.count { it.features.bugfix }, commits.count { it.features.issueKeys.isNotEmpty() })
        return Facts(byPath, packages, commitFacts)
    }

    private fun fileFacts(path: String, touches: List<Touch>, couplingLimit: Int): FileFacts {
        val commits = touches.map { it.commit }.distinctBy { it.sha }
        val dates = commits.map { it.utcDate() }.sorted()
        val added = touches.sumOf { it.change.linesAdded.toLong() }
        val deleted = touches.sumOf { it.change.linesDeleted.toLong() }
        return FileFacts(
            path = path,
            commits = commits,
            commitsChronological = commits.sortedWith(compareBy({ it.committedAt }, { it.sha })),
            changeDates = dates,
            commitCount = commits.size,
            linesAdded = added,
            linesDeleted = deleted,
            linesChurned = added + deleted,
            bugfixCommits = commits.count { it.features.bugfix },
            firstChange = dates.firstOrNull(),
            lastChange = dates.lastOrNull(),
            authors = AuthorStats.of(commits),
            couplingCommits = touches.filter { it.commit.changes.size <= couplingLimit }.map { it.commit.sha }.toSet(),
        )
    }
}

/** The facts of the files of the analysed commit, from the file history. */
class FactsStep : Step<Facts> {
    override val name = "Facts"
    override val produces: ResultKey<Facts> = MetricsStage.FACTS
    override val needs: Set<ResultKey<*>> = setOf(RunInput.SETTINGS, FilterStage.FILTERED, IndexStage.SOURCES, MetricsStage.FILE_HISTORY)

    override fun run(results: Results): Facts =
        FactsBuilder.build(
            results[IndexStage.SOURCES].files, results[MetricsStage.FILE_HISTORY], results[RunInput.SETTINGS].filters.maxFilesPerCommit,
            results[FilterStage.FILTERED].commits,
        )
}
